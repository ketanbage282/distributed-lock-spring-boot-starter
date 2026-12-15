# distributed-lock-spring-boot-starter

[![CI](https://github.com/ketanbage282/distributed-lock-spring-boot-starter/actions/workflows/ci.yml/badge.svg)](https://github.com/ketanbage282/distributed-lock-spring-boot-starter/actions/workflows/ci.yml)
[![](https://jitpack.io/v/ketanbage282/distributed-lock-spring-boot-starter.svg)](https://jitpack.io/#ketanbage282/distributed-lock-spring-boot-starter)

Distributed locks for Spring Boot with a single annotation, backed by Redis.

> **Status: v0.1.0.** First release. The lock core, `@DistributedLock` aspect, lease renewal, failure modes and metrics are implemented and covered by tests, including two-instance behaviour in the demo.
## Why

When several app instances run the same code, `synchronized` is not enough. Two instances can book the same seat, run the same scheduled job twice, or update the same account at once. This starter gives you a lock that works across instances, with safe release and automatic expiry.

## Install (JitPack)

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>

<dependency>
  <groupId>com.github.ketanbage282</groupId>
  <artifactId>distributed-lock-spring-boot-starter</artifactId>
  <version>v0.1.0</version>
</dependency>
```

Your app needs Spring Data Redis and a running Redis.

## Usage

```java
@DistributedLock(key = "'seat:' + #seatId", waitTime = "2s", leaseTime = "30s")
public Booking bookSeat(String seatId, String userId) {
    // only one caller per seatId runs this at a time, across all instances
}
```

| Attribute | Meaning |
|---|---|
| `key` | SpEL expression for the lock key |
| `waitTime` | How long to wait for the lock (default `0s`, fail immediately) |
| `leaseTime` | How long the lock lives if it is never released |

If the lock can't be acquired in time, `LockNotAcquiredException` is thrown (mapped to `409 Conflict` in web apps).

## Configuration

```yaml
distributed-lock:
  enabled: true
  key-prefix: "lock:"
  default-wait-time: 0s
  default-lease-time: 30s
  watchdog: true
  on-store-failure: FAIL_CLOSED
```

| Property | Default | Meaning |
|---|---|---|
| `distributed-lock.enabled` | `true` | Turn the starter on or off |
| `distributed-lock.key-prefix` | `lock:` | Prefix for Redis keys |
| `distributed-lock.default-wait-time` | `0s` | Wait time when the annotation does not set one |
| `distributed-lock.default-lease-time` | `30s` | Lease time when the annotation does not set one |
| `distributed-lock.watchdog` | `true` | Keep extending the lease while the method runs |
| `distributed-lock.on-store-failure` | `FAIL_CLOSED` | Redis down: `FAIL_CLOSED` throws, `FAIL_OPEN` runs without the lock |

## Usage
Use the annotation on a public method of a Spring bean, and call it from another bean. Calls from inside the same class and private methods are not intercepted (a Spring proxy limitation).

Parameter names are available in the key expression (`#seatId`), and so are `#p0` and `#a0`. Compile with `-parameters` (the default with `spring-boot-starter-parent`).

If the method is also `@Transactional`, the lock is taken before the transaction starts and released after it commits.

## Behaviour

| Case | Result |
|---|---|
| Lock is free | Acquired, method runs, lock released |
| Lock is held, `waitTime` not over | Waits, then acquires when it frees up |
| Lock is held, `waitTime` over | `LockNotAcquiredException` |
| Holder crashes | Lock expires after `leaseTime` |
| Method runs longer than `leaseTime` | Watchdog extends the lease while the method runs |
| Redis unavailable | Throws (`FAIL_CLOSED`) or runs without the lock (`FAIL_OPEN`) |

## Errors

| Exception | When | Status in Spring MVC |
|---|---|---|
| `LockNotAcquiredException` | The lock could not be acquired within `waitTime` | `409 Conflict` |
| `LockStoreException` | Redis could not be reached (`FAIL_CLOSED`) | `503 Service Unavailable` |

Both are public, so an application can map them differently with its own `@ExceptionHandler`.

## Metrics

If Micrometer is on the classpath and a `MeterRegistry` bean exists, the starter publishes:

| Metric | Tag | Values |
|---|---|---|
| `lock.acquisitions` | `outcome` | `acquired`, `timeout`, `store_unavailable` |
| `lock.releases` | `outcome` | `released`, `lease_lost`, `error` |
| `lock.wait` (timer) | none | time spent waiting for the lock |

`lease_lost` means the lock expired or was removed before the method finished. Without Micrometer the starter runs normally and records nothing.

## How it works

1. Acquire: `SET key <random token> NX PX <lease>`.
2. Release: a Lua script deletes the key only if its value is still your token.
3. A watchdog renews the lease with an owner-checked Lua `PEXPIRE` while the method runs.

- One Redis instance, not Redlock. A Redis failover can let two holders overlap briefly.
- A long GC pause or network stall can outlast the lease. For strict correctness use fencing tokens (planned).
- Not reentrant: a thread asking for a key it already holds waits and times out.
- If the lock is lost while a method is running, the method is not stopped. A warning is logged and `LockHandle.isLost()` becomes true.
## Roadmap

- [x] Lock core (acquire, safe release)
- [x] `@DistributedLock` aspect
- [x] Lease renewal
- [x] Failure modes and metrics
- [x] Demo app
- [x] v0.1.0 release

Planned for later: fencing tokens, reentrant locks, Redlock (multiple Redis nodes).

## Requirements

Java 17+, Spring Boot 4.x, Redis 6+.

## License

MIT