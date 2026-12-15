package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Thrown when the lock store (Redis) cannot be reached. Maps to 503 in Spring MVC apps. */
@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
public class LockStoreException extends RuntimeException {

    public LockStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}