package com.rethere.work;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.CopiedDb;
import com.rethere.TestPlaces;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** 검색엔진이 처음 받는 HTML. 진짜 index.html에 넣어 본다. 작품과 장소는 지어낸 값이다. */
@SpringBootTest(properties = "rethere.index-html=file:../frontend/index.html")
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class PageTest {

    @Container
    @ServiceConnection
    static final CopiedDb DB = new CopiedDb();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 작품의_HTML에_제목과_장소_이름이_있다() throws Exception {
        int work = TestPlaces.work(jdbc, "지어낸 <작품> $1", null);
        int place = place("보임", "EXACT", "가짜 카페");
        TestPlaces.appearance(jdbc, work, place, "보임");

        assertThat(body("/works/" + work, 200))
                .contains("<title data-first>지어낸 &lt;작품&gt; $1 촬영지 | Re:There</title>")
                .contains("드라마 지어낸 &lt;작품&gt; $1의 촬영지 1곳: 가짜 카페\"")
                .contains("<h1>지어낸 &lt;작품&gt; $1</h1>")
                .contains("<a href=\"/places/" + place + "\">가짜 카페</a>")
                .contains("<meta property=\"og:title\" content=\"지어낸 &lt;작품&gt; $1 촬영지 | Re:There\" />")
                .contains("<meta property=\"og:description\" content=\"드라마 지어낸 &lt;작품&gt; $1의 촬영지 1곳: 가짜 카페\" />")
                .containsOnlyOnce("og:title").containsOnlyOnce("og:description").containsOnlyOnce("\"og:image\"")
                .containsOnlyOnce("name=\"description\"").contains("/src/main.tsx").doesNotContain("<작품>");
    }

    @Test
    void 위치를_공개하지_않는_장소는_이름과_작품만_있다() throws Exception {
        int work = TestPlaces.work(jdbc, "지어낸 작품", null);
        int place = place("보임", "AREA_ONLY", "가짜 하숙집");
        jdbc.update("UPDATE places SET address = '금지-주소', notice = '금지-안내' WHERE id = ?", place);
        jdbc.update("INSERT INTO place_aliases (place_id, alias) VALUES (?, '금지-별칭')", place);
        TestPlaces.appearance(jdbc, work, place, "보임");

        assertThat(body("/places/" + place, 200))
                .contains("<title data-first>가짜 하숙집 | Re:There</title>", "가짜 하숙집: 지어낸 작품 촬영지")
                .contains("<meta property=\"og:title\" content=\"가짜 하숙집 | Re:There\" />")
                .contains("<meta property=\"og:description\" content=\"가짜 하숙집: 지어낸 작품 촬영지\" />")
                .contains("<a href=\"/works/" + work + "\">지어낸 작품</a>").doesNotContain("금지");
    }

    @Test
    void 숨긴_것은_404이고_다른_곳에도_나오지_않는다() throws Exception {
        int work = TestPlaces.work(jdbc, "보이는 작품", null);
        int shown = place("없어진 촬영지", "EXACT", "없어진 카페");
        int hidden = place("숨김", "EXACT", "금지-숨긴 장소");
        int hiddenWork = TestPlaces.work(jdbc, "금지-숨긴 작품", null);
        TestPlaces.appearance(jdbc, work, shown, "보임");
        TestPlaces.appearance(jdbc, work, hidden, "보임");
        TestPlaces.appearance(jdbc, hiddenWork, shown, "숨김");

        String missing = body("/places/999999999", 404);
        assertThat(missing).contains("<meta property=\"og:title\" content=\"Re:There 다시 그곳에\" />").doesNotContain("금지");
        assertThat(body("/places/" + hidden, 404)).isEqualTo(missing);
        assertThat(body("/works/" + hiddenWork, 404)).isEqualTo(missing);
        assertThat(body("/works/" + work, 200)).contains("없어진 카페", "촬영지 1곳").doesNotContain("금지");
        assertThat(body("/places/" + shown, 200)).contains("보이는 작품").doesNotContain("금지");
        assertThat(body("/sitemap.xml", 200))
                .contains("<loc>http://localhost/works/" + work + "</loc>", "/places/" + shown + "</loc>")
                .doesNotContain("/places/" + hidden + "<", "/works/" + hiddenWork + "<");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/works/abc", "/works/0", "/works/9999999999", "/places/-1", "/places/1.5"})
    void 없는_번호와_번호가_아닌_주소는_404_화면이다(String path) throws Exception {
        assertThat(body(path, 404)).contains("<div id=\"root\"></div>");
    }

    @Test
    void 작품_목록은_열_편까지_넣고_HEAD도_받는다() throws Exception {
        for (int i = 0; i < 11; i++) {
            TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "지어낸 작품 " + i, null), place("보임", "EXACT", "곳"), "보임");
        }
        assertThat(body("/works", 200).split("<li>")).hasSize(11);
        mvc.perform(head("/works")).andExpect(status().isOk());
    }

    private String body(String path, int status) throws Exception {
        return mvc.perform(get(path)).andExpect(status().is(status)).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private int place(String visibility, String location, String name) {
        int id = TestPlaces.place(jdbc, visibility);
        jdbc.update("UPDATE places SET name = ?, location_visibility = ? WHERE id = ?", name, location, id);
        return id;
    }
}
