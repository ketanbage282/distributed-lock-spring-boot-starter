package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.lang.reflect.Method;
import java.time.Duration;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;

@Aspect
public class DistributedLockAspect implements Ordered {

    private static final Logger log = LoggerFactory.getLogger(DistributedLockAspect.class);

    private final DistributedLockClient client;
    private final DistributedLockProperties props;
    private final LockKeyResolver resolver;

    public DistributedLockAspect(DistributedLockClient client, DistributedLockProperties props,
                                 LockKeyResolver resolver) {
        this.client = client;
        this.props = props;
        this.resolver = resolver;
    }

    @Around("@annotation(distributedLock)")
    public Object around(ProceedingJoinPoint joinPoint, DistributedLock distributedLock) throws Throwable {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        String key = resolver.resolve(distributedLock.key(), method, joinPoint.getArgs(), joinPoint.getTarget());
        Duration waitTime = Durations.parse(distributedLock.waitTime(), props.getDefaultWaitTime());
        Duration leaseTime = Durations.parse(distributedLock.leaseTime(), props.getDefaultLeaseTime());

        LockHandle handle;
        try {
            handle = client.acquire(key, waitTime, leaseTime); // may throw LockNotAcquiredException
        } catch (LockStoreException e) {
            if (props.getOnStoreFailure() == StoreFailureMode.FAIL_OPEN) {
                log.warn("Lock store unavailable, running without the lock '{}' (fail-open)", key, e);
                return joinPoint.proceed();
            }
            throw e; // FAIL_CLOSED: nothing runs without the lock
        }
        try {
            return joinPoint.proceed();
        } finally {
            releaseQuietly(handle);
        }
    }

    private void releaseQuietly(LockHandle handle) {
        try {
            if (!handle.release()) {
                log.warn("Lock '{}' was no longer held when the method finished. The lease probably "
                        + "expired. Consider a longer leaseTime.", handle.key());
            }
        } catch (RuntimeException e) {
            // Never let a release problem hide the method's own result or exception.
            log.warn("Could not release lock '{}'", handle.key(), e);
        }
    }

    @Override
    public int getOrder() {
        return props.getOrder();
    }
}