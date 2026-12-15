package com.github.ketanbage282.lock_demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.github.ketanbage282.distributed_lock_spring_boot_starter.DistributedLock;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);
    private static final long WORK_MILLIS = 1500; // pretend to talk to a database and a payment provider

    private final StringRedisTemplate redis;
    private final String instance;

    public BookingService(StringRedisTemplate redis, @Value("${instance.name}") String instance) {
        this.redis = redis;
        this.instance = instance;
    }

    /** No lock. Two callers can both see the seat as free and both book it. */
    public Booking bookWithoutLock(String seatId, String userId) {
        return book(seatId, userId);
    }

    /** One caller per seat at a time, across all instances. A second caller waits up to 5 seconds. */
    @DistributedLock(key = "'seat:' + #seatId", waitTime = "5s", leaseTime = "10s")
    public Booking bookWithLock(String seatId, String userId) {
        return book(seatId, userId);
    }

    private Booking book(String seatId, String userId) {
        String redisKey = "demo:seat:" + seatId;
        String owner = redis.opsForValue().get(redisKey);   // check
        if (owner != null) {
            log.info("[{}] seat {} already taken by {}, rejecting {}", instance, seatId, owner, userId);
            throw new SeatTakenException(seatId, owner);
        }
        sleep(WORK_MILLIS);                                  // time window for the race
        redis.opsForValue().set(redisKey, userId);           // act
        log.info("[{}] booked seat {} for {}", instance, seatId, userId);
        return new Booking(seatId, userId, instance, "BOOKED");
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}