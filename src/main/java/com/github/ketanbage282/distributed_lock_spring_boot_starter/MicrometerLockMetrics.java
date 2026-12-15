package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.time.Duration;

import io.micrometer.core.instrument.MeterRegistry;

public class MicrometerLockMetrics implements LockMetrics {

    private final MeterRegistry registry;

    public MicrometerLockMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void acquisition(String outcome) {
        registry.counter("lock.acquisitions", "outcome", outcome).increment();
    }

    @Override
    public void release(String outcome) {
        registry.counter("lock.releases", "outcome", outcome).increment();
    }

    @Override
    public void waited(Duration duration) {
        registry.timer("lock.wait").record(duration);
    }
}