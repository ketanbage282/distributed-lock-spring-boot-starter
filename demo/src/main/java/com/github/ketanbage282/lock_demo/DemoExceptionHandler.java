package com.github.ketanbage282.lock_demo;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.github.ketanbage282.distributed_lock_spring_boot_starter.LockNotAcquiredException;

@RestControllerAdvice
public class DemoExceptionHandler {

    @ExceptionHandler(SeatTakenException.class)
    public ResponseEntity<Map<String, String>> seatTaken(SeatTakenException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "seat_taken", "message", e.getMessage()));
    }

    @ExceptionHandler(LockNotAcquiredException.class)
    public ResponseEntity<Map<String, String>> lockBusy(LockNotAcquiredException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "lock_busy", "message", e.getMessage()));
    }
}