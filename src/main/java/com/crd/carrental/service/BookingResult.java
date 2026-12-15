package com.crd.carrental.service;

import com.crd.carrental.model.CarType;
import com.crd.carrental.model.Reservation;
import java.time.LocalDateTime;

/** Outcome of a reservation attempt. Sealed so callers can switch over it exhaustively. */
public sealed interface BookingResult {

    /** The reservation was made. */
    record Confirmed(Reservation reservation) implements BookingResult { }

    /** At some point in the requested period, every car of the type is already booked. */
    record SoldOut(CarType carType, LocalDateTime start, int days) implements BookingResult { }
}
