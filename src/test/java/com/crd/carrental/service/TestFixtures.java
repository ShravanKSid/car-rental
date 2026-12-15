package com.crd.carrental.service;

import com.crd.carrental.model.CarType;
import com.crd.carrental.model.Customer;
import com.crd.carrental.model.Reservation;
import com.crd.carrental.pricing.DailyRatePricingPolicy;
import com.crd.carrental.pricing.PricingPolicy;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.fail;

/** Shared test data. The clock is fixed so "start in the past" checks are deterministic. */
final class TestFixtures {

    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-12T09:00:00Z"), ZoneOffset.UTC);
    static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 20, 10, 0);
    static final Customer ALICE = new Customer("C-1", "Alice Smith", "alice@example.com");
    static final Customer BOB = new Customer("C-2", "Bob Jones", "bob@example.com");

    static final PricingPolicy PRICING = new DailyRatePricingPolicy(Map.of(
            CarType.SEDAN, new BigDecimal("45.00"),
            CarType.SUV, new BigDecimal("70.00"),
            CarType.VAN, new BigDecimal("95.00")));

    private TestFixtures() { }

    static RentalService serviceWithFleet(int sedans, int suvs, int vans) {
        return new RentalService(
                Map.of(CarType.SEDAN, sedans, CarType.SUV, suvs, CarType.VAN, vans), PRICING, CLOCK);
    }

    static Reservation confirmed(BookingResult result) {
        return switch (result) {
            case BookingResult.Confirmed(var reservation) -> reservation;
            case BookingResult.SoldOut soldOut -> fail("Expected a confirmation but got " + soldOut);
        };
    }
}
