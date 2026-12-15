package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

public class DistributedLockClient {

    private static final long MIN_SLEEP_MILLIS = 10;
    private static final long MAX_SLEEP_MILLIS = 50;

    private final LockStore store;
    private final LeaseWatchdog watchdog; // null means no lease renewal

    public DistributedLockClient(LockStore store) {
        this(store, null);
    }

    public DistributedLockClient(LockStore store, LeaseWatchdog watchdog) {
        this.store = store;
        this.watchdog = watchdog;
    }

    /**
     * Tries to acquire the lock, retrying until waitTime has passed. A waitTime of zero means
     * try exactly once. Returns empty if the lock could not be acquired in time, or if the
     * calling thread was interrupted while waiting.
     */
    public Optional<LockHandle> tryAcquire(String key, Duration waitTime, Duration leaseTime) {
        if (leaseTime == null || leaseTime.isZero() || leaseTime.isNegative()) {
            throw new IllegalArgumentException("leaseTime must be positive");
        }
        long waitNanos = waitTime == null || waitTime.isNegative() ? 0 : waitTime.toNanos();
        long deadline = System.nanoTime() + waitNanos;

        while (true) {
            Optional<String> token = store.tryAcquire(key, leaseTime);
            if (token.isPresent()) {
                LockHandle handle = new LockHandle(store, key, token.get());
                if (watchdog != null) {
                    handle.attachRenewal(watchdog.start(handle, leaseTime));
                }
                return Optional.of(handle);
            }
            long remainingNanos = deadline - System.nanoTime();
            if (remainingNanos <= 0) {
                return Optional.empty();
            }
            long remainingMillis = Math.max(1, TimeUnit.NANOSECONDS.toMillis(remainingNanos));
            long sleepMillis = Math.min(remainingMillis,
                    ThreadLocalRandom.current().nextLong(MIN_SLEEP_MILLIS, MAX_SLEEP_MILLIS + 1));
            try {
                Thread.sleep(sleepMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Optional.empty();
            }
        }
    }

    /** Like tryAcquire, but throws LockNotAcquiredException instead of returning empty. */
    public LockHandle acquire(String key, Duration waitTime, Duration leaseTime) {
        return tryAcquire(key, waitTime, leaseTime)
                .orElseThrow(() -> new LockNotAcquiredException(key));
    }
}