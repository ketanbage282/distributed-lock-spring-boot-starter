package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class DistributedLockWatchdogTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static LettuceConnectionFactory factory;
    static StringRedisTemplate template;
    static RedisLockStore store;
    static LeaseWatchdog watchdog;
    static DistributedLockClient withWatchdog;
    static DistributedLockClient withoutWatchdog;

    @BeforeAll
    static void setUp() {
        factory = new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        factory.afterPropertiesSet();
        template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        store = new RedisLockStore(template, "wd-lock:");
        watchdog = new LeaseWatchdog(store);
        withWatchdog = new DistributedLockClient(store, watchdog);
        withoutWatchdog = new DistributedLockClient(store);
    }

    @AfterAll
    static void tearDown() {
        watchdog.shutdown();
        factory.destroy();
    }

    private static void waitUntil(BooleanSupplier condition, long timeoutMillis) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMillis;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > end) {
                throw new AssertionError("Condition not met within " + timeoutMillis + " ms");
            }
            Thread.sleep(20);
        }
    }

    // ---------- store level ----------

    @Test
    void renewExtendsTheLease() throws Exception {
        String token = store.tryAcquire("renew", Duration.ofMillis(500)).orElseThrow();
        Thread.sleep(300);

        assertThat(store.renew("renew", token, Duration.ofSeconds(5))).isTrue();
        Thread.sleep(600); // past the original 500 ms lease

        assertThat(store.tryAcquire("renew", Duration.ofSeconds(5))).isEmpty(); // still held
        assertThat(store.release("renew", token)).isTrue();
    }

    @Test
    void renewWithWrongTokenFails() {
        String token = store.tryAcquire("renew-wrong", Duration.ofSeconds(30)).orElseThrow();

        assertThat(store.renew("renew-wrong", "someone-else", Duration.ofSeconds(30))).isFalse();

        store.release("renew-wrong", token);
    }

    @Test
    void renewAfterExpiryFailsAndDoesNotBringTheLockBack() throws Exception {
        String token = store.tryAcquire("renew-expired", Duration.ofMillis(200)).orElseThrow();
        Thread.sleep(400);

        assertThat(store.renew("renew-expired", token, Duration.ofSeconds(30))).isFalse();
        assertThat(store.tryAcquire("renew-expired", Duration.ofSeconds(30))).isPresent(); // key was not recreated
    }

    // ---------- watchdog level ----------

    @Test
    void watchdogKeepsTheLockPastItsLease() throws Exception {
        LockHandle handle = withWatchdog.acquire("long", Duration.ZERO, Duration.ofMillis(600));

        Thread.sleep(2000); // more than three times the lease

        assertThat(store.tryAcquire("long", Duration.ofSeconds(5))).isEmpty(); // still held
        assertThat(handle.isLost()).isFalse();
        assertThat(handle.release()).isTrue();
        assertThat(store.tryAcquire("long", Duration.ofSeconds(5))).isPresent();
    }

    @Test
    void withoutTheWatchdogTheLockExpires() throws Exception {
        LockHandle handle = withoutWatchdog.acquire("short", Duration.ZERO, Duration.ofMillis(400));

        Thread.sleep(800);

        assertThat(store.tryAcquire("short", Duration.ofSeconds(5))).isPresent(); // someone else got it
        assertThat(handle.release()).isFalse(); // our late release must not touch their lock
    }

    @Test
    void watchdogDetectsALostLock() throws Exception {
        LockHandle handle = withWatchdog.acquire("lost", Duration.ZERO, Duration.ofMillis(600));

        template.delete("wd-lock:lost"); // simulate a Redis restart or a manual delete

        waitUntil(handle::isLost, 3000);
        assertThat(handle.release()).isFalse();
    }

    @Test
    void releaseStopsTheRenewals() throws Exception {
        LockHandle handle = withWatchdog.acquire("stopped", Duration.ZERO, Duration.ofMillis(600));
        assertThat(handle.release()).isTrue();

        Thread.sleep(1000); // renewals must not bring the lock back

        assertThat(store.tryAcquire("stopped", Duration.ofSeconds(5))).isPresent();
    }
}