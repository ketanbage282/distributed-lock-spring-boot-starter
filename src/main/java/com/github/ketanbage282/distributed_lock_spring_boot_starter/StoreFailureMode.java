package com.github.ketanbage282.distributed_lock_spring_boot_starter;

public enum StoreFailureMode {
    /** Throw when the lock store is unavailable, so nothing runs without the lock. Safe default. */
    FAIL_CLOSED,
    /** Run the method without the lock when the lock store is unavailable. */
    FAIL_OPEN
}