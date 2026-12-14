package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.util.concurrent.atomic.AtomicBoolean;

/** Proof that you hold a lock. Use it in try-with-resources so the lock is always released. */
public final class LockHandle implements AutoCloseable {

    private final LockStore store;
    private final String key;
    private final String token;
    private final AtomicBoolean released = new AtomicBoolean(false);

    LockHandle(LockStore store, String key, String token) {
        this.store = store;
        this.key = key;
        this.token = token;
    }

    public String key() {
        return key;
    }

    public String token() {
        return token;
    }

    /**
     * Releases the lock. Returns true if this call really released it, and false if it was
     * already released or had expired and belongs to someone else now.
     */
    public boolean release() {
        if (!released.compareAndSet(false, true)) {
            return false;
        }
        return store.release(key, token);
    }

    @Override
    public void close() {
        release();
    }
}