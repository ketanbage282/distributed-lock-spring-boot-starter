package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class DistributedLockCoreTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static LettuceConnectionFactory factory;
    static RedisLockStore store;
    static DistributedLockClient client;

    @BeforeAll
    static void setUp() {
        factory = new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        factory.afterPropertiesSet();
        StringRedisTemplate template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        store = new RedisLockStore(template, "test-lock:");
        client = new DistributedLockClient(store);
    }

    @AfterAll
    static void tearDown() {
        factory.destroy();
    }

    // ---------- store level ----------

    @Test
    void onlyOneOfFiftyThreadsAcquiresTheSameLock() throws Exception {
        int threads = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return store.tryAcquire("race", Duration.ofSeconds(30)).isPresent();
            }));
        }
        start.countDown();

        long winners = 0;
        for (Future<Boolean> future : futures) {
            if (future.get(15, TimeUnit.SECONDS)) {
                winners++;
            }
        }
        pool.shutdown();

        assertThat(winners).isEqualTo(1);
    }

    @Test
    void releaseWithWrongTokenDoesNotUnlock() {
        String token = store.tryAcquire("wrong-token", Duration.ofSeconds(30)).orElseThrow();

        assertThat(store.release("wrong-token", "someone-else")).isFalse();
        assertThat(store.tryAcquire("wrong-token", Duration.ofSeconds(30))).isEmpty(); // still locked
        assertThat(store.release("wrong-token", token)).isTrue();
    }

    @Test
    void releasedLockCanBeAcquiredAgain() {
        String token = store.tryAcquire("again", Duration.ofSeconds(30)).orElseThrow();
        store.release("again", token);

        assertThat(store.tryAcquire("again", Duration.ofSeconds(30))).isPresent();
    }

    @Test
    void expiredLeaseLetsAnotherAcquireAndLateReleaseIsHarmless() throws Exception {
        String first = store.tryAcquire("expiry", Duration.ofMillis(300)).orElseThrow();
        Thread.sleep(500);
        String second = store.tryAcquire("expiry", Duration.ofSeconds(30)).orElseThrow();

        // The first holder is late. Its release must not delete the second holder's lock.
        assertThat(store.release("expiry", first)).isFalse();
        assertThat(store.tryAcquire("expiry", Duration.ofSeconds(30))).isEmpty();
        assertThat(store.release("expiry", second)).isTrue();
    }

    // ---------- client level ----------

    @Test
    void waitingCallerAcquiresAfterTheHolderReleases() throws Exception {
        LockHandle holder = client.acquire("wait", Duration.ZERO, Duration.ofSeconds(30));
        ExecutorService pool = Executors.newSingleThreadExecutor();
        Future<Long> waiter = pool.submit(() -> {
            long begin = System.nanoTime();
            try (LockHandle ignored = client.acquire("wait", Duration.ofSeconds(5), Duration.ofSeconds(30))) {
                return (System.nanoTime() - begin) / 1_000_000;
            }
        });

        Thread.sleep(400);
        holder.release();

        long waitedMillis = waiter.get(10, TimeUnit.SECONDS);
        pool.shutdown();
        assertThat(waitedMillis).isGreaterThanOrEqualTo(300);
    }

    @Test
    void zeroWaitTimeFailsImmediatelyWhenTheLockIsHeld() {
        LockHandle holder = client.acquire("busy", Duration.ZERO, Duration.ofSeconds(30));

        assertThatThrownBy(() -> client.acquire("busy", Duration.ZERO, Duration.ofSeconds(30)))
                .isInstanceOf(LockNotAcquiredException.class)
                .hasMessageContaining("busy");

        holder.release();
    }

    @Test
    void releasingAHandleTwiceIsHarmless() {
        LockHandle handle = client.acquire("twice", Duration.ZERO, Duration.ofSeconds(30));

        assertThat(handle.release()).isTrue();
        assertThat(handle.release()).isFalse();
    }

    @Test
    void lockProtectsANonThreadSafeCounter() throws Exception {
        int threads = 20;
        int perThread = 25;
        int[] counter = {0};
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                for (int n = 0; n < perThread; n++) {
                    try (LockHandle ignored = client.acquire("counter", Duration.ofSeconds(30), Duration.ofSeconds(5))) {
                        int value = counter[0];   // read
                        Thread.yield();           // give other threads a chance to interfere
                        counter[0] = value + 1;   // write
                    }
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> future : futures) {
            future.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        // Without the lock, updates would be lost and this would be less than 500.
        assertThat(counter[0]).isEqualTo(threads * perThread);
    }
}