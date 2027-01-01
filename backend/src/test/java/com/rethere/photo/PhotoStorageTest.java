package com.rethere.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** DB 없이 임시 폴더에서 본다. */
class PhotoStorageTest {

    private static final byte[] PHOTO = {1, 2, 3, 0, -1};

    @TempDir
    Path temp;

    @Test
    void 저장한_그대로_읽고_서버를_다시_켜도_남아_있다() {
        Path dir = temp.resolve("not/yet/made");
        UUID name = new PhotoStorage(dir.toString()).save(PHOTO);

        assertThat(new PhotoStorage(dir.toString()).read(name)).hasValue(PHOTO);
        // 이름은 번호뿐이고 쓰다 만 파일이 남지 않는다
        assertThat(dir.toFile().list()).containsExactly(name.toString());
    }

    @Test
    void 같은_사진을_여러_번_저장해도_이름이_겹치지_않는다() {
        PhotoStorage photos = storage();
        var names = new HashSet<UUID>();
        for (int i = 0; i < 100; i++) {
            names.add(photos.save(PHOTO));
        }
        assertThat(names).hasSize(100);
        assertThat(temp.toFile().list()).hasSize(100);
    }

    @Test
    void 지우면_없고_다시_지워도_된다() {
        PhotoStorage photos = storage();
        UUID name = photos.save(PHOTO);
        UUID other = photos.save(PHOTO);

        photos.delete(name);
        photos.delete(name);

        assertThat(photos.read(name)).isEmpty();
        assertThat(photos.read(other)).hasValue(PHOTO);
    }

    @Test
    void 빈_사진과_빈_폴더_이름은_거절한다() {
        PhotoStorage photos = storage();
        assertThatThrownBy(() -> photos.save(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> photos.save(new byte[0])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> photos.read(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> photos.delete(null)).isInstanceOf(NullPointerException.class);
        assertThat(temp).isEmptyDirectory();

        assertThatThrownBy(() -> new PhotoStorage(" ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 저장하다_실패하면_아무_파일도_남지_않는다() {
        PhotoStorage photos = new PhotoStorage(temp.toString()) {
            @Override
            void move(Path from, Path to) throws IOException {
                assertThat(from).hasBinaryContent(PHOTO);
                throw new AtomicMoveNotSupportedException(from.toString(), to.toString(), "시험");
            }
        };
        assertThatThrownBy(() -> photos.save(PHOTO)).isInstanceOf(UncheckedIOException.class)
                .hasCauseInstanceOf(AtomicMoveNotSupportedException.class);
        assertThat(temp).isEmptyDirectory();
    }

    @Test
    void 폴더를_만들_수_없으면_저장이_실패한다() throws IOException {
        Path file = Files.writeString(temp.resolve("file"), "x");
        assertThatThrownBy(() -> new PhotoStorage(file.toString()).save(PHOTO))
                .isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void 디스크의_문제를_사진이_없는_것으로_보지_않는다() throws IOException {
        PhotoStorage photos = storage();
        assertThat(photos.read(UUID.randomUUID())).isEmpty();

        // 읽거나 지울 수 없는 것: 같은 이름의 비어 있지 않은 폴더
        UUID broken = UUID.randomUUID();
        Files.createDirectories(temp.resolve(broken.toString()).resolve("inside"));
        assertThatThrownBy(() -> photos.read(broken)).isInstanceOf(UncheckedIOException.class);
        assertThatThrownBy(() -> photos.delete(broken)).isInstanceOf(UncheckedIOException.class);

        // 폴더째 없을 때: 처음 저장하기 전이거나 디스크가 연결되지 않았다
        PhotoStorage unplugged = new PhotoStorage(temp.resolve("gone").toString());
        assertThatThrownBy(() -> unplugged.read(broken)).isInstanceOf(UncheckedIOException.class);
        assertThatThrownBy(() -> unplugged.delete(broken)).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void 디스크의_문제만_무엇을_하다_났는지_센다() throws IOException {
        var meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            PhotoStorage photos = storage();
            UUID name = photos.save(PHOTO);
            photos.read(UUID.randomUUID());
            photos.delete(name);
            photos.delete(name);
            assertThatThrownBy(() -> photos.save(new byte[0])).isInstanceOf(IllegalArgumentException.class);
            assertThat(failures(meters)).containsExactly(0, 0, 0);

            UUID broken = UUID.randomUUID();
            Files.createDirectories(temp.resolve(broken.toString()).resolve("inside"));
            Path file = Files.writeString(temp.resolve("file"), "x");
            assertThatThrownBy(() -> new PhotoStorage(file.toString()).save(PHOTO)).isInstanceOf(UncheckedIOException.class);
            assertThat(failures(meters)).containsExactly(1, 0, 0);
            assertThatThrownBy(() -> photos.read(broken)).isInstanceOf(UncheckedIOException.class);
            assertThat(failures(meters)).containsExactly(1, 1, 0);
            assertThatThrownBy(() -> photos.delete(broken)).isInstanceOf(UncheckedIOException.class);
            assertThat(failures(meters)).containsExactly(1, 1, 1);

            PhotoStorage unplugged = new PhotoStorage(temp.resolve("gone").toString());
            assertThatThrownBy(() -> unplugged.read(name)).isInstanceOf(UncheckedIOException.class);
            assertThatThrownBy(() -> unplugged.delete(name)).isInstanceOf(UncheckedIOException.class);
            assertThat(failures(meters)).containsExactly(1, 2, 2);
        } finally {
            Metrics.removeRegistry(meters);
        }
    }

    private static double[] failures(SimpleMeterRegistry meters) {
        return java.util.stream.Stream.of("save", "read", "delete")
                .mapToDouble(o -> meters.get("rethere.photo.failures").tag("operation", o).counter().count()).toArray();
    }

    @Test
    void PHOTO_DIR로_폴더를_바꾼다() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withBean(PhotoStorage.class)
                .withPropertyValues("PHOTO_DIR=" + temp)
                .run(context -> {
                    UUID name = context.getBean(PhotoStorage.class).save(PHOTO);
                    assertThat(temp.resolve(name.toString())).hasBinaryContent(PHOTO);
                });
    }

    private PhotoStorage storage() {
        return new PhotoStorage(temp.toString());
    }
}
