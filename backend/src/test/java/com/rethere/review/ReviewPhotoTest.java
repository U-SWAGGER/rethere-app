package com.rethere.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.TestPlaces;
import com.rethere.review.application.usecase.ReviewPhotoUseCase;
import com.rethere.trash.TrashCleaner;
import com.rethere.user.TestUsers;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 리뷰 사진. 파일은 저장이 끝난 뒤에 지우므로 시험마다 되돌리지 않고, 사람과 리뷰를 새로 만든다. 위치는 지어낸 글자다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ReviewPhotoTest {

    private static final String LOCATION = "GPS-MADE-UP-LOCATION";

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

    @Autowired
    TrashCleaner cleaner;

    int me;
    int place;
    int review;

    @BeforeEach
    void 내_리뷰() throws IOException {
        for (Path file : files()) {
            Files.delete(file);
        }
        me = TestUsers.member(jdbc);
        place = TestPlaces.place(jdbc, "보임");
        review = jdbc.queryForObject("INSERT INTO reviews (user_id, place_id, visited_on, rating, no_work)"
                + " VALUES (?, ?, '2026-03-10', 5, true) RETURNING id", Integer.class, me, place);
    }

    @Test
    void 위치_정보를_지우고_저장한_사진을_누구나_본다() throws Exception {
        byte[] original = withLocation(image("jpeg", 40, 30));
        assertThat(new String(original, StandardCharsets.ISO_8859_1)).contains(LOCATION);

        int id = add(original);

        byte[] saved = Files.readAllBytes(files().getFirst());
        assertThat(files()).hasSize(1);
        assertThat(new String(saved, StandardCharsets.ISO_8859_1)).doesNotContain(LOCATION).doesNotContain("Exif");
        BufferedImage photo = ImageIO.read(new ByteArrayInputStream(saved));
        assertThat(photo.getWidth()).isEqualTo(40);
        assertThat(photo.getHeight()).isEqualTo(30);
        String tag = see(id).andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(content().bytes(saved)).andReturn().getResponse().getHeader("ETag");
        mvc.perform(get("/api/photos/" + id).header("If-None-Match", tag)).andExpect(status().isNotModified());
        see(id).andExpect(header().string("Cache-Control", "no-cache, private"));
    }

    @Test
    void 올린_순서대로_장소와_내_리뷰에_나온다() throws Exception {
        int first = add(image("png", 5, 5));
        int second = add(image("jpeg", 5, 5));
        inPlace().andExpect(jsonPath("$.items[0].photos", contains(first, second)));
        inMine().andExpect(jsonPath("$[0].photos", contains(first, second)));
    }

    @Test
    void 사진이_아니거나_깨졌거나_너무_크면_거절하고_파일을_남기지_않는다() throws Exception {
        byte[] jpeg = image("jpeg", 40, 30);
        for (byte[] bad : List.of(new byte[0], "사진 아님".getBytes(), "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(),
                image("gif", 5, 5), java.util.Arrays.copyOf(jpeg, 30), image("png", 16_001, 1_000))) {
            upload(review, me, bad).andExpect(status().isBadRequest());
        }
        upload(review, me, new byte[ReviewPhotoUseCase.MAX_BYTES + 1]).andExpect(status().isContentTooLarge());
        assertThat(files()).isEmpty();
    }

    @Test
    void 한꺼번에_보내도_4장까지다() throws Exception {
        byte[] photo = image("jpeg", 5, 5);
        Callable<Integer> send = () -> upload(review, me, photo).andReturn().getResponse().getStatus();
        try (var pool = Executors.newFixedThreadPool(6)) {
            List<Integer> codes = Stream.of(1, 2, 3, 4, 5, 6).map(n -> pool.submit(send)).toList().stream()
                    .map(ReviewPhotoTest::result).sorted().toList();
            assertThat(codes).containsExactly(201, 201, 201, 201, 409, 409);
        }
        assertThat(files()).hasSize(4);
    }

    @Test
    void 남의_리뷰와_지운_리뷰에는_올리거나_지울_수_없다() throws Exception {
        int id = add(image("jpeg", 5, 5));
        int other = TestUsers.member(jdbc);
        upload(review, other, image("jpeg", 5, 5)).andExpect(status().isNotFound());
        remove(id, other).andExpect(status().isNotFound());
        mvc.perform(delete("/api/photos/" + id).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/reviews/" + review + "/photos").with(csrf()).content(image("jpeg", 5, 5)))
                .andExpect(status().isUnauthorized());

        jdbc.update("UPDATE reviews SET deleted_at = now() WHERE id = ?", review);
        upload(review, me, image("jpeg", 5, 5)).andExpect(status().isNotFound());
        remove(id, me).andExpect(status().isNotFound());
        see(id).andExpect(status().isNotFound());
        assertThat(files()).hasSize(1);
    }

    @Test
    void 숨긴_장소와_위치를_공개하지_않는_장소의_사진은_없다() throws Exception {
        int id = add(image("jpeg", 5, 5));
        jdbc.update("UPDATE places SET location_visibility = 'HIDDEN', notice = '지어낸 안내' WHERE id = ?", place);
        see(id).andExpect(status().isNotFound());
        upload(review, me, image("jpeg", 5, 5)).andExpect(status().isConflict());
        inMine().andExpect(jsonPath("$[0].photos", empty()));

        jdbc.update("UPDATE places SET location_visibility = 'EXACT', visibility = '숨김' WHERE id = ?", place);
        see(id).andExpect(status().isNotFound());
        upload(review, me, image("jpeg", 5, 5)).andExpect(status().isNotFound());
        inMine().andExpect(jsonPath("$[0].photos", empty()));
        assertThat(files()).hasSize(1);
    }

    @Test
    void 사진을_지우면_파일도_지워지고_다시_올릴_수_있다() throws Exception {
        for (int i = 0; i < 3; i++) {
            add(image("jpeg", 5, 5));
        }
        int last = add(image("jpeg", 5, 5));
        remove(last, me).andExpect(status().isNoContent());
        remove(last, me).andExpect(status().isNotFound());
        see(last).andExpect(status().isNotFound());
        assertThat(files()).hasSize(3);
        add(image("jpeg", 5, 5));
    }

    @Test
    void 리뷰를_완전히_지울_때_파일도_지운다() throws Exception {
        add(image("jpeg", 5, 5));
        jdbc.update("UPDATE reviews SET deleted_at = now() - interval '29 days' WHERE id = ?", review);
        cleaner.clean();
        assertThat(files()).hasSize(1);

        jdbc.update("UPDATE reviews SET deleted_at = now() - interval '30 days' WHERE id = ?", review);
        cleaner.clean();
        assertThat(files()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM reviews WHERE id = ?", Integer.class, review)).isZero();
    }

    @Test
    void 탈퇴하면_내_사진_파일만_바로_지운다() throws Exception {
        add(image("jpeg", 5, 5));
        int other = TestUsers.member(jdbc);
        int others = jdbc.queryForObject("INSERT INTO reviews (user_id, place_id, visited_on, rating, no_work)"
                + " VALUES (?, ?, '2026-03-10', 5, true) RETURNING id", Integer.class, other, place);
        upload(others, other, image("jpeg", 5, 5)).andExpect(status().isCreated());

        mvc.perform(delete("/api/me").with(TestUsers.login(me)).with(csrf())).andExpect(status().isNoContent());
        assertThat(files()).hasSize(1);
        inPlace().andExpect(jsonPath("$.total").value(1));
    }

    private int add(byte[] photo) throws Exception {
        String body = upload(review, me, photo).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return Integer.parseInt(body.replaceAll("\\D", ""));
    }

    private ResultActions upload(int reviewId, int user, byte[] photo) throws Exception {
        return mvc.perform(post("/api/reviews/" + reviewId + "/photos").with(TestUsers.login(user)).with(csrf())
                .contentType(MediaType.IMAGE_JPEG).content(photo));
    }

    private ResultActions remove(int id, int user) throws Exception {
        return mvc.perform(delete("/api/photos/" + id).with(TestUsers.login(user)).with(csrf()));
    }

    private ResultActions see(int id) throws Exception {
        return mvc.perform(get("/api/photos/" + id));
    }

    private ResultActions inPlace() throws Exception {
        return mvc.perform(get("/api/places/" + place + "/reviews"));
    }

    private ResultActions inMine() throws Exception {
        return mvc.perform(get("/api/me/reviews").with(TestUsers.login(me)));
    }

    private static List<Path> files() throws IOException {
        try (Stream<Path> files = Files.list(temp)) {
            return files.toList();
        }
    }

    private static <T> T result(Future<T> future) {
        try {
            return future.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] image(String format, int width, int height) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    /** 휴대폰 사진처럼 맨 앞에 Exif 칸(APP1)을 끼운다. */
    private static byte[] withLocation(byte[] jpeg) {
        byte[] exif = ("Exif\0\0" + LOCATION).getBytes(StandardCharsets.ISO_8859_1);
        var out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2);
        out.writeBytes(new byte[] {(byte) 0xFF, (byte) 0xE1, 0, (byte) (exif.length + 2)});
        out.writeBytes(exif);
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }
}
