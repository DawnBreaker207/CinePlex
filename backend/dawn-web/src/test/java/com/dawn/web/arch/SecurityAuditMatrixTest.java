package com.dawn.web.arch;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Parameterized security audit gate: ensures every handler method mapped under "/admin"
 * declares {@link PreAuthorize} on the method or enclosing controller class.
 */
@DisplayName("Security Audit Matrix: /admin endpoint authorization")
class SecurityAuditMatrixTest {

    @Test
    void everyAdminEndpointMustDeclarePreAuthorize() {
        var classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.dawn");

        List<String> violations = new ArrayList<>();
        for (JavaClass jc : classes) {
            if (!jc.isAnnotatedWith(RestController.class)) continue;
            String classPrefix = extractMappingPrefix(jc);
            boolean classHasPreAuth = jc.isAnnotatedWith(PreAuthorize.class);

            for (JavaMethod m : jc.getMethods()) {
                String methodPath = extractMethodMapping(m);
                if (methodPath == null) continue;
                String full = (classPrefix + methodPath).replace("//", "/");
                if (full.contains("/admin") && !classHasPreAuth && !m.isAnnotatedWith(PreAuthorize.class)) {
                    violations.add(jc.getSimpleName() + "." + m.getName() + " -> " + full);
                }
            }
        }
        assertThat(violations)
                .as("Every /admin/** endpoint must declare @PreAuthorize on class or method")
                .isEmpty();
    }

    @Test
    void controllersMustUseAuthorizationExpressionsNotRawHasAnyRoleLiterals() {
        var classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.dawn");

        List<String> violations = new ArrayList<>();
        for (JavaClass jc : classes) {
            if (!jc.isAnnotatedWith(RestController.class)) continue;
            if (jc.isAnnotatedWith(PreAuthorize.class)) {
                String expr = jc.getAnnotationOfType(PreAuthorize.class).value();
                if (expr.contains("hasAnyRole(") && !expr.contains("@securityPolicy.")) {
                    violations.add(jc.getSimpleName() + " (class): " + expr);
                }
            }
            for (JavaMethod m : jc.getMethods()) {
                if (m.isAnnotatedWith(PreAuthorize.class)) {
                    String expr = m.getAnnotationOfType(PreAuthorize.class).value();
                    if (expr.contains("hasAnyRole(") && !expr.contains("@securityPolicy.")) {
                        violations.add(jc.getSimpleName() + "." + m.getName() + ": " + expr);
                    }
                }
            }
        }
        assertThat(violations)
                .as("Use AuthorizationExpressions.* instead of raw Spring hasAnyRole(...) literals")
                .isEmpty();
    }

    private String extractMappingPrefix(JavaClass jc) {
        if (!jc.isAnnotatedWith(RequestMapping.class)) return "";
        RequestMapping rm = jc.getAnnotationOfType(RequestMapping.class);
        if (rm.value().length > 0) return rm.value()[0];
        if (rm.path().length > 0) return rm.path()[0];
        return "";
    }

    private String extractMethodMapping(JavaMethod m) {
        if (m.isAnnotatedWith(GetMapping.class)) return firstPath(m.getAnnotationOfType(GetMapping.class).value());
        if (m.isAnnotatedWith(PostMapping.class)) return firstPath(m.getAnnotationOfType(PostMapping.class).value());
        if (m.isAnnotatedWith(PutMapping.class)) return firstPath(m.getAnnotationOfType(PutMapping.class).value());
        if (m.isAnnotatedWith(DeleteMapping.class)) return firstPath(m.getAnnotationOfType(DeleteMapping.class).value());
        if (m.isAnnotatedWith(PatchMapping.class)) return firstPath(m.getAnnotationOfType(PatchMapping.class).value());
        return null;
    }

    private String firstPath(String[] values) {
        return values.length > 0 ? values[0] : "";
    }
}
