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
    private final LockMetrics metrics;

    public DistributedLockClient(LockStore store) {
        this(store, null, LockMetrics.NOOP);
    }

    public DistributedLockClient(LockStore store, LeaseWatchdog watchdog) {
        this(store, watchdog, LockMetrics.NOOP);
    }

    public DistributedLockClient(LockStore store, LeaseWatchdog watchdog, LockMetrics metrics) {
        this.store = store;
        this.watchdog = watchdog;
        this.metrics = metrics;
    }

    /**
     * Tries to acquire the lock, retrying until waitTime has passed. A waitTime of zero means
     * try exactly once. Returns empty if the lock could not be acquired in time, or if the
     * calling thread was interrupted while waiting.
     *
     * @throws LockStoreException if the lock store could not be reached
     */
    public Optional<LockHandle> tryAcquire(String key, Duration waitTime, Duration leaseTime) {
        if (leaseTime == null || leaseTime.isZero() || leaseTime.isNegative()) {
            throw new IllegalArgumentException("leaseTime must be positive");
        }
        long begin = System.nanoTime();
        long waitNanos = waitTime == null || waitTime.isNegative() ? 0 : waitTime.toNanos();
        long deadline = begin + waitNanos;

        while (true) {
            Optional<String> token;
            try {
                token = store.tryAcquire(key, leaseTime);
            } catch (RuntimeException e) {
                metrics.acquisition("store_unavailable");
                throw new LockStoreException("Could not reach the lock store for '" + key + "'", e);
            }
            if (token.isPresent()) {
                metrics.acquisition("acquired");
                metrics.waited(Duration.ofNanos(System.nanoTime() - begin));
                LockHandle handle = new LockHandle(store, key, token.get(), metrics);
                if (watchdog != null) {
                    handle.attachRenewal(watchdog.start(handle, leaseTime));
                }
                return Optional.of(handle);
            }
            long remainingNanos = deadline - System.nanoTime();
            if (remainingNanos <= 0) {
                return timedOut(begin);
            }
            long remainingMillis = Math.max(1, TimeUnit.NANOSECONDS.toMillis(remainingNanos));
            long sleepMillis = Math.min(remainingMillis,
                    ThreadLocalRandom.current().nextLong(MIN_SLEEP_MILLIS, MAX_SLEEP_MILLIS + 1));
            try {
                Thread.sleep(sleepMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return timedOut(begin);
            }
        }
    }

    private Optional<LockHandle> timedOut(long begin) {
        metrics.acquisition("timeout");
        metrics.waited(Duration.ofNanos(System.nanoTime() - begin));
        return Optional.empty();
    }

    /**
     * Like tryAcquire, but throws LockNotAcquiredException instead of returning empty.
     *
     * @throws LockStoreException if the lock store could not be reached
     */
    public LockHandle acquire(String key, Duration waitTime, Duration leaseTime) {
        return tryAcquire(key, waitTime, leaseTime)
                .orElseThrow(() -> new LockNotAcquiredException(key));
    }
}