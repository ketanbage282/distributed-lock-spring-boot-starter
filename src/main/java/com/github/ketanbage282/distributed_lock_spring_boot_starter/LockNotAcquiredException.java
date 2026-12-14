package com.github.ketanbage282.distributed_lock_spring_boot_starter;

public class LockNotAcquiredException extends RuntimeException {

    private final String key;

    public LockNotAcquiredException(String key) {
        super("Could not acquire lock '" + key + "'");
        this.key = key;
    }

    public String getKey() {
        return key;
    }
}