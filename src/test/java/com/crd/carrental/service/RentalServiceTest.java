package com.crd.carrental.service;

import static com.crd.carrental.service.TestFixtures.ALICE;
import static com.crd.carrental.service.TestFixtures.BOB;
import static com.crd.carrental.service.TestFixtures.CLOCK;
import static com.crd.carrental.service.TestFixtures.PRICING;
import static com.crd.carrental.service.TestFixtures.T0;
import static com.crd.carrental.service.TestFixtures.confirmed;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.crd.carrental.model.CarType;
import com.crd.carrental.model.Reservation;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RentalServiceTest {

    private RentalService service;

    @BeforeEach
    void setUp() {
        service = TestFixtures.serviceWithFleet(2, 1, 1);
    }

    private static void assertSoldOut(BookingResult result) {
        assertInstanceOf(BookingResult.SoldOut.class, result);
    }

    // --- Reserving ---

    @Test
    void reservesWhenAvailable() {
        Reservation r = confirmed(service.reserve(ALICE, CarType.SUV, T0, 3));

        assertEquals(CarType.SUV, r.carType());
        assertEquals(ALICE, r.customer());
        assertEquals(T0, r.start());
        assertEquals(T0.plusDays(3), r.end());
    }

    @Test
    void chargesPriceFromPricingPolicy() {
        Reservation r = confirmed(service.reserve(ALICE, CarType.SUV, T0, 3));
        assertEquals(new BigDecimal("210.00"), r.totalPrice());
    }

    @Test
    void rejectsWhenTypeSoldOutForOverlappingDates() {
        confirmed(service.reserve(ALICE, CarType.SUV, T0, 3));
        assertSoldOut(service.reserve(BOB, CarType.SUV, T0.plusDays(1), 1));
    }

    @Test
    void allowsBackToBackBookings() {
        confirmed(service.reserve(ALICE, CarType.VAN, T0, 2));
        confirmed(service.reserve(BOB, CarType.VAN, T0.plusDays(2), 2));
    }

    @Test
    void sameCarTypeIsAvailableOnNonOverlappingDates() {
        confirmed(service.reserve(ALICE, CarType.SUV, T0, 2));
        confirmed(service.reserve(BOB, CarType.SUV, T0.plusDays(10), 2));
    }

    @Test
    void carTypesAreIndependent() {
        confirmed(service.reserve(ALICE, CarType.SUV, T0, 3));
        confirmed(service.reserve(BOB, CarType.SEDAN, T0, 3));
    }

    @Test
    void allowsMultipleCarsOfSameTypeUpToFleetSize() {
        confirmed(service.reserve(ALICE, CarType.SEDAN, T0, 2));
        confirmed(service.reserve(BOB, CarType.SEDAN, T0, 2));
        assertSoldOut(service.reserve(ALICE, CarType.SEDAN, T0, 2));
    }

    @Test
    void rejectsTypeWithNoCarsInFleet() {
        var noVans = TestFixtures.serviceWithFleet(1, 1, 0);
        assertSoldOut(noVans.reserve(ALICE, CarType.VAN, T0, 1));
    }

    @Test
    void soldOutResultDescribesTheRequest() {
        confirmed(service.reserve(ALICE, CarType.VAN, T0, 3));
        var result = assertInstanceOf(BookingResult.SoldOut.class, service.reserve(BOB, CarType.VAN, T0, 2));

        assertEquals(CarType.VAN, result.carType());
        assertEquals(T0, result.start());
        assertEquals(2, result.days());
    }

    @Test
    void acceptsBookingThatSpansTwoBackToBackBookings() {
        confirmed(service.reserve(ALICE, CarType.SEDAN, T0, 1));
        confirmed(service.reserve(ALICE, CarType.SEDAN, T0.plusDays(2), 1));

        // Never more than one of the two sedans is taken, so the second is free throughout.
        assertEquals(1, service.availableCount(CarType.SEDAN, T0, 3));
        confirmed(service.reserve(BOB, CarType.SEDAN, T0, 3));
    }

    // --- Validation ---

    @Test
    void rejectsNonPositiveDays() {
        assertThrows(IllegalArgumentException.class, () -> service.reserve(ALICE, CarType.SEDAN, T0, 0));
        assertThrows(IllegalArgumentException.class, () -> service.reserve(ALICE, CarType.SEDAN, T0, -1));
    }

    @Test
    void rejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> service.reserve(null, CarType.SEDAN, T0, 1));
        assertThrows(NullPointerException.class, () -> service.reserve(ALICE, null, T0, 1));
        assertThrows(NullPointerException.class, () -> service.reserve(ALICE, CarType.SEDAN, null, 1));
    }

    @Test
    void rejectsStartInThePast() {
        LocalDateTime yesterday = LocalDateTime.now(CLOCK).minusDays(1);
        assertThrows(IllegalArgumentException.class, () -> service.reserve(ALICE, CarType.SEDAN, yesterday, 1));
    }

    @Test
    void allowsStartExactlyNow() {
        confirmed(service.reserve(ALICE, CarType.SEDAN, LocalDateTime.now(CLOCK), 1));
    }

    @Test
    void rejectsNegativeFleetSize() {
        assertThrows(IllegalArgumentException.class, () -> new RentalService(
                Map.of(CarType.SEDAN, -1), PRICING, CLOCK));
    }

    // --- Cancel and lookup ---

    @Test
    void cancelFreesCapacity() {
        Reservation r = confirmed(service.reserve(ALICE, CarType.VAN, T0, 2));

        assertTrue(service.cancel(r.id()));
        confirmed(service.reserve(BOB, CarType.VAN, T0, 2));
    }

    @Test
    void cancelUnknownOrAlreadyCancelledReturnsFalse() {
        Reservation r = confirmed(service.reserve(ALICE, CarType.VAN, T0, 2));

        assertFalse(service.cancel(UUID.randomUUID()));
        assertTrue(service.cancel(r.id()));
        assertFalse(service.cancel(r.id()));
    }

    @Test
    void findsReservationById() {
        Reservation r = confirmed(service.reserve(ALICE, CarType.SUV, T0, 2));

        assertEquals(r, service.findReservation(r.id()).orElseThrow());
        assertTrue(service.findReservation(UUID.randomUUID()).isEmpty());
    }

    @Test
    void cancelledReservationCannotBeFound() {
        Reservation r = confirmed(service.reserve(ALICE, CarType.SUV, T0, 2));
        service.cancel(r.id());

        assertTrue(service.findReservation(r.id()).isEmpty());
    }

    @Test
    void findsReservationsByCustomerEarliestFirst() {
        Reservation later = confirmed(service.reserve(ALICE, CarType.SEDAN, T0.plusDays(5), 1));
        Reservation earlier = confirmed(service.reserve(ALICE, CarType.SUV, T0, 1));
        confirmed(service.reserve(BOB, CarType.VAN, T0, 1));

        assertEquals(java.util.List.of(earlier, later), service.findReservationsByCustomer(ALICE));
        assertEquals(1, service.findReservationsByCustomer(BOB).size());
    }

    @Test
    void customerWithNoReservationsGetsEmptyList() {
        assertTrue(service.findReservationsByCustomer(ALICE).isEmpty());
    }

    // --- Availability ---

    @Test
    void availableCountReflectsOverlaps() {
        confirmed(service.reserve(ALICE, CarType.SEDAN, T0, 2));

        assertEquals(1, service.availableCount(CarType.SEDAN, T0.plusDays(1), 1));
        assertEquals(2, service.availableCount(CarType.SEDAN, T0.plusDays(5), 1));
    }

    @Test
    void availableCountRejectsNonPositiveDays() {
        assertThrows(IllegalArgumentException.class, () -> service.availableCount(CarType.SEDAN, T0, 0));
    }
}
