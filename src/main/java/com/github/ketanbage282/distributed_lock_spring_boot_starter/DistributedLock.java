package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface DistributedLock {

    /** SpEL expression for the lock key, for example {@code "'seat:' + #seatId"}. */
    String key();

    /** How long to wait for the lock, for example "2s" or "500ms". Empty means the configured default. */
    String waitTime() default "";

    /** How long the lock lives if never released, for example "30s". Empty means the configured default. */
    String leaseTime() default "";
}