package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class LockMetricsAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DistributedLockAutoConfiguration.class));

    @Test
    void usesMicrometerWhenARegistryExists() {
        runner.withBean(SimpleMeterRegistry.class).run(ctx ->
                assertThat(ctx.getBean(LockMetrics.class)).isInstanceOf(MicrometerLockMetrics.class));
    }

    @Test
    void fallsBackToNoopWithoutARegistry() {
        runner.run(ctx ->
                assertThat(ctx.getBean(LockMetrics.class)).isSameAs(LockMetrics.NOOP));
    }
}