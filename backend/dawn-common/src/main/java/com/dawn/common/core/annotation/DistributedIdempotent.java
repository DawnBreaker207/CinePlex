package com.dawn.common.core.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Prevents concurrent or duplicate execution of the annotated method using Redis {@code SET NX EX}.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DistributedIdempotent {

    String prefix() default "idemp:";

    /** SpEL expression resolved against method parameters. */
    String key();

    long ttlSeconds() default 30;

    /**
     * When true, Redis unavailability fails closed with 503 Service Unavailable.
     * Financial/payment endpoints should set this to true.
     */
    boolean failClosed() default false;
}
