package com.crd.carrental.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReservationTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 20, 10, 0);
    private static final Customer CUSTOMER = new Customer("C-1", "Alice", "alice@example.com");

    private static Reservation reservation(LocalDateTime start, LocalDateTime end) {
        return new Reservation(UUID.randomUUID(), CUSTOMER, CarType.SEDAN, start, end, BigDecimal.TEN);
    }

    @Test
    void computesNumberOfDays() {
        assertEquals(3, reservation(START, START.plusDays(3)).days());
    }

    @Test
    void overlapsWhenPeriodsIntersect() {
        var r = reservation(START, START.plusDays(3));
        assertTrue(r.overlaps(START.plusDays(1), START.plusDays(2)));
        assertTrue(r.overlaps(START.minusDays(1), START.plusDays(1)));
        assertTrue(r.overlaps(START.plusDays(2), START.plusDays(5)));
    }

    @Test
    void doesNotOverlapWhenPeriodsAreAdjacent() {
        var r = reservation(START, START.plusDays(3));
        assertFalse(r.overlaps(START.plusDays(3), START.plusDays(5)));
        assertFalse(r.overlaps(START.minusDays(2), START));
    }

    @Test
    void rejectsEndNotAfterStart() {
        assertThrows(IllegalArgumentException.class, () -> reservation(START, START));
        assertThrows(IllegalArgumentException.class, () -> reservation(START, START.minusDays(1)));
    }

    @Test
    void rejectsNegativePrice() {
        assertThrows(IllegalArgumentException.class, () -> new Reservation(
                UUID.randomUUID(), CUSTOMER, CarType.SUV, START, START.plusDays(1), new BigDecimal("-1")));
    }
}
