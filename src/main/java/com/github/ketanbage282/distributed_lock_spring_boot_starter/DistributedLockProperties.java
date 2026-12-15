package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.time.Duration;
import org.springframework.core.Ordered;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "distributed-lock")
public class DistributedLockProperties {

    private boolean enabled = true;
    private String keyPrefix = "lock:";
    private Duration defaultWaitTime = Duration.ZERO;
    private Duration defaultLeaseTime = Duration.ofSeconds(30);
    private boolean watchdog = true;
    private int order = Ordered.HIGHEST_PRECEDENCE + 100;
    private StoreFailureMode onStoreFailure = StoreFailureMode.FAIL_CLOSED;

    public StoreFailureMode getOnStoreFailure() { return onStoreFailure; }
    public void setOnStoreFailure(StoreFailureMode onStoreFailure) { this.onStoreFailure = onStoreFailure; }
    public int getOrder() { return order; }
    public void setOrder(int order) { this.order = order; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getKeyPrefix() { return keyPrefix; }
    public void setKeyPrefix(String keyPrefix) { this.keyPrefix = keyPrefix; }

    public Duration getDefaultWaitTime() { return defaultWaitTime; }
    public void setDefaultWaitTime(Duration defaultWaitTime) { this.defaultWaitTime = defaultWaitTime; }

    public Duration getDefaultLeaseTime() { return defaultLeaseTime; }
    public void setDefaultLeaseTime(Duration defaultLeaseTime) { this.defaultLeaseTime = defaultLeaseTime; }

    public boolean isWatchdog() { return watchdog; }
    public void setWatchdog(boolean watchdog) { this.watchdog = watchdog; }
}