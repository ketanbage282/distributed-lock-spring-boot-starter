package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.UUID;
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

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class DistributedLockMetricsTest {

    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static {
        REDIS.start();
    }

    public static class Service {

        private final AtomicInteger running = new AtomicInteger();

        public int running() {
            return running.get();
        }

        @DistributedLock(key = "'ok:' + #id", leaseTime = "10s")
        public String ok(String id) {
            return id;
        }

        @DistributedLock(key = "'busy:' + #id", waitTime = "0s", leaseTime = "10s")
        public String busy(String id, long holdMillis) throws InterruptedException {
            running.incrementAndGet();
            try {
                Thread.sleep(holdMillis);
                return id;
            } finally {
                running.decrementAndGet();
            }
        }
    }

    @Configuration
    @EnableAspectJAutoProxy
    static class Config {

        @Bean
        LettuceConnectionFactory connectionFactory() {
            return new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        }

        @Bean
        StringRedisTemplate stringRedisTemplate(LettuceConnectionFactory factory) {
            return new StringRedisTemplate(factory);
        }

        @Bean
        SimpleMeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }

        @Bean
        Service service() {
            return new Service();
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Config.class)
            .withConfiguration(AutoConfigurations.of(
                    DistributedLockAutoConfiguration.class,
                    DistributedLockAspectAutoConfiguration.class));

    private static String uniqueId() {
        return UUID.randomUUID().toString();
    }

    @Test
    void acquiredReleasedAndWaitTimeAreCounted() {
        runner.run(ctx -> {
            Service service = ctx.getBean(Service.class);
            SimpleMeterRegistry registry = ctx.getBean(SimpleMeterRegistry.class);

            service.ok(uniqueId());
            service.ok(uniqueId());

            assertThat(registry.counter("lock.acquisitions", "outcome", "acquired").count()).isEqualTo(2.0);
            assertThat(registry.counter("lock.releases", "outcome", "released").count()).isEqualTo(2.0);
            assertThat(registry.timer("lock.wait").count()).isEqualTo(2);
        });
    }

    @Test
    void timeoutIsCounted() {
        runner.run(ctx -> {
            Service service = ctx.getBean(Service.class);
            SimpleMeterRegistry registry = ctx.getBean(SimpleMeterRegistry.class);
            String id = uniqueId();
            ExecutorService pool = Executors.newSingleThreadExecutor();
            Future<String> holder = pool.submit(() -> service.busy(id, 1500));

            long end = System.currentTimeMillis() + 5000;
            while (service.running() == 0) {
                if (System.currentTimeMillis() > end) {
                    throw new AssertionError("The first caller never started");
                }
                Thread.sleep(20);
            }

            assertThatThrownBy(() -> service.busy(id, 0)).isInstanceOf(LockNotAcquiredException.class);
            holder.get(10, TimeUnit.SECONDS);
            pool.shutdown();

            assertThat(registry.counter("lock.acquisitions", "outcome", "acquired").count()).isEqualTo(1.0);
            assertThat(registry.counter("lock.acquisitions", "outcome", "timeout").count()).isEqualTo(1.0);
            assertThat(registry.counter("lock.releases", "outcome", "released").count()).isEqualTo(1.0);
        });
    }

    @Test
    void aLostLockIsCountedAsLeaseLost() {
        runner.run(ctx -> {
            DistributedLockClient client = ctx.getBean(DistributedLockClient.class);
            StringRedisTemplate template = ctx.getBean(StringRedisTemplate.class);
            SimpleMeterRegistry registry = ctx.getBean(SimpleMeterRegistry.class);

            LockHandle handle = client.acquire("lost-key", Duration.ZERO, Duration.ofSeconds(30));
            template.delete("lock:lost-key"); // simulate a Redis restart or a manual delete

            assertThat(handle.release()).isFalse();
            assertThat(registry.counter("lock.releases", "outcome", "lease_lost").count()).isEqualTo(1.0);
        });
    }
}