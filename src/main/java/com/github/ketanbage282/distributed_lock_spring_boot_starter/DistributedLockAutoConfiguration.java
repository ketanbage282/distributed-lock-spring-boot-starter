package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

@AutoConfiguration(afterName = {
        "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration",
        "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration"
})
@EnableConfigurationProperties(DistributedLockProperties.class)
@ConditionalOnProperty(prefix = "distributed-lock", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class DistributedLockAutoConfiguration {

    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean(LockStore.class)
    public LockStore lockStore(StringRedisTemplate redis, DistributedLockProperties props) {
        return new RedisLockStore(redis, props.getKeyPrefix());
    }

    @Bean(destroyMethod = "shutdown")
    @ConditionalOnBean(LockStore.class)
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "distributed-lock", name = "watchdog",
            havingValue = "true", matchIfMissing = true)
    public LeaseWatchdog leaseWatchdog(LockStore store) {
        return new LeaseWatchdog(store);
    }

    @Bean
    @ConditionalOnBean(LockStore.class)
    @ConditionalOnMissingBean
    public DistributedLockClient distributedLockClient(LockStore store,
                                                       ObjectProvider<LeaseWatchdog> watchdog) {
        return new DistributedLockClient(store, watchdog.getIfAvailable());
    }
}