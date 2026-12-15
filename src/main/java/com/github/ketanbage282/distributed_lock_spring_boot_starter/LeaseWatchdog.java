package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Keeps extending the lease of held locks until they are released. */
public class LeaseWatchdog {

    private static final Logger log = LoggerFactory.getLogger(LeaseWatchdog.class);

    private final LockStore store;
    private final ScheduledExecutorService scheduler;

    public LeaseWatchdog(LockStore store) {
        this.store = store;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "distributed-lock-watchdog");
            thread.setDaemon(true); // never keeps the JVM alive
            return thread;
        });
    }

    /** Starts renewing the handle's lease every lease/3. Returns the task so it can be cancelled. */
    ScheduledFuture<?> start(LockHandle handle, Duration lease) {
        long periodMillis = Math.max(10, lease.toMillis() / 3);
        return scheduler.scheduleWithFixedDelay(() -> renew(handle, lease),
                periodMillis, periodMillis, TimeUnit.MILLISECONDS);
    }

    private void renew(LockHandle handle, Duration lease) {
        // An exception escaping this method would silently stop all future renewals, so catch everything.
        try {
            if (handle.isReleased() || handle.isLost()) {
                return;
            }
            if (!store.renew(handle.key(), handle.token(), lease) && !handle.isReleased()) {
                handle.markLost();
                log.warn("Lock '{}' was lost: it expired or was removed while the method was still running",
                        handle.key());
            }
        } catch (RuntimeException e) {
            log.warn("Could not renew lock '{}', will retry", handle.key(), e);
        }
    }

    public void shutdown() {
        scheduler.shutdownNow();
    }
}