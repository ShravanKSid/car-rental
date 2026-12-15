package com.crd.carrental.service;

import static com.crd.carrental.service.TestFixtures.ALICE;
import static com.crd.carrental.service.TestFixtures.T0;
import static com.crd.carrental.service.TestFixtures.confirmed;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.crd.carrental.model.CarType;
import com.crd.carrental.model.Reservation;
import com.crd.carrental.pricing.PricingPolicy;
import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Tests booking from many threads at once. */
class RentalServiceConcurrencyTest {

    private static final int REQUESTS = 200;

    @Test
    void neverOverbooksUnderConcurrentRequests() throws Exception {
        int fleet = 5;
        var service = TestFixtures.serviceWithFleet(fleet, 0, 0);
        var startSignal = new CountDownLatch(1);
        List<Future<BookingResult>> futures = new ArrayList<>();

        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < REQUESTS; i++) {
                futures.add(pool.submit(() -> {
                    startSignal.await();
                    return service.reserve(ALICE, CarType.SEDAN, T0, 3);
                }));
            }
            startSignal.countDown();
        }
        // Closing the pool waits for all tasks.
        int confirmed = 0;
        int soldOut = 0;
        for (Future<BookingResult> future : futures) {
            switch (future.get()) {
                case BookingResult.Confirmed c -> confirmed++;
                case BookingResult.SoldOut s -> soldOut++;
            }
        }

        assertEquals(fleet, confirmed);
        assertEquals(REQUESTS - fleet, soldOut);
        assertEquals(0, service.availableCount(CarType.SEDAN, T0, 3));
        assertEquals(fleet, service.findReservationsByCustomer(ALICE).size());
    }

    @Test
    void lastCarGoesToExactlyOneOfTwoRacingRequests() throws Exception {
        // Pricing runs just before the lock, so a barrier there lines both threads up at the race.
        var barrier = new CyclicBarrier(2);
        PricingPolicy lineUp = (type, start, days) -> {
            try {
                barrier.await();
            } catch (InterruptedException | BrokenBarrierException e) {
                throw new IllegalStateException(e);
            }
            return BigDecimal.ONE;
        };

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 5_000; round++) {
                var service = new RentalService(Map.of(CarType.SEDAN, 1), lineUp, TestFixtures.CLOCK);
                Callable<BookingResult> book = () -> service.reserve(ALICE, CarType.SEDAN, T0, 1);

                Future<BookingResult> first = pool.submit(book);
                Future<BookingResult> second = pool.submit(book);
                first.get();
                second.get();

                assertEquals(1, service.findReservationsByCustomer(ALICE).size(), "round " + round);
            }
        }
    }

    @Test
    void carTypesDoNotInterfereUnderConcurrentRequests() throws Exception {
        var service = TestFixtures.serviceWithFleet(3, 3, 3);
        var startSignal = new CountDownLatch(1);
        var confirmed = new AtomicInteger();

        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < REQUESTS; i++) {
                CarType type = CarType.values()[i % CarType.values().length];
                pool.submit(() -> {
                    startSignal.await();
                    if (service.reserve(ALICE, type, T0, 2) instanceof BookingResult.Confirmed) {
                        confirmed.incrementAndGet();
                    }
                    return null;
                });
            }
            startSignal.countDown();
        }

        assertEquals(9, confirmed.get());
    }

    @Test
    void concurrentCancelsOfSameReservationSucceedExactlyOnce() throws Exception {
        var service = TestFixtures.serviceWithFleet(1, 0, 0);
        Reservation reservation = confirmed(service.reserve(ALICE, CarType.SEDAN, T0, 2));
        var startSignal = new CountDownLatch(1);
        var successes = new AtomicInteger();

        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 50; i++) {
                pool.submit(() -> {
                    startSignal.await();
                    if (service.cancel(reservation.id())) {
                        successes.incrementAndGet();
                    }
                    return null;
                });
            }
            startSignal.countDown();
        }

        assertEquals(1, successes.get());
        assertEquals(1, service.availableCount(CarType.SEDAN, T0, 2));
    }
}
