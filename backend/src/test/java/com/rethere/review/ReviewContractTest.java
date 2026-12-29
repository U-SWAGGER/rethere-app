package com.rethere.review;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 응답과 오류의 모양, 무엇을 먼저 보는지를 통째로 본다. 구조를 옮겨도(#160) 그대로여야 한다. 장소와 작품은 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class ReviewContractTest {

    private static final String NO_WORK = "이 장소에서 찍은 작품만 고를 수 있다";
    private static final String CLOSED = "리뷰를 받지 않는 장소다";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @TempDir
    static Path temp;

    @DynamicPropertySource
    static void photoDir(DynamicPropertyRegistry registry) {
        registry.add("PHOTO_DIR", () -> temp.toString());
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int me;
    int other;
    int admin;
    int place;
    int closed;
    int hidden;
    int work;
    int review;

    @BeforeEach
    void 장소와_내_리뷰() {
        me = TestUsers.member(jdbc);
        other = TestUsers.member(jdbc);
        admin = TestUsers.admin(jdbc);
        place = TestPlaces.place(jdbc, "보임");
        closed = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET location_visibility = 'AREA_ONLY', notice = '지어낸 안내' WHERE id = ?", closed);
        hidden = TestPlaces.place(jdbc, "숨김");
        work = TestPlaces.work(jdbc, "지어낸 작품", null);
        TestPlaces.appearance(jdbc, work, place, "보임");
        review = review(me, place);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "visitedOn":"어제","rating":0                    | 방문 날짜는 2027-01-14 모양이고 오늘까지만 고를 수 있다
            "rating":4.5,"status":"NOPE"                    | 만족도는 1부터 5까지의 정수다
            "status":"NOPE","statusNote":7                  | 현장 상태를 하나 고른다
            "statusNote":7,"tags":7                         | 기타는 한 줄에 50자까지다
            "statusNote":"기타가 아님","tags":7               | 기타를 골랐을 때만 한 줄을 꼭 적는다
            "tags":7,"content":7                            | 항목별 평가가 잘못됐다
            "tags":["NOPE"],"content":7                     | 없는 항목별 평가다
            "content":7,"workIds":7                         | 글은 500자까지다
            "workIds":7                                     | 보고 온 작품은 작품 번호의 목록이다
            "noWork":true                                   | 보고 온 작품을 고르거나, 작품은 안 봤다고 고른다
            """)
    void 틀린_값은_정해진_순서로_보고_장소보다_먼저_본다(String change, String detail) throws Exception {
        write("\"placeId\":-1," + change, 400, detail);
        edit(me, change, 400, detail);
        // 고칠 때는 내 리뷰인지를 값보다 먼저 본다
        edit(other, change, 404, null);
    }

    @Test
    void 쓸_때는_장소_작품_여행_순서로_본다() throws Exception {
        write("\"placeId\":\"1\",\"tripId\":\"1\"", 400, "장소를 고른다");
        write("\"placeId\":" + hidden + ",\"workIds\":[-1],\"tripId\":\"1\"", 404, null);
        write("\"placeId\":" + closed + ",\"workIds\":[-1],\"tripId\":\"1\"", 409, CLOSED);
        write("\"workIds\":[-1],\"tripId\":\"1\"", 400, NO_WORK);
        write("\"tripId\":\"1\"", 400, "여행은 여행 번호다");
        write("\"tripId\":-1", 404, null);
        edit(me, "\"workIds\":[-1]", 400, NO_WORK);
        error(send(me, HttpMethod.POST, "/api/reviews", "[]"), 400, "Failed to read request");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"reason":"AD"}                                     | 400 | 리뷰나 장소 가운데 하나만 보낸다
            {"reviewId":"R","reason":"GONE","note":7}           | 400 | 이유를 하나 고른다
            {"reviewId":"R","reason":"AD","note":7}             | 400 | 글은 200자까지다
            {"reviewId":"R","reason":"AD","note":"글"}           | 400 | 리뷰 신고에는 글을 적지 않는다
            {"reviewId":"R","reason":"AD"}                      | 400 | 리뷰를 고른다
            {"placeId":"P","reason":"GONE"}                     | 400 | 장소를 고른다
            {"reviewId":-1,"reason":"AD"}                       | 404 |
            {"placeId":-1,"reason":"GONE"}                      | 404 |
            {"placeId":CLOSED,"reason":"GONE"}                  | 409 | 고치기 요청을 받지 않는 장소다
            {"reviewId":MINE,"reason":"AD"}                     | 400 | 내가 쓴 리뷰다
            """)
    void 신고와_요청의_오류(String body, int status, String detail) throws Exception {
        error(send(me, HttpMethod.POST, "/api/reports",
                body.replace("CLOSED", "" + closed).replace("MINE", "" + review)), status, detail);
    }

    @Test
    void 하루에_보낼_수_있는_수를_넘으면_까닭과_함께_429다() throws Exception {
        String request = "{\"placeId\":%d,\"reason\":\"GONE\"}".formatted(place);
        for (int i = 0; i < 10; i++) {
            send(me, HttpMethod.POST, "/api/reports", request).andExpect(status().isNoContent());
        }
        error(send(me, HttpMethod.POST, "/api/reports", request), 429, "하루에 보낼 수 있는 수를 넘었다");
    }

    @Test
    void 처리할_때는_번호_값_상태_순서로_본다() throws Exception {
        int report = report("review_id", review, "AD", null);
        String url = "/api/admin/reports/" + report + "/resolve";
        error(send(admin, HttpMethod.POST, "/api/admin/reports/-1/resolve", "{}"), 404, null);
        error(send(admin, HttpMethod.POST, url, "{\"accept\":true}"), 400, "처리 방법이 잘못됐다");
        jdbc.update("UPDATE reports SET status = 'REJECTED' WHERE id = ?", report);
        error(send(admin, HttpMethod.POST, url, "{\"accept\":true}"), 400, "처리 방법이 잘못됐다");
        error(send(admin, HttpMethod.POST, url, "{\"accept\":false}"), 409, "처리할 것이 없다");
    }

    @Test
    void 사진은_크기_모양_리뷰_장소_장수_순서로_본다() throws Exception {
        byte[] good = photo();
        error(upload(other, review, new byte[5 * 1024 * 1024 + 1]), 413, "사진은 5MB까지다");
        error(upload(other, review, new byte[] {1}), 400, "올릴 수 없는 사진이다");
        error(upload(other, review, good), 404, null);
        error(upload(me, review(me, closed), good), 409, CLOSED);
        error(upload(me, review(me, hidden), good), 404, null);
        for (int i = 0; i < 4; i++) {
            jdbc.update("INSERT INTO review_photos (review_id, file) VALUES (?, gen_random_uuid())", review);
        }
        error(upload(me, review, good), 409, "사진은 4장까지다");
        error(send(me, HttpMethod.DELETE, "/api/photos/-1", null), 404, null);
        error(send(me, HttpMethod.GET, "/api/photos/-1", null), 404, null);
    }

    @Test
    void 장소의_리뷰는_쪽을_장소보다_먼저_보고_위치를_숨긴_곳은_비어_있다() throws Exception {
        error(send(me, HttpMethod.GET, "/api/places/-1/reviews?page=0", null), 400, "없는 쪽이다");
        error(send(me, HttpMethod.GET, "/api/places/" + hidden + "/reviews", null), 404, null);
        review(me, closed);
        json(send(me, HttpMethod.GET, "/api/places/" + closed + "/reviews", null),
                "{\"total\":0,\"average\":null,\"answers\":{},\"items\":[]}");
        json(send(me, HttpMethod.GET, "/api/places/" + place + "/reviews?page=2", null),
                "{\"total\":1,\"average\":4.0,\"answers\":{},\"items\":[]}");
    }

    @Test
    void 장소와_내_기록의_응답은_통째로_같다() throws Exception {
        jdbc.update("UPDATE places SET latitude = 1.5, longitude = 2.5 WHERE id = ?", place);
        int second = TestPlaces.work(jdbc, "가장 먼저 읽히는 지어낸 작품", null);
        int gone = TestPlaces.work(jdbc, "숨긴 지어낸 작품", null);
        TestPlaces.appearance(jdbc, second, place, "보임");
        TestPlaces.appearance(jdbc, gone, place, "숨김");
        int id = review(other, place);
        jdbc.update("UPDATE reviews SET visited_on = '2026-06-01', rating = 5, content = '지어낸 글', updated_at = now()"
                + " WHERE id = ?", id);
        for (int seen : new int[] {second, gone, work}) {
            jdbc.update("INSERT INTO review_works VALUES (?, ?)", id, seen);
        }
        jdbc.update("INSERT INTO review_tags VALUES (?, 'GOOD_PHOTOS'), (?, 'EASY_PARKING')", id, id);
        jdbc.update("INSERT INTO status_checks (place_id, checked_on, answer, note, source, review_id)"
                + " VALUES (?, '2026-06-01', 'OTHER', '관리자만 보는 글', 'REVIEW', ?)", place, id);
        int photo = jdbc.queryForObject("INSERT INTO review_photos (review_id, file) VALUES (?, gen_random_uuid())"
                + " RETURNING id", Integer.class, id);

        // 확인 기록이 없는 리뷰는 status가 null이다
        json(send(me, HttpMethod.GET, "/api/places/" + place + "/reviews", null), """
                {"total":2,"average":4.5,"answers":{"OTHER":1},"items":[
                  {"id":%d,"nickname":"지어낸 회원","visitedOn":"2026-06-01","rating":5,"status":"OTHER",
                   "works":["지어낸 작품","가장 먼저 읽히는 지어낸 작품"],"tags":["EASY_PARKING","GOOD_PHOTOS"],
                   "content":"지어낸 글","edited":true,"mine":false,"photos":[%d]},
                  {"id":%d,"nickname":"지어낸 회원","visitedOn":"2026-05-01","rating":4,"status":null,"works":[],"tags":[],
                   "content":null,"edited":false,"mine":true,"photos":[]}]}
                """.formatted(id, photo, review));
        json(send(other, HttpMethod.GET, "/api/me/reviews", null), """
                [{"id":%d,"visitedOn":"2026-06-01","rating":5,"status":"OTHER","statusNote":"관리자만 보는 글",
                  "content":"지어낸 글","noWork":true,"tags":["EASY_PARKING","GOOD_PHOTOS"],"edited":true,
                  "place":{"placeId":%d,"name":"지어낸 장소","visitState":"WAITING","access":"모름","latitude":1.5,
                           "longitude":2.5},
                  "works":[{"id":%d,"title":"지어낸 작품"},{"id":%d,"title":"가장 먼저 읽히는 지어낸 작품"}],"photos":[%d]}]
                """.formatted(id, place, work, second, photo));
    }

    @Test
    void 나중에_숨긴_곳의_내_리뷰는_장소와_작품과_사진이_빠진다() throws Exception {
        int id = review(other, hidden);
        TestPlaces.appearance(jdbc, work, hidden, "보임");
        jdbc.update("INSERT INTO review_works VALUES (?, ?)", id, work);
        jdbc.update("INSERT INTO review_photos (review_id, file) VALUES (?, gen_random_uuid())", id);
        json(send(other, HttpMethod.GET, "/api/me/reviews", null), """
                [{"id":%d,"visitedOn":"2026-05-01","rating":4,"status":null,"statusNote":null,"content":null,
                  "noWork":true,"tags":[],"edited":false,"place":null,"works":[],"photos":[]}]
                """.formatted(id));
    }

    @Test
    void 관리자의_신고_목록은_통째로_같다() throws Exception {
        int first = report("review_id", review, "AD", null);
        int second = report("place_id", hidden, "GONE", "지어낸 설명");
        jdbc.update("UPDATE reports SET created_at = '2026-12-01T00:00:00Z'");
        json(send(admin, HttpMethod.GET, "/api/admin/reports", null), """
                [{"id":%d,"reviewId":%d,"reason":"AD","note":null,"createdAt":"2026-12-01T00:00:00Z","placeId":%d,
                  "placeName":"지어낸 장소","open":true,"userId":%d,"nickname":"지어낸 회원","visitedOn":"2026-05-01",
                  "rating":4,"content":null},
                 {"id":%d,"reviewId":null,"reason":"GONE","note":"지어낸 설명","createdAt":"2026-12-01T00:00:00Z",
                  "placeId":%d,"placeName":"지어낸 장소","open":false,"userId":null,"nickname":null,"visitedOn":null,
                  "rating":null,"content":null}]
                """.formatted(first, review, place, me, second, hidden));
    }

    private int review(int user, int where) {
        return jdbc.queryForObject("INSERT INTO reviews (user_id, place_id, visited_on, rating, no_work)"
                + " VALUES (?, ?, '2026-05-01', 4, true) RETURNING id", Integer.class, user, where);
    }

    private int report(String target, int id, String reason, String note) {
        return jdbc.queryForObject("INSERT INTO reports (user_id, " + target + ", reason, note) VALUES (?, ?, ?, ?)"
                + " RETURNING id", Integer.class, other, id, reason, note);
    }

    private void write(String change, int status, String detail) throws Exception {
        error(send(me, HttpMethod.POST, "/api/reviews", body(change)), status, detail);
    }

    private void edit(int user, String change, int status, String detail) throws Exception {
        error(send(user, HttpMethod.PATCH, "/api/reviews/" + review, body(change)), status, detail);
    }

    /** 맞는 요청에 change를 덧붙인다. 같은 이름이 두 번 나오면 뒤의 것을 쓴다. */
    private String body(String change) {
        return "{\"placeId\":%d,\"visitedOn\":\"2026-05-01\",\"rating\":4,\"status\":\"SAME\",\"workIds\":[%d],%s}"
                .formatted(place, work, change);
    }

    private ResultActions send(int user, HttpMethod method, String url, String body) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, url);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(request.with(TestUsers.login(user)).with(csrf()));
    }

    private ResultActions upload(int user, int id, byte[] photo) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post("/api/reviews/" + id + "/photos").content(photo)
                .contentType(MediaType.IMAGE_JPEG).with(TestUsers.login(user)).with(csrf()));
    }

    private static byte[] photo() throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(5, 5, BufferedImage.TYPE_INT_RGB), "jpeg", out);
        return out.toByteArray();
    }

    private static void json(ResultActions result, String expected) throws Exception {
        result.andExpect(status().isOk()).andExpect(content().json(expected, JsonCompareMode.STRICT));
    }

    private static void error(ResultActions result, int status, String detail) throws Exception {
        String title = switch (status) {
            case 400 -> "Bad Request";
            case 404 -> "Not Found";
            case 409 -> "Conflict";
            case 413 -> "Content Too Large";
            default -> "Too Many Requests";
        };
        result.andExpect(status().is(status)).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json("{\"title\":\"%s\",\"status\":%d%s}".formatted(title, status,
                        detail == null ? "" : ",\"detail\":\"" + detail + "\""), JsonCompareMode.STRICT));
    }
}
