package com.rethere.photo;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 사진 파일을 넣고, 읽고, 지운다. 지금은 서버의 폴더에 둔다. 누가 볼 수 있는지는 부르는 쪽이 확인한다.
 *
 * <p>폴더나 디스크의 문제는 {@link UncheckedIOException}이다. 사진이 없는 것과 다르므로 404로 바꾸지 않는다.
 * 폴더는 처음 저장할 때 만든다. 그전에 read나 delete를 부르면 폴더가 없으므로 이 오류가 난다.
 * DB의 트랜잭션이 취소돼도 파일은 되돌아가지 않는다. 저장한 뒤 DB에 적지 못했으면 부르는 쪽이 delete를 부른다.
 */
@Component
public class PhotoStorage {

    private static final Logger log = LoggerFactory.getLogger(PhotoStorage.class);

    private final Path dir;
    // 디스크의 문제만 센다. 없는 사진을 연 것은 세지 않는다 (docs/22 4장). Spring Boot가 같은 곳으로 모아 준다
    private final Counter saveFailures = failures("save");
    private final Counter readFailures = failures("read");
    private final Counter deleteFailures = failures("delete");

    PhotoStorage(@Value("${rethere.photo-dir}") String dir) {
        if (dir.isBlank()) {
            // 빈 값은 서버를 켠 폴더를 뜻하게 되어 다른 파일과 섞인다
            throw new IllegalArgumentException("PHOTO_DIR이 비어 있다");
        }
        this.dir = Path.of(dir).toAbsolutePath().normalize();
    }

    /**
     * 저장하고 새로 만든 이름을 돌려준다. 받은 그대로 저장한다.
     *
     * @param photo 사진이 맞는지 확인하고 위치 정보를 지운 것만 넘긴다. 여기서는 확인하지 않는다
     * @throws IllegalArgumentException 비어 있으면
     */
    public UUID save(byte[] photo) {
        if (photo == null || photo.length == 0) {
            throw new IllegalArgumentException("사진이 비어 있다");
        }
        UUID name = UUID.randomUUID();
        Path temp = null;
        try {
            Files.createDirectories(dir);
            // 다 쓴 뒤에 이름을 바꾼다. 쓰다 만 사진은 읽히지 않는다
            temp = Files.createTempFile(dir, "saving-", ".tmp");
            Files.write(temp, photo);
            move(temp, file(name));
            return name;
        } catch (IOException e) {
            deleteTemp(temp, e);
            saveFailures.increment();
            throw new UncheckedIOException("사진을 저장하지 못했다", e);
        }
    }

    /** 없으면 비어 있다. */
    public Optional<byte[]> read(UUID name) {
        try {
            return Optional.of(Files.readAllBytes(file(name)));
        } catch (NoSuchFileException e) {
            requireDir(e, readFailures);
            return Optional.empty();
        } catch (IOException e) {
            readFailures.increment();
            throw new UncheckedIOException("사진을 읽지 못했다", e);
        }
    }

    /** 이미 없어도 오류가 아니다. */
    public void delete(UUID name) {
        try {
            if (!Files.deleteIfExists(file(name))) {
                requireDir(null, deleteFailures);
            }
        } catch (IOException e) {
            deleteFailures.increment();
            throw new UncheckedIOException("사진을 지우지 못했다", e);
        }
    }

    /**
     * 부르는 쪽의 트랜잭션이 저장된 뒤에 지운다. 취소되면 지우지 않는다. 이미 저장된 뒤라서 실패해도 오류를 던지지 않는다.
     * shortcut: 지우지 못한 파일은 로그에만 남고 다시 지우지 않는다. 자주 생기면 지울 목록을 표에 두고 되풀이한다
     */
    public void deleteAfterCommit(Collection<UUID> names) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (UUID name : names) {
                    try {
                        delete(name);
                    } catch (UncheckedIOException e) {
                        log.error("사진 파일 {}을 지우지 못했다. 직접 지워야 한다", name, e);
                    }
                }
            }
        });
    }

    /** 한 번에 바꾸지 못하는 디스크면 실패한다. 복사로 대신하면 쓰다 만 사진이 읽힐 수 있다. */
    void move(Path from, Path to) throws IOException {
        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
    }

    private Path file(UUID name) {
        return dir.resolve(name.toString());
    }

    /** 폴더째 없으면 사진이 없는 것이 아니라 디스크가 연결되지 않은 것이다. */
    private void requireDir(NoSuchFileException cause, Counter failures) {
        if (!Files.isDirectory(dir)) {
            failures.increment();
            throw new UncheckedIOException("사진 폴더가 없다",
                    cause != null ? cause : new NoSuchFileException(dir.toString()));
        }
    }

    private static Counter failures(String operation) {
        return Metrics.counter("rethere.photo.failures", "operation", operation);
    }

    private static void deleteTemp(Path temp, IOException cause) {
        try {
            if (temp != null) {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            cause.addSuppressed(e);
        }
    }
}
