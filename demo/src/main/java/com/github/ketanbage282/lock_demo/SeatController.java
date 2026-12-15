package com.github.ketanbage282.lock_demo;

import java.util.Map;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/seats")
public class SeatController {

    private final BookingService bookingService;
    private final StringRedisTemplate redis;

    public SeatController(BookingService bookingService, StringRedisTemplate redis) {
        this.bookingService = bookingService;
        this.redis = redis;
    }

    @PostMapping("/{seatId}/book-unsafe")
    public Booking bookUnsafe(@PathVariable("seatId") String seatId, @RequestParam("user") String user) {
        return bookingService.bookWithoutLock(seatId, user);
    }

    @PostMapping("/{seatId}/book")
    public Booking book(@PathVariable("seatId") String seatId, @RequestParam("user") String user) {
        return bookingService.bookWithLock(seatId, user);
    }

    @GetMapping("/{seatId}")
    public Map<String, String> owner(@PathVariable("seatId") String seatId) {
        String owner = redis.opsForValue().get("demo:seat:" + seatId);
        return Map.of("seatId", seatId, "owner", owner == null ? "nobody" : owner);
    }

    @DeleteMapping("/{seatId}")
    public Map<String, String> reset(@PathVariable("seatId") String seatId) {
        redis.delete("demo:seat:" + seatId);
        return Map.of("seatId", seatId, "owner", "nobody");
    }
}