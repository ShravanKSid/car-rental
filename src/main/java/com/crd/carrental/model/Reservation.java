package com.crd.carrental.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable booking of one car of a given type for the half-open interval [start, end).
 */
public record Reservation(
        UUID id,
        Customer customer,
        CarType carType,
        LocalDateTime start,
        LocalDateTime end,
        BigDecimal totalPrice) {

    public Reservation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(customer, "customer");
        Objects.requireNonNull(carType, "carType");
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        Objects.requireNonNull(totalPrice, "totalPrice");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("end must be after start");
        }
        if (totalPrice.signum() < 0) {
            throw new IllegalArgumentException("totalPrice must not be negative");
        }
    }

    /** Number of rental days. */
    public long days() {
        return ChronoUnit.DAYS.between(start, end);
    }

    /**
     * Whether this reservation overlaps [from, to). Intervals are half-open, so a booking
     * that ends at T does not clash with one that starts at T.
     */
    public boolean overlaps(LocalDateTime from, LocalDateTime to) {
        return start.isBefore(to) && from.isBefore(end);
    }
}
