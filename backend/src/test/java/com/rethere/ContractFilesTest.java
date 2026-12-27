package com.rethere;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 데이터 저장소에서 처음 받은 파일이 빠지거나 바뀌지 않았는지 본다 (contracts/README.md). DB 없이 돈다.
 * CI 기록이 공개되므로 실패해도 파일, 표, 칸의 이름만 적고 내용은 적지 않는다.
 */
class ContractFilesTest {

    private static final String LOCK = "data.lock.json";
    private static final String VIEW = "public_view.json";
    static final List<String> TABLES =
            List.of("works", "places", "place_aliases", "appearances", "scenes", "sources", "place_status");

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    /** 이 저장소의 V 파일이 처음 표 7개에 넣어야 하는 줄 수. 받은 데이터가 없으면 모두 0이다. */
    static Map<String, Long> expectedRows() {
        return check(root().resolve("contracts"), root().resolve("backend/src/main/resources/db/migration"));
    }

    /** 저장소의 맨 위 폴더. 맨 위에서 켜도, backend/에서 켜도 찾는다. */
    static Path root() {
        Path root = Path.of("").toAbsolutePath();
        while (!Files.exists(root.resolve("contracts/README.md"))) {
            root = root.getParent();
            require(root != null, "contracts 폴더를 찾지 못했다");
        }
        return root;
    }

    private static Map<String, Long> check(Path contracts, Path migrations) {
        List<Path> seeds;
        try (var files = Files.list(migrations)) {
            seeds = files.filter(file -> file.getFileName().toString().matches("V.+__seed\\.sql")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        var found = new TreeSet<String>();
        for (String name : List.of(LOCK, VIEW)) {
            if (Files.exists(contracts.resolve(name))) {
                found.add(name);
            }
        }
        var rows = new LinkedHashMap<String, Long>();
        if (found.isEmpty() && seeds.isEmpty()) {
            TABLES.forEach(table -> rows.put(table, 0L));
            return rows;
        }
        require(found.contains(LOCK), LOCK + "이 없다");
        require(found.contains(VIEW), VIEW + "이 없다");
        require(seeds.size() == 1, "V…__seed.sql은 하나여야 하는데 " + seeds.size() + "개다");

        JsonNode lock = json(contracts.resolve(LOCK));
        names(lock, LOCK, "data_version", "dataset_commit", "sha256", "rows");
        text(lock, "data_version", "data-v[1-9][0-9]*");
        text(lock, "dataset_commit", "[0-9a-f]{40}");

        JsonNode hashes = lock.get("sha256");
        names(hashes, "sha256", "schema.sql", "seed.sql", VIEW);
        // schema.sql은 저장소에 두지 않아서 형식만 본다
        text(hashes, "schema.sql", "[0-9a-f]{64}");
        require(text(hashes, "seed.sql", "[0-9a-f]{64}").equals(sha256(seeds.getFirst())), "seed.sql의 SHA-256이 다르다");
        require(text(hashes, VIEW, "[0-9a-f]{64}").equals(sha256(contracts.resolve(VIEW))), VIEW + "의 SHA-256이 다르다");
        JsonNode places = json(contracts.resolve(VIEW)).get("places");
        require(places != null && places.isArray(), VIEW + "에 places 목록이 없다");

        JsonNode counts = lock.get("rows");
        names(counts, "rows", TABLES.toArray(String[]::new));
        for (String table : TABLES) {
            JsonNode count = counts.get(table);
            require(count.isIntegralNumber() && count.canConvertToLong() && count.longValue() >= 0,
                    "rows의 " + table + "은 0 이상의 정수여야 한다");
            rows.put(table, count.longValue());
        }
        return rows;
    }

    private static JsonNode json(Path file) {
        try {
            return JSON.readTree(bytes(file));
        } catch (JacksonException e) {
            // 원래 오류에는 파일의 내용이 들어 있을 수 있어서 잇지 않는다
            throw new IllegalStateException(file.getFileName() + "을 JSON으로 읽을 수 없거나 같은 이름이 두 번 있다");
        }
    }

    private static void names(JsonNode node, String where, String... wanted) {
        require(node.isObject(), where + "은 이름과 값의 묶음이어야 한다");
        var missing = new TreeSet<>(Set.of(wanted));
        missing.removeAll(node.propertyNames());
        require(missing.isEmpty(), where + "에 빠진 이름이 있다: " + missing);
        require(node.size() == wanted.length, where + "에 모르는 이름이 있다");
    }

    private static String text(JsonNode node, String name, String pattern) {
        JsonNode value = node.get(name);
        require(value.isString() && value.stringValue().matches(pattern), name + "의 형식이 다르다");
        return value.stringValue();
    }

    /** 줄바꿈을 맞추지 않고 파일의 바이트 그대로 센다. */
    private static String sha256(Path file) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes(file)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] bytes(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalStateException(message);
        }
    }

