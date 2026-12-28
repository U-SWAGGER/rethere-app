package com.rethere;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * V 파일을 더하면 latest-migration.txt도 고쳐야 한다. 두 PR이 함께 더하면 이 한 줄이 충돌해서 GitHub가 합치기를 막는다 (docs/16 5장).
 * 막혔거나 이 시험이 실패하면 {@code bash backend/next-v.sh}를 실행한다.
 */
class LatestMigrationTest {

    private static final String HELP = "bash backend/next-v.sh를 실행한다 (docs/16 5장)";

    @Test
    void 번호가_겹치거나_빠지지_않고_마지막_파일이_적혀_있다() throws IOException {
        List<String> names;
        try (Stream<Path> files = Files.list(Path.of("src/main/resources/db/migration"))) {
            names = files.map(f -> f.getFileName().toString()).sorted(Comparator.comparing(LatestMigrationTest::number))
                    .toList();
        }
        int last = number(names.getLast());

        // V21은 쓰지 않고 지나갔다. 빈 번호가 있으면 이미 적용한 것보다 작은 번호가 나중에 들어올 수 있다
        assertThat(names.stream().map(LatestMigrationTest::number)).as(HELP)
                .containsExactlyElementsOf(IntStream.rangeClosed(1, last).filter(n -> n != 21).boxed().toList());
        assertThat(Files.readString(Path.of("latest-migration.txt")).strip()).as(HELP).isEqualTo(names.getLast());
    }

    private static int number(String name) {
        return Integer.parseInt(name.substring(1, name.indexOf("__")));
    }
}
