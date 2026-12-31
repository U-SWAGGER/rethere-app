package com.rethere.work;

import com.rethere.place.Appearance;
import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import com.rethere.work.WorkRepository.WorkRow;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.HtmlUtils;

/**
 * 검색엔진이 읽을 작품과 장소의 첫 HTML과 sitemap.xml. 미리 만들어 둔 화면(index.html)에 이름과 목록만 넣는다.
 * 카카오톡이나 SNS에 주소를 보냈을 때 나오는 제목과 설명(og)도 같은 값으로 바꾼다. 이미지는 index.html의 것을 그대로 쓴다.
 * 화면이 켜지면 React가 넣은 것을 지우고 새로 그린다. 제목은 src/pages/의 각 화면과 같게 적는다.
 */
@RestController
class PageController {

    private static final String ROOT = "<div id=\"root\"></div>";
    private static final String DESCRIPTION = "<meta name=\"description\"[^>]*>";
    private static final String OG_TITLE = "<meta property=\"og:title\"[^>]*>";
    private static final String OG_DESCRIPTION = "<meta property=\"og:description\"[^>]*>";
    private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);
    private static final int FIRST_WORKS = 10;
    private static final int NAMES_IN_DESCRIPTION = 5;

    private final WorkRepository works;
    private final PlaceRepository places;
    private final Resource index;

    PageController(WorkRepository works, PlaceRepository places, @Value("${rethere.index-html}") Resource index) {
        this.works = works;
        this.places = places;
        this.index = index;
    }

    /** 처음 보이는 열 편만 넣는다. 나머지는 sitemap.xml로 찾는다. */
    @GetMapping("/works")
    ResponseEntity<String> works() throws IOException {
        // 기간을 고르지 않으면 두 날짜를 쓰지 않는다
        List<String> links = works.findList("", "", true, LocalDate.EPOCH, LocalDate.EPOCH, "places",
                PageRequest.of(0, FIRST_WORKS)).stream().map(WorkRow::getWork).map(PageController::link).toList();
        return page("작품 | Re:There", "드라마와 영화를 골라 촬영지를 찾아보세요. 기억에 남은 장면에서 실제 그 장소까지 이어 드려요.",
                "/works", "작품", "", links);
    }

    @GetMapping("/works/{id}")
    ResponseEntity<String> work(@PathVariable String id) throws IOException {
        List<Appearance> found = number(id).map(places::findPlacesOf).orElse(List.of());
        if (found.isEmpty()) {
            return missing();
        }
        Work work = found.getFirst().getWork();
        List<Place> shown = found.stream().map(Appearance::getPlace).toList();
        return page(work.getTitle() + " 촬영지 | Re:There",
                "%s %s의 촬영지 %d곳: %s".formatted(work.getType(), work.getTitle(), shown.size(),
                        names(shown.stream().map(Place::getName).toList())),
                "/works/" + work.getId(), work.getTitle(), "이 작품의 촬영지",
                shown.stream().map(p -> link("/places/" + p.getId(), p.getName())).toList());
    }

    /** 위치를 공개하지 않는 곳이 있어서 이름과 작품만 넣는다. 주소와 안내는 넣지 않는다. */
    @GetMapping("/places/{id}")
    ResponseEntity<String> place(@PathVariable String id) throws IOException {
        Optional<Place> found = number(id).flatMap(places::findVisible);
        if (found.isEmpty()) {
            return missing();
        }
        Place place = found.get();
        List<Work> shot = places.findAppearances(place.getId()).stream().map(Appearance::getWork).toList();
        String films = names(shot.stream().map(Work::getTitle).toList());
        return page(place.getName() + " | Re:There",
                place.getName() + (films.isEmpty() ? "의 촬영지 정보" : ": " + films + " 촬영지"),
                "/places/" + place.getId(), place.getName(), "이곳에서 찍은 작품",
                shot.stream().map(PageController::link).toList());
    }

    /** 목록에 나오는 작품과 장소만 넣는다. 숨긴 것은 없다. */
    @GetMapping(value = "/sitemap.xml", produces = "application/xml;charset=UTF-8")
    String sitemap() {
        List<Appearance> all = places.findAllAppearances();
        Set<String> paths = new LinkedHashSet<>(List.of("/", "/works", "/map", "/rule"));
        all.forEach(a -> paths.add("/works/" + a.getWork().getId()));
        all.forEach(a -> paths.add("/places/" + a.getPlace().getId()));
        String site = HtmlUtils.htmlEscape(ServletUriComponentsBuilder.fromCurrentContextPath().toUriString());
        return paths.stream().map(path -> "<url><loc>" + site + path + "</loc></url>\n")
                .collect(Collectors.joining("", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                        + "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n", "</urlset>\n"));
    }

    private ResponseEntity<String> page(String title, String description, String path, String heading,
            String listName, List<String> links) throws IOException {
        // data-first가 붙은 것은 화면이 켜질 때 main.tsx가 지운다. 남으면 다른 화면으로 옮겨도 이 제목이 보인다
        String head = "<title data-first>%s</title>\n<meta name=\"description\" content=\"%s\" />\n"
                .formatted(escape(title), escape(description))
                + "<link rel=\"canonical\" href=\"%s\" data-first />".formatted(path);
        String ogTitle = "<meta property=\"og:title\" content=\"%s\" />".formatted(escape(title));
        String ogDescription = "<meta property=\"og:description\" content=\"%s\" />".formatted(escape(description));
        String body = "<div id=\"root\"><div class=\"rs\"><main><div class=\"wk wrap\"><h1>%s</h1>%s<ul>%s</ul></div></main></div></div>".formatted(
                escape(heading), listName.isEmpty() ? "" : "<h2>" + listName + "</h2>", String.join("", links));
        String html = index();
        String filled = html.replaceFirst(DESCRIPTION, Matcher.quoteReplacement(head))
                .replaceFirst(OG_TITLE, Matcher.quoteReplacement(ogTitle))
                .replaceFirst(OG_DESCRIPTION, Matcher.quoteReplacement(ogDescription))
                .replace(ROOT, body);
        if (!Stream.of(head, ogTitle, ogDescription, body).allMatch(filled::contains)) {
            throw new IllegalStateException("index.html에서 넣을 자리를 찾지 못했다");
        }
        return ResponseEntity.ok().contentType(HTML).body(filled);
    }

    /** 숨긴 것인지 없는 번호인지 알 수 없게 모두 똑같이 준다. 화면은 React가 그린다. */
    private ResponseEntity<String> missing() throws IOException {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(HTML).body(index());
    }

    /** 화면을 새로 배포하면 안에 적힌 파일 이름이 바뀐다. 옛것을 주지 않게 매번 읽는다. */
    private String index() throws IOException {
        return index.getContentAsString(StandardCharsets.UTF_8);
    }

    private static Optional<Integer> number(String id) {
        return id.matches("[0-9]{1,9}") ? Optional.of(Integer.valueOf(id)) : Optional.empty();
    }

    private static String names(List<String> all) {
        String first = all.stream().limit(NAMES_IN_DESCRIPTION).collect(Collectors.joining(", "));
        return all.size() > NAMES_IN_DESCRIPTION ? first + " 외" : first;
    }

    private static String link(Work work) {
        return link("/works/" + work.getId(), work.getTitle());
    }

    private static String link(String path, String name) {
        return "<li><a href=\"%s\">%s</a></li>".formatted(path, escape(name));
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
