package com.rethere;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.util.List;
import java.util.stream.Stream;

/** 4계층과 컨텍스트의 규칙(docs/20 8장). 옮긴 폴더에만 건다. SQL로 남의 표를 읽는 것은 잡지 못한다. */
@AnalyzeClasses(packages = "com.rethere", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    /** 컨텍스트를 옮기면 WAITING에서 여기로 옮겨 적고, 아래에 그 컨텍스트의 규칙 둘을 더한다. */
    private static final List<String> MOVED_FOLDERS = List.of("settlement", "review");
    private static final String MOVED = "com.rethere.[" + String.join("|", MOVED_FOLDERS) + "]";

    /** 아직 옮기지 않아 계층을 검사하지 않는 폴더. 새 컨텍스트는 여기에 더하지 않고 4계층으로 만든다. */
    private static final List<String> WAITING = List.of("friend", "list", "notification", "place", "trip", "user", "work");

    /** 컨텍스트가 아니라 도구인 폴더 (docs/20 3장). */
    private static final List<String> TOOLS = List.of("global", "photo", "trash");

    @ArchTest
    static void 모든_폴더는_옮겼는지_적혀_있다(JavaClasses classes) {
        assertThat(classes.stream().map(c -> c.getPackageName().split("\\.")).filter(p -> p.length > 2).map(p -> p[2]).distinct())
                .as("새 폴더는 4계층으로 만들어 MOVED_FOLDERS에 적고, 없앤 폴더는 목록에서 지운다")
                .containsExactlyInAnyOrderElementsOf(Stream.of(MOVED_FOLDERS, WAITING, TOOLS).flatMap(List::stream).toList());
    }

    @ArchTest
    static final ArchRule 도메인은_바깥_계층과_Spring과_JPA를_모른다 = noClasses().that().resideInAPackage(MOVED + ".domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..application..", "..presentation..", "..infrastructure..",
                    "org.springframework..", "jakarta..", "java.sql..", "com.fasterxml..", "tools.jackson..");

    @ArchTest
    static final ArchRule application은_바깥_계층과_HTTP와_저장하는_법을_모른다 = noClasses().that()
            .resideInAPackage(MOVED + ".application..")
            .should().dependOnClassesThat().resideInAnyPackage("..presentation..", "..infrastructure..", "jakarta..",
                    "java.sql..", "org.springframework.http..", "org.springframework.web..", "org.springframework.jdbc..",
                    "org.springframework.data..");

    @ArchTest
    static final ArchRule presentation은_도메인과_저장하는_법을_모른다 = noClasses().that()
            .resideInAPackage(MOVED + ".presentation..")
            .should().dependOnClassesThat().resideInAnyPackage("com.rethere.*.domain..", "..infrastructure..", "jakarta..",
                    "java.sql..", "org.springframework.jdbc..", "org.springframework.data..");

    @ArchTest
    static final ArchRule 정산은_다른_컨텍스트의_문과_이벤트만_안다 = knowsOnlyDoorsOfOthers("settlement");

    @ArchTest
    static final ArchRule 다른_컨텍스트는_정산의_문과_이벤트만_안다 = isKnownOnlyByDoors("settlement");

    @ArchTest
    static final ArchRule 리뷰는_다른_컨텍스트의_문과_이벤트만_안다 = knowsOnlyDoorsOfOthers("review");

    @ArchTest
    static final ArchRule 다른_컨텍스트는_리뷰의_문과_이벤트만_안다 = isKnownOnlyByDoors("review");

    @ArchTest
    static final ArchRule 사진_도구는_infrastructure에서만_부른다 = noClasses().that().resideInAPackage(MOVED + "..")
            .and().resideOutsideOfPackage("..infrastructure..")
            .should().dependOnClassesThat().resideInAPackage("com.rethere.photo..");

    /** photo는 컨텍스트가 아니라 도구다 (docs/20 3장). */
    private static ArchRule knowsOnlyDoorsOfOthers(String context) {
        String own = "com.rethere." + context + "..";
        return noClasses().that().resideInAPackage(own)
                .should().dependOnClassesThat(resideInAPackage("com.rethere..").and(not(resideInAnyPackage(own,
                        "com.rethere.global..", "com.rethere.photo..", "com.rethere.*.application.usecase..",
                        "com.rethere.*.domain.event.."))));
    }

    private static ArchRule isKnownOnlyByDoors(String context) {
        String own = "com.rethere." + context;
        return noClasses().that().resideOutsideOfPackage(own + "..")
                .should().dependOnClassesThat(resideInAPackage(own + "..").and(not(resideInAnyPackage(
                        own + ".application.usecase..", own + ".domain.event.."))));
    }
}
