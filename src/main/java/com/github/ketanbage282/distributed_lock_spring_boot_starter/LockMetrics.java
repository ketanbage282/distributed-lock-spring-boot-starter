package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.time.Duration;

public interface LockMetrics {

    LockMetrics NOOP = new LockMetrics() {
    };

    /** acquired, timeout or store_unavailable. */
    default void acquisition(String outcome) {
    }

    /** released, lease_lost or error. */
    default void release(String outcome) {
    }

    /** How long the caller waited for the lock. */
    default void waited(Duration duration) {
    }
}