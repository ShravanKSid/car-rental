package com.crd.carrental.service;

import com.crd.carrental.model.CarType;
import com.crd.carrental.model.Customer;
import com.crd.carrental.model.Reservation;
import com.crd.carrental.pricing.PricingPolicy;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * In-memory car rental service. The fleet size per car type is fixed at construction.
 *
 * <p>Concurrency: each car type has its own lock, so "check availability, then book" is atomic
 * per type while different types can be booked in parallel.
 * This protects a single JVM only; see the README for scaling beyond one instance.
 */
public class RentalService {

    private static final Logger log = LoggerFactory.getLogger(RentalService.class);

    /** Capacity, lock and bookings for one car type. All access to reservations is under lock. */
    private static final class TypeInventory {
        final int capacity;
        final ReentrantLock lock = new ReentrantLock();
        final List<Reservation> reservations = new ArrayList<>();

        TypeInventory(int capacity) {
            this.capacity = capacity;
        }

        /** Most cars booked at any single instant within [from, to). */
        int peakBooked(LocalDateTime from, LocalDateTime to) {
            List<Reservation> clashing = reservations.stream().filter(r -> r.overlaps(from, to)).toList();

            // The count only goes up when a booking starts, 
            // so check "from" and each later start.
            int peak = countActiveAt(from, clashing);
            for (Reservation r : clashing) {
                if (r.start().isAfter(from)) {
                    peak = Math.max(peak, countActiveAt(r.start(), clashing));
                }
            }
            return peak;
        }

        private static int countActiveAt(LocalDateTime time, List<Reservation> bookings) {
            return (int) bookings.stream()
                    .filter(r -> !r.start().isAfter(time) && r.end().isAfter(time))
                    .count();
        }
    }

    private final Map<CarType, TypeInventory> inventories = new EnumMap<>(CarType.class);
    private final Map<UUID, Reservation> reservationsById = new ConcurrentHashMap<>();
    private final PricingPolicy pricingPolicy;
    private final Clock clock;

    public RentalService(Map<CarType, Integer> fleet, PricingPolicy pricingPolicy) {
        this(fleet, pricingPolicy, Clock.systemDefaultZone());
    }

    public RentalService(Map<CarType, Integer> fleet, PricingPolicy pricingPolicy, Clock clock) {
        this.pricingPolicy = Objects.requireNonNull(pricingPolicy, "pricingPolicy");
        this.clock = Objects.requireNonNull(clock, "clock");
        for (CarType type : CarType.values()) {
            int count = fleet.getOrDefault(type, 0);
            if (count < 0) {
                throw new IllegalArgumentException("Negative fleet size for " + type);
            }
            inventories.put(type, new TypeInventory(count));
        }
    }

    /**
     * Reserves one car of the given type from {@code start} for {@code days} days.
     *
     * @return {@link BookingResult.Confirmed} or {@link BookingResult.SoldOut}
     * @throws IllegalArgumentException for non-positive days or a start time in the past
     * @throws NullPointerException     for null arguments
     */
    public BookingResult reserve(Customer customer, CarType type, LocalDateTime start, int days) {
        Objects.requireNonNull(customer, "customer");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(start, "start");
        requirePositiveDays(days);
        if (start.isBefore(LocalDateTime.now(clock))) {
            throw new IllegalArgumentException("start must not be in the past");
        }

        // Built outside the critical section: pricing needs no shared state.
        Reservation candidate = new Reservation(
                UUID.randomUUID(), customer, type, start, start.plusDays(days),
                pricingPolicy.calculate(type, start, days));

        TypeInventory inventory = inventories.get(type);
        boolean booked;
        inventory.lock.lock();
        try {
            booked = inventory.peakBooked(candidate.start(), candidate.end()) < inventory.capacity;
            if (booked) {
                inventory.reservations.add(candidate);
                reservationsById.put(candidate.id(), candidate);
            }
        } finally {
            inventory.lock.unlock();
        }

        // Logged after the lock is released, so slow log output cannot hold up other bookings.
        if (!booked) {
            log.info("Sold out: type={}, start={}, days={}", type, start, days);
            return new BookingResult.SoldOut(type, start, days);
        }
        log.info("Reservation confirmed: id={}, type={}, start={}, days={}", candidate.id(), type, start, days);
        return new BookingResult.Confirmed(candidate);
    }

    /** Cancels a reservation, freeing its car. Returns false if the id is unknown or already cancelled. */
    public boolean cancel(UUID reservationId) {
        Reservation reservation = reservationsById.get(reservationId);
        if (reservation == null) {
            return false;
        }
        TypeInventory inventory = inventories.get(reservation.carType());
        boolean removed;
        inventory.lock.lock();
        try {
            removed = inventory.reservations.remove(reservation);
            if (removed) {
                reservationsById.remove(reservationId);
            }
        } finally {
            inventory.lock.unlock();
        }
        if (removed) {
            log.info("Reservation cancelled: id={}, type={}", reservationId, reservation.carType());
        }
        return removed;
    }

    public Optional<Reservation> findReservation(UUID reservationId) {
        return Optional.ofNullable(reservationsById.get(reservationId));
    }

    /** All active reservations for a customer, earliest first. */
    public List<Reservation> findReservationsByCustomer(Customer customer) {
        Objects.requireNonNull(customer, "customer");
        return reservationsById.values().stream()
                .filter(r -> r.customer().id().equals(customer.id()))
                .sorted(Comparator.comparing(Reservation::start))
                .toList();
    }

    /** Cars of this type free for the whole of [start, start + days). */
    public int availableCount(CarType type, LocalDateTime start, int days) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(start, "start");
        requirePositiveDays(days);
        TypeInventory inventory = inventories.get(type);
        inventory.lock.lock();
        try {
            return inventory.capacity - inventory.peakBooked(start, start.plusDays(days));
        } finally {
            inventory.lock.unlock();
        }
    }

    private static void requirePositiveDays(int days) {
        if (days <= 0) {
            throw new IllegalArgumentException("days must be positive");
        }
    }
}
