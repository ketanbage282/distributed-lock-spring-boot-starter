package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class MicrometerLockMetricsTest {

    @Test
    void recordsAcquisitionsReleasesAndWaitTime() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerLockMetrics metrics = new MicrometerLockMetrics(registry);

        metrics.acquisition("acquired");
        metrics.acquisition("acquired");
        metrics.acquisition("timeout");
        metrics.release("released");
        metrics.waited(Duration.ofMillis(50));

        assertThat(registry.counter("lock.acquisitions", "outcome", "acquired").count()).isEqualTo(2.0);
        assertThat(registry.counter("lock.acquisitions", "outcome", "timeout").count()).isEqualTo(1.0);
        assertThat(registry.counter("lock.releases", "outcome", "released").count()).isEqualTo(1.0);
        assertThat(registry.timer("lock.wait").count()).isEqualTo(1);
    }
}