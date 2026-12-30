package com.dawn.common.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.beans.BeanWrapperImpl;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Bean Validation validator for {@link ValidTimeWindow}.
 */
public class TimeWindowValidator implements ConstraintValidator<ValidTimeWindow, Object> {

    private String startField;
    private String endField;
    private boolean allowEqual;

    @Override
    public void initialize(ValidTimeWindow constraintAnnotation) {
        this.startField = constraintAnnotation.startField();
        this.endField = constraintAnnotation.endField();
        this.allowEqual = constraintAnnotation.allowEqual();
    }

    @Override
    public boolean isValid(Object value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        BeanWrapperImpl wrapper = new BeanWrapperImpl(value);
        Object start = wrapper.getPropertyValue(startField);
        Object end = wrapper.getPropertyValue(endField);
        if (start == null || end == null) {
            return true;
        }
        Integer cmp = compareTemporal(start, end);
        if (cmp == null) {
            return true;
        }
        return allowEqual ? cmp <= 0 : cmp < 0;
    }

    private static Integer compareTemporal(Object start, Object end) {
        if (start instanceof LocalTime s && end instanceof LocalTime e) {
            return s.compareTo(e);
        }
        if (start instanceof LocalDate s && end instanceof LocalDate e) {
            return s.compareTo(e);
        }
        if (start instanceof LocalDateTime s && end instanceof LocalDateTime e) {
            return s.compareTo(e);
        }
        if (start instanceof Instant s && end instanceof Instant e) {
            return s.compareTo(e);
        }
        return null;
    }
}
