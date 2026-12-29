package com.dawn.common.core.constant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@DisplayName("ErrorCode contract & reason parity gate")
class ErrorCodeParityTest {

    private static final Pattern UPPER_SNAKE = Pattern.compile("^[A-Z][A-Z0-9_]*$");
    private static final Pattern LOWER_SNAKE = Pattern.compile("^[a-z][a-z0-9_]*$");

    @Test
    @DisplayName("every ErrorCode uses unique UPPER_SNAKE_CASE name and lower_snake_case reason")
    void allCodesAndReasonsWellFormed() {
        assertThat(ErrorCode.values()).isNotEmpty();
        Set<String> names = new HashSet<>();
        Set<String> reasons = new HashSet<>();
        for (ErrorCode code : ErrorCode.values()) {
            assertThat(code.code()).matches(UPPER_SNAKE);
            assertThat(names.add(code.code()))
                    .as("Duplicate ErrorCode name: %s", code.code())
                    .isTrue();
            assertThat(code.reason()).matches(LOWER_SNAKE);
            assertThat(reasons.add(code.reason()))
                    .as("Duplicate ErrorCode reason: %s", code.reason())
                    .isTrue();
            assertThat(code.format())
                    .as("Blank message for ErrorCode %s", code.code())
                    .isNotBlank();
        }
    }

    @Test
    @DisplayName("every ErrorCode template formats cleanly with sample args")
    void allTemplatesFormatCleanly() {
        for (ErrorCode code : ErrorCode.values()) {
            assertThatCode(() -> code.format("arg0", "arg1"))
                    .as("Invalid format template on %s", code.code())
                    .doesNotThrowAnyException();
        }
    }
}
