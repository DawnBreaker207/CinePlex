package com.dawn.common.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.beans.BeanWrapperImpl;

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
        if (start instanceof Comparable<?> comparable && end.getClass().isInstance(start)) {
            int cmp = compare(comparable, end);
            return allowEqual ? cmp <= 0 : cmp < 0;
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private int compare(Comparable<?> start, Object end) {
        return ((Comparable<Object>) start).compareTo(end);
    }
}
