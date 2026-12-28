package com.rethere;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** 4계층과 컨텍스트의 규칙(docs/20 8장). 옮긴 폴더에만 건다. SQL로 남의 표를 읽는 것은 잡지 못한다. */
@AnalyzeClasses(packages = "com.rethere", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    /** 컨텍스트를 옮기면 com.rethere.[settlement|review]처럼 더한다. */
    private static final String MOVED = "com.rethere.settlement";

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
    static final ArchRule 정산은_다른_컨텍스트의_문과_이벤트만_안다 = noClasses().that()
            .resideInAPackage("com.rethere.settlement..")
            .should().dependOnClassesThat(resideInAPackage("com.rethere..").and(not(resideInAnyPackage(
                    "com.rethere.settlement..", "com.rethere.global..", "com.rethere.*.application.usecase..",
                    "com.rethere.*.domain.event.."))));

    @ArchTest
    static final ArchRule 다른_컨텍스트는_정산의_문과_이벤트만_안다 = noClasses().that()
            .resideOutsideOfPackage("com.rethere.settlement..")
            .should().dependOnClassesThat(resideInAPackage("com.rethere.settlement..").and(not(resideInAnyPackage(
                    "com.rethere.settlement.application.usecase..", "com.rethere.settlement.domain.event.."))));
}
