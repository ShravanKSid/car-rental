package com.crd.carrental;

import com.crd.carrental.model.CarType;
import com.crd.carrental.model.Customer;
import com.crd.carrental.pricing.DailyRatePricingPolicy;
import com.crd.carrental.service.BookingResult;
import com.crd.carrental.service.RentalService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/** Small console demo of the rental service. Run its main method from your IDE, or use {@code mvn -q compile exec:java}. */
public class CarRentalDemo {

    public static void main(String[] args) {
        var pricing = new DailyRatePricingPolicy(Map.of(
                CarType.SEDAN, new BigDecimal("45.00"),
                CarType.SUV, new BigDecimal("70.00"),
                CarType.VAN, new BigDecimal("95.00")));
        var service = new RentalService(Map.of(CarType.SEDAN, 2, CarType.SUV, 1, CarType.VAN, 1), pricing);

        var alice = new Customer("C-1", "Alice Smith", "alice@example.com");
        var bob = new Customer("C-2", "Bob Jones", "bob@example.com");
        var start = LocalDateTime.now().plusDays(7).withMinute(0).withSecond(0).withNano(0);

        attempt(service, alice, CarType.SUV, start, 3);
        attempt(service, bob, CarType.SUV, start.plusDays(1), 2); // overlaps Alice, only 1 SUV
        attempt(service, bob, CarType.SEDAN, start, 3);

        System.out.println("Alice's reservations: " + service.findReservationsByCustomer(alice).size());

        // Cancel a reservation and check that the car is available again
        var booking = service.reserve(alice, CarType.VAN, start, 2);
        if (booking instanceof BookingResult.Confirmed(var r)) {
            System.out.println("Found by id: " + service.findReservation(r.id()).isPresent());
            System.out.println("Vans free: " + service.availableCount(CarType.VAN, start, 2)); // 0
            service.cancel(r.id());
            System.out.println("Vans free after cancel: " + service.availableCount(CarType.VAN, start, 2)); // 1
        }
    }

    private static void attempt(RentalService service, Customer customer, CarType type,
                                LocalDateTime start, int days) {
        String line = switch (service.reserve(customer, type, start, days)) {
            case BookingResult.Confirmed(var r) -> "CONFIRMED %s: %s, %s to %s, total $%s"
                    .formatted(r.id(), r.carType(), r.start(), r.end(), r.totalPrice());
            case BookingResult.SoldOut(var t, var s, var d) -> "SOLD OUT: %s from %s for %d day(s)"
                    .formatted(t, s, d);
        };
        System.out.println(customer.name() + " -> " + line);
    }
}
