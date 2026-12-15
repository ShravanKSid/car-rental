package com.crd.carrental.pricing;

import com.crd.carrental.model.CarType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Strategy for pricing a rental. The start time is passed in so that implementations can price by date
 * (weekend or seasonal rates, for example).
 */
@FunctionalInterface
public interface PricingPolicy {

    /** Total price for renting a car of the given type for the given number of days. */
    BigDecimal calculate(CarType carType, LocalDateTime start, int days);
}
