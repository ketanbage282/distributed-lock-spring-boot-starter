package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Thrown when a lock cannot be acquired in time. Maps to 409 Conflict in Spring MVC apps. */
@ResponseStatus(HttpStatus.CONFLICT)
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