    // ---------- 이 저장소 ----------

    @Test
    void 받은_파일이_빠지거나_바뀌지_않았다() {
        assertThat(expectedRows()).containsOnlyKeys(TABLES);
    }

    // ---------- 지어낸 파일 ----------

    private static final String SEED = "-- 지어낸 데이터\nINSERT INTO works (id, title, type) VALUES\n(1, '지어낸 작품', '드라마');\n";
    private static final String PUBLIC_VIEW = "{\"설명\": \"지어낸 것\", \"places\": [{\"name\": \"지어낸 장소\"}]}\n";

    @TempDir
    Path contracts;

    @TempDir
    Path migrations;

    @BeforeEach
    void 다른_V_파일도_있다() throws IOException {
        Files.writeString(migrations.resolve("V1__schema.sql"), "-- 표");
    }

    private void receive() throws IOException {
        Files.writeString(migrations.resolve("V8__seed.sql"), SEED);
        Files.writeString(contracts.resolve(VIEW), PUBLIC_VIEW);
        Files.writeString(contracts.resolve(LOCK), """
                {
                  "data_version": "data-v1",
                  "dataset_commit": "%s",
                  "sha256": {
                    "schema.sql": "%s",
                    "seed.sql": "%s",
                    "public_view.json": "%s"
                  },
                  "rows": {
                    "works": 1,
                    "places": 2,
                    "place_aliases": 0,
                    "appearances": 3,
                    "scenes": 4,
                    "sources": 5,
                    "place_status": 2
                  }
                }
                """.formatted("a".repeat(40), "b".repeat(64), sha256(migrations.resolve("V8__seed.sql")),
                sha256(contracts.resolve(VIEW))));
    }

    private void change(Path file, UnaryOperator<String> change) throws IOException {
        String before = Files.readString(file);
        String after = change.apply(before);
        assertThat(after).as("시험이 파일을 바꾸지 못했다").isNotEqualTo(before);
        Files.writeString(file, after);
    }

