package com.dawn.common.infra.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a {@link org.springframework.data.domain.Pageable} controller parameter
 * whose page size is strictly hard-capped (default max 100) with safe sort defaults.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface PageSpec {
    int defaultSize() default 20;

    int maxSize() default 100;

    String defaultSort() default "";

    boolean descending() default false;
}
