package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.data.redis.RedisConnectionFailureException;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class LockStoreFailureTest {

    static class FlakyStore implements LockStore {

        final AtomicBoolean failAcquire = new AtomicBoolean();
        final AtomicBoolean failRelease = new AtomicBoolean();

        @Override
        public Optional<String> tryAcquire(String key, Duration lease) {
            if (failAcquire.get()) {
                throw new RedisConnectionFailureException("down");
            }
            return Optional.of("token");
        }

        @Override
        public boolean release(String key, String token) {
            if (failRelease.get()) {
                throw new RedisConnectionFailureException("down");
            }
            return true;
        }

        @Override
        public boolean renew(String key, String token, Duration lease) {
            return true;
        }
    }

    public static class Service {

        private final AtomicInteger calls = new AtomicInteger();

        public int calls() {
            return calls.get();
        }

        @DistributedLock(key = "'k'", leaseTime = "10s")
        public String work() {
            calls.incrementAndGet();
            return "done";
        }
    }

    @Configuration
    @EnableAspectJAutoProxy
    static class Config {

        @Bean
        FlakyStore flakyStore() {
            return new FlakyStore();
        }

        @Bean
        Service service() {
            return new Service();
        }

        @Bean
        SimpleMeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Config.class)
            .withConfiguration(AutoConfigurations.of(
                    DistributedLockAutoConfiguration.class,
                    DistributedLockAspectAutoConfiguration.class));

    @Test
    void failClosedThrowsAndTheMethodDoesNotRun() {
        runner.run(ctx -> {
            ctx.getBean(FlakyStore.class).failAcquire.set(true);
            Service service = ctx.getBean(Service.class);

            assertThatThrownBy(service::work).isInstanceOf(LockStoreException.class);

            assertThat(service.calls()).isZero();
            assertThat(ctx.getBean(SimpleMeterRegistry.class)
                    .counter("lock.acquisitions", "outcome", "store_unavailable").count()).isEqualTo(1.0);
        });
    }

    @Test
    void failOpenRunsTheMethodWithoutTheLock() {
        runner.withPropertyValues("distributed-lock.on-store-failure=FAIL_OPEN").run(ctx -> {
            ctx.getBean(FlakyStore.class).failAcquire.set(true);
            Service service = ctx.getBean(Service.class);

            assertThat(service.work()).isEqualTo("done");

            assertThat(service.calls()).isEqualTo(1);
        });
    }

    @Test
    void releaseFailureDoesNotBreakTheMethodResult() {
        runner.run(ctx -> {
            ctx.getBean(FlakyStore.class).failRelease.set(true);
            Service service = ctx.getBean(Service.class);

            assertThat(service.work()).isEqualTo("done");

            assertThat(ctx.getBean(SimpleMeterRegistry.class)
                    .counter("lock.releases", "outcome", "error").count()).isEqualTo(1.0);
        });
    }
}