    private void fails(String message) {
        assertThatThrownBy(() -> check(contracts, migrations)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(message).hasNoCause()
                .message().doesNotContain("지어낸");
    }

    @Test
    void 하나도_없으면_아직_받지_않은_것이다() {
        assertThat(check(contracts, migrations)).containsOnlyKeys(TABLES).allSatisfy((table, n) -> assertThat(n).isZero());
    }

    @Test
    void 모두_맞으면_줄_수를_돌려준다() throws IOException {
        receive();
        assertThat(check(contracts, migrations)).isEqualTo(Map.of("works", 1L, "places", 2L, "place_aliases", 0L,
                "appearances", 3L, "scenes", 4L, "sources", 5L, "place_status", 2L));
    }

    @ParameterizedTest
    @CsvSource({"data.lock.json, data.lock.json이 없다", "public_view.json, public_view.json이 없다", "V8__seed.sql, 0개다"})
    void 하나라도_빠지면_실패한다(String name, String message) throws IOException {
        receive();
        Files.delete((name.startsWith("V") ? migrations : contracts).resolve(name));
        fails(message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"data.lock.json", "public_view.json", "V8__seed.sql"})
    void 하나만_있어도_실패한다(String name) throws IOException {
        receive();
        for (String other : List.of("data.lock.json", "public_view.json", "V8__seed.sql")) {
            if (!other.equals(name)) {
                Files.delete((other.startsWith("V") ? migrations : contracts).resolve(other));
            }
        }
        fails(name.equals(LOCK) ? "public_view.json이 없다" : "data.lock.json이 없다");
    }

    @Test
    void 초기_데이터가_두_개면_실패한다() throws IOException {
        receive();
        Files.copy(migrations.resolve("V8__seed.sql"), migrations.resolve("V9__seed.sql"));
        fails("2개다");
    }

    @Test
    void 한_글자만_바뀌어도_실패한다() throws IOException {
        receive();
        change(migrations.resolve("V8__seed.sql"), text -> text.replace("작품'", "작품.'"));
        fails("seed.sql의 SHA-256이 다르다");

        receive();
        change(contracts.resolve(VIEW), text -> text.replace("장소", "장소."));
        fails("public_view.json의 SHA-256이 다르다");
    }

    @Test
    void 줄바꿈만_바뀌어도_실패한다() throws IOException {
        receive();
        change(migrations.resolve("V8__seed.sql"), text -> text.replace("\n", "\r\n"));
        fails("seed.sql의 SHA-256이 다르다");

        receive();
        change(contracts.resolve(VIEW), text -> text.replace("\n", "\r\n"));
        fails("public_view.json의 SHA-256이 다르다");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"\"", "null", "1", "\"v1\"", "\"data-v0\"", "\"data-v1 \"", "\"data-v1.0\""})
    void 버전의_형식을_본다(String value) throws IOException {
        receive();
        change(contracts.resolve(LOCK), text -> text.replace("\"data-v1\"", value));
        fails("data_version의 형식");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"\"", "null", "true", "\"abc1234\"", "\"zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz\""})
    void 커밋의_형식을_본다(String value) throws IOException {
        receive();
        change(contracts.resolve(LOCK), text -> text.replace("\"" + "a".repeat(40) + "\"", value));
        fails("dataset_commit의 형식");
    }

    @ParameterizedTest
    @ValueSource(strings = {"schema.sql", "seed.sql", "public_view.json"})
    void 해시의_형식을_본다(String name) throws IOException {
        for (String value : List.of("\"\"", "null", "7", "\"" + "a".repeat(63) + "\"", "\"" + "A".repeat(64) + "\"", "\"" + "g".repeat(64) + "\"")) {
            receive();
            change(contracts.resolve(LOCK), text -> text.replaceFirst("(\"" + name + "\": )\"[0-9a-f]{64}\"", "$1" + value));
            fails(name + "의 형식");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "1.5", "1.0", "1e2", "\"1\"", "null", "true", "[1]", "99999999999999999999"})
    void 줄_수는_0_이상의_정수다(String value) throws IOException {
        receive();
        change(contracts.resolve(LOCK), text -> text.replace("\"scenes\": 4", "\"scenes\": " + value));
        fails("rows의 scenes");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "\"works\": 1,|''|rows에 빠진 이름이 있다: [works]",
        "\"works\": 1,|\"works\": 1, \"users\": 1,|rows에 모르는 이름",
        "\"works\": 1,|\"works; DROP TABLE users\": 1,|rows에 빠진 이름이 있다: [works]",
        "\"schema.sql\":|\"schema2.sql\":|sha256에 빠진 이름이 있다: [schema.sql]",
        "\"data_version\": \"data-v1\",|''|빠진 이름이 있다: [data_version]",
        "\"rows\": {|\"지어낸 이름\": 1, \"rows\": {|data.lock.json에 모르는 이름",
        "\"works\": 1,|\"works\": 1, \"works\": 1,|같은 이름이 두 번",
        "\"data_version\": \"data-v1\",|\"data_version\": \"data-v1\", \"data_version\": \"data-v2\",|같은 이름이 두 번",
    })
    void 이름이_빠지거나_더_있거나_겹치면_실패한다(String from, String to, String message) throws IOException {
        receive();
        change(contracts.resolve(LOCK), text -> text.replace(from, to));
        fails(message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "[]", "null", "\"지어낸 글\"", "{\"지어낸", "지어낸 글", "{} {}"})
    void 기록이_깨졌으면_실패한다(String text) throws IOException {
        receive();
        Files.writeString(contracts.resolve(LOCK), text);
        fails(LOCK);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "[]", "{\"지어낸", "{\"places\": {}}", "{\"places\": [], \"places\": []}"})
    void 화면_값이_깨졌으면_해시가_맞아도_실패한다(String text) throws IOException {
        receive();
        String before = sha256(contracts.resolve(VIEW));
        Files.write(contracts.resolve(VIEW), text.getBytes(StandardCharsets.UTF_8));
        change(contracts.resolve(LOCK), lock -> lock.replace(before, sha256(contracts.resolve(VIEW))));
        fails(VIEW);
    }
}
