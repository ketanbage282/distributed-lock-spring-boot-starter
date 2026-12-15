package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;

class DistributedLockAspectTest {

    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static {
        REDIS.start();
    }

    public static class SeatService {

        private final AtomicInteger running = new AtomicInteger();
        private final AtomicInteger maxRunning = new AtomicInteger();

        // Spring wraps this bean in a proxy. Read the counters through these methods,
        // never through the fields, because a field read on a proxy does not reach the real object.
        public int running() {
            return running.get();
        }

        public int maxRunning() {
            return maxRunning.get();
        }

        @DistributedLock(key = "'seat:' + #seatId", waitTime = "10s", leaseTime = "10s")
        public String book(String seatId, long holdMillis) throws InterruptedException {
            return hold(seatId, holdMillis);
        }

        @DistributedLock(key = "'busy:' + #id", waitTime = "0s", leaseTime = "10s")
        public String busy(String id, long holdMillis) throws InterruptedException {
            return hold(id, holdMillis);
        }

        @DistributedLock(key = "'fail:' + #id", leaseTime = "10s")
        public void failing(String id) {
            throw new IllegalStateException("boom");
        }

        @DistributedLock(key = "'long:' + #id", waitTime = "0s", leaseTime = "1s")
        public String longRunning(String id, long holdMillis) throws InterruptedException {
            return hold(id, holdMillis);
        }

        private String hold(String id, long millis) throws InterruptedException {
            int now = running.incrementAndGet();
            maxRunning.accumulateAndGet(now, Math::max);
            try {
                Thread.sleep(millis);
                return id;
            } finally {
                running.decrementAndGet();
            }
        }
    }

    @Configuration
    @EnableAspectJAutoProxy
    static class TestConfig {

        @Bean
        LettuceConnectionFactory connectionFactory() {
            return new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        }

        @Bean
        StringRedisTemplate stringRedisTemplate(LettuceConnectionFactory factory) {
            return new StringRedisTemplate(factory);
        }

        @Bean
        SeatService seatService() {
            return new SeatService();
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class)
            .withConfiguration(AutoConfigurations.of(
                    DistributedLockAutoConfiguration.class,
                    DistributedLockAspectAutoConfiguration.class));

    private static String uniqueId() {
        return UUID.randomUUID().toString();
    }

    private static void waitUntilRunning(SeatService service) throws InterruptedException {
        long end = System.currentTimeMillis() + 5000;
        while (service.running() == 0) {
            if (System.currentTimeMillis() > end) {
                throw new AssertionError("The first caller never started");
            }
            Thread.sleep(20);
        }
    }

    @Test
    void callsWithTheSameKeyRunOneAtATime() {
        runner.run(ctx -> {
            SeatService service = ctx.getBean(SeatService.class);
            String seat = uniqueId();
            ExecutorService pool = Executors.newFixedThreadPool(8);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return service.book(seat, 100);
                }));
            }
            start.countDown();

            for (Future<String> future : futures) {
                assertThat(future.get(30, TimeUnit.SECONDS)).isEqualTo(seat);
            }
            pool.shutdown();
            assertThat(service.maxRunning()).isEqualTo(1);
        });
    }

    @Test
    void callsWithDifferentKeysRunInParallel() {
        runner.run(ctx -> {
            SeatService service = ctx.getBean(SeatService.class);
            String seatA = uniqueId();
            String seatB = uniqueId();
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch start = new CountDownLatch(1);
            Future<String> a = pool.submit(() -> {
                start.await();
                return service.book(seatA, 500);
            });
            Future<String> b = pool.submit(() -> {
                start.await();
                return service.book(seatB, 500);
            });
            start.countDown();

            a.get(30, TimeUnit.SECONDS);
            b.get(30, TimeUnit.SECONDS);
            pool.shutdown();
            assertThat(service.maxRunning()).isEqualTo(2);
        });
    }

    @Test
    void lockIsReleasedWhenTheMethodThrows() {
        runner.run(ctx -> {
            SeatService service = ctx.getBean(SeatService.class);
            String id = uniqueId();

            assertThatThrownBy(() -> service.failing(id)).isInstanceOf(IllegalStateException.class);
            // The default wait time is zero. If the lock had leaked, this would be LockNotAcquiredException.
            assertThatThrownBy(() -> service.failing(id)).isInstanceOf(IllegalStateException.class);
        });
    }

    @Test
    void busyLockWithZeroWaitThrowsLockNotAcquired() {
        runner.run(ctx -> {
            SeatService service = ctx.getBean(SeatService.class);
            String id = uniqueId();
            ExecutorService pool = Executors.newSingleThreadExecutor();
            Future<String> holder = pool.submit(() -> service.busy(id, 1500));

            waitUntilRunning(service);

            assertThatThrownBy(() -> service.busy(id, 0)).isInstanceOf(LockNotAcquiredException.class);
            assertThat(holder.get(10, TimeUnit.SECONDS)).isEqualTo(id);
            pool.shutdown();
        });
    }

    @Test
    void longMethodKeepsTheLockPastItsLease() {
        runner.run(ctx -> {
            SeatService service = ctx.getBean(SeatService.class);
            String id = uniqueId();
            ExecutorService pool = Executors.newSingleThreadExecutor();
            Future<String> holder = pool.submit(() -> service.longRunning(id, 2500));

            waitUntilRunning(service);
            Thread.sleep(1800); // longer than the 1 s lease

            assertThatThrownBy(() -> service.longRunning(id, 0)).isInstanceOf(LockNotAcquiredException.class);
            assertThat(holder.get(10, TimeUnit.SECONDS)).isEqualTo(id);
            pool.shutdown();
        });
    }
}