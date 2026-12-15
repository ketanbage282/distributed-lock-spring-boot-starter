package com.github.ketanbage282.lock_demo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class SeatTakenException extends RuntimeException {

    public SeatTakenException(String seatId, String owner) {
        super("Seat " + seatId + " is already taken by " + owner);
    }
}