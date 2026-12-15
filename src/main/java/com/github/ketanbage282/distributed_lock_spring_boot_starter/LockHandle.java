package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/** Proof that you hold a lock. Use it in try-with-resources so the lock is always released. */
public final class LockHandle implements AutoCloseable {

    private final LockStore store;
    private final String key;
    private final String token;
    private final LockMetrics metrics;
    private final AtomicBoolean released = new AtomicBoolean(false);
    private volatile boolean lost;
    private volatile ScheduledFuture<?> renewal;

    LockHandle(LockStore store, String key, String token, LockMetrics metrics) {
        this.store = store;
        this.key = key;
        this.token = token;
        this.metrics = metrics;
    }

    public String key() {
        return key;
    }

    public String token() {
        return token;
    }

    /** True once the watchdog found that this lock no longer belongs to us. */
    public boolean isLost() {
        return lost;
    }

    public boolean isReleased() {
        return released.get();
    }

    void markLost() {
        lost = true;
    }

    void attachRenewal(ScheduledFuture<?> future) {
        renewal = future;
        if (released.get()) {
            future.cancel(false);
        }
    }

    /**
     * Releases the lock. Returns true if this call really released it, and false if it was
     * already released or had expired and belongs to someone else now.
     *
     * @throws LockStoreException if the lock store could not be reached
     */
    public boolean release() {
        if (!released.compareAndSet(false, true)) {
            return false;
        }
        ScheduledFuture<?> future = renewal;
        if (future != null) {
            future.cancel(false); // stop renewing before deleting the key
        }
        boolean deleted;
        try {
            deleted = store.release(key, token);
        } catch (RuntimeException e) {
            metrics.release("error");
            throw new LockStoreException("Could not release lock '" + key + "'", e);
        }
        metrics.release(deleted ? "released" : "lease_lost");
        return deleted;
    }

    @Override
    public void close() {
        release();
    }
}