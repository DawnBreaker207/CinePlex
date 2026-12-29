package com.dawn.web.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

public class ModularArchitectureTest {

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(
                        "com.dawn.booking", "com.dawn.catalog", "com.dawn.cinema",
                        "com.dawn.identity", "com.dawn.notification", "com.dawn.payment",
                        "com.dawn.report", "com.dawn.ai", "com.dawn.common", "com.dawn.web");
    }

    private static final String INTERNAL_OTHER_BOOKING = "com.dawn.catalog.internal..";
    private static final String INTERNAL_OTHER_CINEMA = "com.dawn.cinema.internal..";
    private static final String INTERNAL_OTHER_IDENTITY = "com.dawn.identity.internal..";

    @Test
    void booking_mustNotImportInternalOfOtherModules() {
        ArchRule rule = noClasses().that().resideInAPackage("com.dawn.booking..")
                .should().accessClassesThat().resideInAnyPackage(
                        INTERNAL_OTHER_BOOKING, INTERNAL_OTHER_CINEMA, INTERNAL_OTHER_IDENTITY);
        rule.check(classes);
    }

    @Test
    void payment_mustNotImportInternalOfOtherModules() {
        ArchRule rule = noClasses().that().resideInAPackage("com.dawn.payment..")
                .should().accessClassesThat().resideInAnyPackage(
                        INTERNAL_OTHER_IDENTITY, "com.dawn.identity.service..", "com.dawn.identity.repository..");
        rule.check(classes);
    }

    @Test
    void ai_mustNotImportInternalOfOtherModules() {
        ArchRule rule = noClasses().that().resideInAPackage("com.dawn.ai..")
                .should().accessClassesThat().resideInAnyPackage(
                        "com.dawn.identity.internal..", "com.dawn.identity.service..", "com.dawn.identity.repository..",
                        "com.dawn.booking.internal..", "com.dawn.booking.service..", "com.dawn.booking.repository..",
                        "com.dawn.payment.internal..", "com.dawn.payment.service..", "com.dawn.payment.repository..",
                        "com.dawn.catalog.internal..", "com.dawn.catalog.repository..",
                        "com.dawn.report.internal..", "com.dawn.report.service..", "com.dawn.report.repository..");
        rule.check(classes);
    }

    @Test
    void common_mustNotDependOnAnyModulePackage() {
        ArchRule rule = noClasses().that().resideInAPackage("com.dawn.common..")
                .should().accessClassesThat().resideInAnyPackage(
                        "com.dawn.booking..", "com.dawn.catalog..", "com.dawn.cinema..",
                        "com.dawn.identity..", "com.dawn.notification..", "com.dawn.payment..",
                        "com.dawn.report..", "com.dawn.ai..");
        rule.check(classes);
    }

    @Test
    void crossModuleDependencies_mustNotImportInternalImpl() {
        ArchRule rule = noClasses().that().resideOutsideOfPackage("com.dawn.catalog..")
                .should().dependOnClassesThat().resideInAPackage("com.dawn.catalog.internal.impl..");
        rule.check(classes);
    }

    @Test
    void controllersMustNotBeTransactional() {
        noClasses()
                .that().resideInAPackage("..controller..")
                .and().haveSimpleNameEndingWith("Controller")
                .should().beAnnotatedWith(Transactional.class)
                .check(classes);

        methods()
                .that().areDeclaredInClassesThat().resideInAPackage("..controller..")
                .and().areDeclaredInClassesThat().haveSimpleNameEndingWith("Controller")
                .should().notBeAnnotatedWith(Transactional.class)
                .check(classes);
    }

    @Test
    void controllersMustNotDependOnRepositories() {
        noClasses()
                .that().resideInAPackage("..controller..")
                .and().haveSimpleNameEndingWith("Controller")
                .should().dependOnClassesThat().resideInAPackage("..repository..")
                .check(classes);
    }

    @Test
    void controllersMustNotInjectServiceImplDirectly() {
        noClasses()
                .that().resideInAPackage("..controller..")
                .and().haveSimpleNameEndingWith("Controller")
                .should().dependOnClassesThat().resideInAPackage("..service.impl..")
                .check(classes);
    }

    @Test
    void noAutowiredFieldInjection() {
        fields()
                .that().areDeclaredInClassesThat().resideInAPackage("com.dawn..")
                .should().notBeAnnotatedWith(Autowired.class)
                .check(classes);
    }

    @Test
    void scheduledMethodsMustResideInJobSchedulerOrPublisherClasses() {
        methods()
                .that().areAnnotatedWith(Scheduled.class)
                .should().beDeclaredInClassesThat().haveSimpleNameEndingWith("Job")
                .orShould().beDeclaredInClassesThat().haveSimpleNameEndingWith("Scheduler")
                .orShould().beDeclaredInClassesThat().haveSimpleNameEndingWith("Publisher")
                .check(classes);
    }

    @Test
    void noStaticNowBypassingClock() {
        noClasses()
                .that().resideInAPackage("com.dawn..")
                .and().resideOutsideOfPackage("..config..")
                .should().callMethod(java.time.Instant.class, "now")
                .orShould().callMethod(java.time.LocalDate.class, "now")
                .orShould().callMethod(java.time.LocalDateTime.class, "now")
                .orShould().callMethod(java.time.ZonedDateTime.class, "now")
                .orShould().callMethod(java.time.OffsetDateTime.class, "now")
                .check(classes);
    }
}
