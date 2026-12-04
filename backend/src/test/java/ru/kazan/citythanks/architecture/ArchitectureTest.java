package ru.kazan.citythanks.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;

import java.util.List;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = ArchitectureTest.BASE_PACKAGE, importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    static final String BASE_PACKAGE = "ru.kazan.citythanks";
    private static final List<String> MODULES = List.of("identity", "event", "moderation", "participation", "reward");

    @ArchTest
    static final ArchRule domain_is_framework_free = noClasses()
            .that().resideInAPackage(BASE_PACKAGE + "..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..",
                    "jakarta.persistence..",
                    "org.hibernate..",
                    "org.springframework.data.."
            )
            .because("domain не должен зависеть от Spring и инфраструктуры");

    @ArchTest
    static final ArchRule domain_does_not_depend_on_outer_layers = noClasses()
            .that().resideInAPackage(BASE_PACKAGE + "..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    BASE_PACKAGE + "..api..",
                    BASE_PACKAGE + "..infra..",
                    BASE_PACKAGE + "..web.."
            )
            .because("domain — чистая логика, зависимости идут сверху вниз");

    @ArchTest
    static final ArchRule modules_depend_only_on_api_of_other_modules = moduleBoundaryRule();

    @ArchTest
    static final ArchRule shared_does_not_depend_on_business_modules = noClasses()
            .that().resideInAPackage(BASE_PACKAGE + ".shared..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    MODULES.stream().map(module -> BASE_PACKAGE + "." + module + "..").toArray(String[]::new)
            )
            .because("shared — нижний слой, он не должен знать о бизнес-модулях");

    private static ArchRule moduleBoundaryRule() {
        ArchRule combined = null;
        for (String module : MODULES) {
            for (String other : MODULES) {
                if (module.equals(other)) {
                    continue;
                }
                ArchRule rule = noClasses()
                        .that().resideInAPackage(BASE_PACKAGE + "." + module + "..")
                        .should().dependOnClassesThat(foreignModuleClasses(other))
                        .because("модуль " + module + " должен обращаться к " + other + " только через "
                                + other + ".api")
                        .allowEmptyShould(true);
                combined = combined == null ? rule : CompositeArchRule.of(combined).and(rule);
            }
        }
        if (combined == null) {
            throw new IllegalStateException("Нет модулей для проверки границ");
        }
        return combined;
    }

    private static DescribedPredicate<JavaClass> foreignModuleClasses(String module) {
        String modulePackage = BASE_PACKAGE + "." + module + "..";
        String apiPackage = BASE_PACKAGE + "." + module + ".api..";
        return resideInAPackage(modulePackage).and(not(resideInAPackage(apiPackage)));
    }
}
