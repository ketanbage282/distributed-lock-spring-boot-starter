package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class DistributedLockAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DistributedLockAutoConfiguration.class));

    @Test
    void loadsWithDefaults() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(DistributedLockProperties.class);
            assertThat(ctx.getBean(DistributedLockProperties.class).getKeyPrefix()).isEqualTo("lock:");
        });
    }

    @Test
    void canBeDisabled() {
        runner.withPropertyValues("distributed-lock.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(DistributedLockProperties.class));
    }
}