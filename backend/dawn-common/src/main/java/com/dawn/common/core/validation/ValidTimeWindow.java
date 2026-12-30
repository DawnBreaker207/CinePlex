package com.dawn.common.core.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Validates that {@code endField} is strictly after (or equal to, when {@code allowEqual=true})
 * {@code startField}. Null values are ignored so {@code @NotNull} handles requiredness.
 */
@Documented
@Constraint(validatedBy = TimeWindowValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidTimeWindow {
    String message() default "End time must be after start time";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    String startField() default "startTime";

    String endField() default "endTime";

    boolean allowEqual() default false;
}
