package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/** Registers the aspect once the lock client exists and AspectJ is on the classpath. */
@AutoConfiguration(after = DistributedLockAutoConfiguration.class)
@ConditionalOnClass(name = "org.aspectj.lang.ProceedingJoinPoint")
@ConditionalOnProperty(prefix = "distributed-lock", name = "enabled",
        havingValue = "true", matchIfMissing = true)
@ConditionalOnBean(DistributedLockClient.class)
public class DistributedLockAspectAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public LockKeyResolver lockKeyResolver() {
        return new LockKeyResolver();
    }

    @Bean
    @ConditionalOnMissingBean
    public DistributedLockAspect distributedLockAspect(DistributedLockClient client,
                                                       DistributedLockProperties props, LockKeyResolver resolver) {
        return new DistributedLockAspect(client, props, resolver);
    }
}