package com.rethere;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 받은 데이터로 부른 작품과 장소 API가 contracts/public_view.json과 같은 값을 주는지 본다. 규칙은 docs/11에 있다.
 * 다르면 값은 적지 않고 번호와 칸만 적는다. CI 기록이 공개되기 때문이다.
 * public_view.json에 있지만 API에 아직 없는 값은 비교하지 않는다: 장면의 회차와 좌표, 개방·이용 시간(open_info).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class PublicViewTest {

    private static final int WORKS_PER_PLACE = 5;

    @Container
    @ServiceConnection
    static final CopiedDb DB = new CopiedDb();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private final JsonMapper json = JsonMapper.builder().build();
    private final Map<String, Object> want = new TreeMap<>();
    private final Map<String, Object> got = new TreeMap<>();
    private List<JsonNode> places;
    private Set<Integer> closed;

    @BeforeEach
    void 기준을_읽는다() throws Exception {
        places = list(json.readTree(Files.readAllBytes(ContractFilesTest.root().resolve("contracts/public_view.json")))
                .get("places"));
        assertThat(places).isNotEmpty();
        // 위치를 공개하지 않는 곳. public_view.json에는 이 값이 없다
        closed = new HashSet<>(jdbc.queryForList("SELECT id FROM places WHERE location_visibility <> 'EXACT'", Integer.class));
    }

    @Test
    void 장소_상세가_같다() throws Exception {
        for (JsonNode p : places) {
            int id = p.get("id").intValue();
            String at = "장소 " + id + " ";
            JsonNode api = call("/api/places/" + id);
            boolean open = !closed.contains(id);
            both(at, p, api, "name", "name", "place_type", "type", "notice", "notice", "address", "address",
                    "address_is_old", "addressOld", "gone", "gone", "can_add_to_trip", "addable",
                    "latitude", "latitude", "longitude", "longitude");
            both(at + "상태 ", p.get("status"), api.get("status"), "existence", "existence", "access", "access",
                    "business", "business");
            put(want, at + "lastCheckedOn", p.get("last_checked_on"));
            put(got, at + "lastCheckedOn", api.get("status").get("lastCheckedOn"));
            put(want, at + "휴무일", p.get("closed_days"));
            put(want, at + "휴무일을 확인한 때", p.get("closed_days_checked"));
            JsonNode days = api.get("closedDays");
            put(got, at + "휴무일", days.isNull() ? days : days.get("days"));
            put(got, at + "휴무일을 확인한 때", days.isNull() ? days : days.get("checked"));
            want.put(at + "locationOpen", open);
            put(got, at + "locationOpen", api.get("locationOpen"));
            want.put(at + "check", check(p));
            put(got, at + "check", api.get("check"));

            for (JsonNode a : list(p.get("appearances"))) {
                String work = at + "작품 " + a.get("work_id") + " ";
                put(want, work + "title", a.get("title"));
                // 위치를 공개하지 않는 곳은 작품 이름만 준다
                want.put(work + "type", open ? value(a.get("type")) : null);
                want.put(work + "year", open ? year(a) : null);
                want.put(work + "notice", open ? value(a.get("notice")) : null);
                want.put(work + "scenes", open ? scenes(a) : List.of());
            }
            for (JsonNode w : list(api.get("works"))) {
                String work = at + "작품 " + w.get("id") + " ";
                for (String field : List.of("title", "type", "year", "notice", "scenes")) {
                    put(got, work + field, w.get(field));
                }
            }
        }
        same();
    }

    @Test
    void 장소_목록이_같다() throws Exception {
        for (JsonNode p : places) {
            String at = "장소 " + p.get("id") + " ";
            int works = p.get("appearances").size();
            for (String field : List.of("name", "address", "latitude", "longitude")) {
                put(want, at + field, p.get(field));
            }
            put(want, at + "access", p.get("status").get("access"));
            put(want, at + "lastCheckedOn", p.get("last_checked_on"));
            want.put(at + "workCount", (double) works);
            want.put(at + "보여주는 작품 수", Math.min(works, WORKS_PER_PLACE));
            want.put(at + "다른 곳의 작품", Set.of());
        }
        Map<Integer, Set<Object>> titles = new TreeMap<>();
        places.forEach(p -> titles.put(p.get("id").intValue(), new HashSet<>(
                list(p.get("appearances")).stream().map(a -> a.get("work_id") + " " + value(a.get("title"))).toList())));
        for (JsonNode p : list(call("/api/places").get("items"))) {
            String at = "장소 " + p.get("placeId") + " ";
            for (String field : List.of("name", "address", "latitude", "longitude", "access", "lastCheckedOn", "workCount")) {
                put(got, at + field, p.get(field));
            }
            Set<Object> works = new HashSet<>(
                    list(p.get("works")).stream().map(w -> w.get("id") + " " + value(w.get("title"))).toList());
            got.put(at + "보여주는 작품 수", works.size());
            works.removeAll(titles.getOrDefault(p.get("placeId").intValue(), Set.of()));
            got.put(at + "다른 곳의 작품", works);
        }
        same();
    }

    @Test
    void 작품_상세와_목록이_같다() throws Exception {
        Map<Integer, Integer> counts = new TreeMap<>();
        for (JsonNode p : places) {
            boolean open = !closed.contains(p.get("id").intValue());
            for (JsonNode a : list(p.get("appearances"))) {
                counts.merge(a.get("work_id").intValue(), 1, Integer::sum);
                for (String where : List.of("상세 ", "목록 ")) {
                    String at = "작품 " + a.get("work_id") + " " + where;
                    put(want, at + "title", a.get("title"));
                    put(want, at + "type", a.get("type"));
                    want.put(at + "year", year(a));
                }
                String at = "작품 " + a.get("work_id") + " 장소 " + p.get("id") + " ";
                for (String field : List.of("name", "address", "latitude", "longitude")) {
                    put(want, at + field, p.get(field));
                }
                put(want, at + "access", p.get("status").get("access"));
                put(want, at + "lastCheckedOn", p.get("last_checked_on"));
                want.put(at + "locationOpen", open);
                want.put(at + "check", check(p));
                want.put(at + "scenes", open ? scenes(a) : List.of());
            }
        }
        counts.forEach((id, count) -> want.put("작품 " + id + " 목록 placeCount", (double) count));

        for (int id : counts.keySet()) {
            JsonNode work = call("/api/works/" + id);
            for (String field : List.of("title", "type", "year")) {
                put(got, "작품 " + id + " 상세 " + field, work.get(field));
            }
            for (JsonNode p : list(work.get("places"))) {
                for (String field : List.of("name", "address", "latitude", "longitude", "access", "lastCheckedOn",
                        "locationOpen", "check", "scenes")) {
                    put(got, "작품 " + id + " 장소 " + p.get("id") + " " + field, p.get(field));
                }
            }
        }
        int pages = call("/api/works").get("pages").intValue();
        for (int page : IntStream.rangeClosed(1, pages).toArray()) {
            for (JsonNode w : list(call("/api/works?page=" + page).get("items"))) {
                for (String field : List.of("title", "type", "year", "placeCount")) {
                    put(got, "작품 " + w.get("id") + " 목록 " + field, w.get(field));
                }
            }
        }
        same();
    }

    /** 비공식은 관리자 화면에서만 붙이므로 받은 데이터에는 없다. */
    private String check(JsonNode p) {
        if (closed.contains(p.get("id").intValue())) {
            return null;
        }
        return p.get("verified").booleanValue() ? "OFFICIAL" : "UNVERIFIED";
    }

    /** 한쪽에만 있거나 값이 다른 칸의 이름만 모은다. */
    private void same() {
        assertThat(want).isNotEmpty();
        var different = new TreeSet<>(want.keySet());
        different.addAll(got.keySet());
        different.removeIf(key -> want.containsKey(key) && got.containsKey(key)
                && Objects.equals(want.get(key), got.get(key)));
        assertThat(different).as("public_view.json과 다른 칸").isEmpty();
    }

    /** names는 public_view.json의 이름과 API의 이름이 번갈아 있다. */
    private void both(String at, JsonNode view, JsonNode api, String... names) {
        for (int i = 0; i < names.length; i += 2) {
            put(want, at + names[i + 1], view.get(names[i]));
            put(got, at + names[i + 1], api.get(names[i + 1]));
        }
    }

    /** 응답에 그 이름이 없으면 넣지 않는다. 그래서 null을 준 것과 구분된다. */
    private static void put(Map<String, Object> to, String key, JsonNode node) {
        if (node != null) {
            to.put(key, value(node));
        }
    }

    // 좌표는 public_view.json과 DB의 소수 자릿수가 달라서 수로 비교한다
    private static Object value(JsonNode node) {
        if (node.isNull()) {
            return null;
        }
        if (node.isArray()) {
            return list(node).stream().map(PublicViewTest::value).toList();
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        return node.isNumber() ? (Object) node.doubleValue() : node.stringValue();
    }

    private static Double year(JsonNode appearance) {
        JsonNode released = appearance.get("released_on");
        return released.isNull() ? null : Double.valueOf(released.stringValue().substring(0, 4));
    }

    private static List<Object> scenes(JsonNode appearance) {
        return list(appearance.get("scenes")).stream().map(s -> value(s.get("description"))).toList();
    }

    private static List<JsonNode> list(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).toList();
    }

    private JsonNode call(String url) throws Exception {
        MockHttpServletResponse response = mvc.perform(get(url)).andReturn().getResponse();
        assertThat(response.getStatus()).as(url).isEqualTo(200);
        return json.readTree(response.getContentAsString(StandardCharsets.UTF_8));
    }
}
