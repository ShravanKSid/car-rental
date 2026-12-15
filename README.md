# Car Rental System

A simulated car rental system built with object-oriented principles in **Java 21**, with unit tests.

Customers reserve a car of a given type (sedan, SUV or van) from a start date and time for a number of days.
Each type has a limited fleet, and the system never books more cars of a type than exist.

## Build, test and run

Requires **JDK 21** and **Maven 3.6.3+**.

```bash
mvn test                 # compile and run all tests
mvn -q compile           # compile only

# Run the console demo
mvn -q compile exec:java
```

## Project structure

```
src/main/java/com/crd/carrental
├── CarRentalDemo.java            Console demo
├── model
│   ├── CarType.java              SEDAN, SUV, VAN
│   ├── Customer.java             Validated customer details (record)
│   └── Reservation.java          Immutable booking incl. price (record)
├── pricing
│   ├── PricingPolicy.java        Strategy interface
│   └── DailyRatePricingPolicy.java   Flat per-day rate by car type
└── service
    ├── BookingResult.java        Sealed result: Confirmed | SoldOut
    └── RentalService.java        Reservation logic, concurrency control
src/test/java/com/crd/carrental       Mirrors the main packages
```

## Design

**Model.** `Customer` and `Reservation` are immutable records that validate themselves on construction, so an invalid object cannot exist.

A reservation covers the half-open interval `[start, end)`, which means a booking that ends at 10:00 does not clash with one that starts at 10:00.

**Availability by car type** 

The service tracks, per type, a capacity and the list of active reservations.

A request is accepted when the peak number of cars in use at any instant of the requested period is below the capacity. So a car type is never booked beyond its fleet size.

Counting every reservation that touches the period would be wrong: two bookings that do not overlap each other can share one car.

**Result type instead of exceptions for "sold out".** Running out of cars is an expected business outcome, not a programming error, so `reserve` returns a sealed `BookingResult` (`Confirmed` or `SoldOut`). Callers use an exhaustive `switch`, and the compiler flags any unhandled case.

Invalid input (null arguments, non-positive days, a start time in the past) is a caller bug and throws `IllegalArgumentException` or `NullPointerException`.

**Pricing as a strategy.** `PricingPolicy` is a small interface; `DailyRatePricingPolicy` charges a flat rate per day per type.

The price is calculated at booking time and stored on the reservation, so later rate changes do not
alter existing bookings. Money uses `BigDecimal` (scale 2).

The policy receives the start time, so weekend rates, discounts or taxes would be new `PricingPolicy` implementations, with no change to `RentalService`.

**Logging.** `RentalService` logs confirmed, sold-out and cancelled bookings through SLF4J, with Log4j2 underneath (`src/main/resources/log4j2.xml`). Customer names and emails are never logged. Tests run at `warn` level to keep the output readable.

**Testable time.** `RentalService` takes a `java.time.Clock`, so the "start must not be in the past" rule is tested deterministically with a fixed clock.

## Concurrency

Reservation is a check-then-act sequence ("is a car free? then book it"). Without protection, two simultaneous requests could both see the last car free and both book it.

Each car type has its own `ReentrantLock`, held while counting overlaps and adding the booking, so that step is atomic per type. Different car types do not block each other. Pricing is computed before taking the lock to keep the critical section short.

A `ConcurrentHashMap` is used to find reservations by id. It is only updated while holding that car type's lock.

`RentalServiceConcurrencyTest` releases 200 virtual threads at once to book 5 sedans and asserts exactly 5 succeed.

A second test lines two threads up just before the lock and repeats the race for the last car
5,000 times, which makes an unprotected check-then-act very likely (though not certain) to fail. 

Other tests check that car types do not interfere and that concurrent cancels of one reservation succeed exactly once.

**Limit:** this protects a single JVM only. See [Scaling beyond one instance](#scaling-beyond-one-instance).

## Testing

JUnit 5. Tests mirror the main packages:

- `model`: validation, overlap rules (including back-to-back), date arithmetic.
- `pricing`: rate calculation, invalid rates and days.
- `service`: booking rules (availability, sold out, per-type independence, back-to-back, fleet limits), input validation, pricing on reservations, cancel and lookup, customer lookup, availability counts.
- `service` (concurrency): no overbooking under load, independence between types, single successful cancel.

## Trade-offs and assumptions

- **In-memory storage.** Data is lost on restart. This is a simulation, so persistence is deliberately out of scope.
- **Fixed fleet.** Fleet sizes are set at construction and do not change.
- **Whole-day rentals.** End time is start plus N x 24 hours (using `LocalDateTime`, so no time zone or DST handling).
- **Customer data is minimal** (id, name, email). Customers are identified by `id`; there is no registration or authentication.
- **Cancelled reservations are removed**, not kept with a "cancelled" status, so there is no history or audit trail.

## Scaling beyond one instance

The per-type lock only coordinates threads in one process. With several service instances, the invariant has to be enforced somewhere all instances share. Not implemented; this is how I would do it, with the database as the arbiter. Each booking would run in one transaction:

1. Lock the inventory row for the requested car type (in SQL Server, `WITH (UPDLOCK, HOLDLOCK)`). Other bookings for that type wait until the transaction ends.
2. Work out the peak number of cars already booked for the requested period.
3. If it is below the fleet size, insert the reservation. Then commit, which releases the lock.

This is the database version of the per-type lock: different car types still do not block each other.

If conflicts were rare, optimistic locking would be an alternative: keep a version column on the inventory row (`rowversion` in SQL Server), update that row with every booking, and retry if another transaction changed it first.