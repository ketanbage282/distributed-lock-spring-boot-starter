package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.time.Duration;
import java.util.Optional;

public interface LockStore {

    /** Tries once. Returns the owner token if the lock was acquired, or empty if someone else holds it. */
    Optional<String> tryAcquire(String key, Duration lease);

    /** Deletes the lock only if the token still owns it. Returns true if this call released it. */
    boolean release(String key, String token);

    /** Resets the lease to the given duration, only if the token still owns the lock. */
    boolean renew(String key, String token, Duration lease);
}