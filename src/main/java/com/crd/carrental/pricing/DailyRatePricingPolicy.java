package com.crd.carrental.pricing;

import com.crd.carrental.model.CarType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;

/** Flat per-day rate for each car type. */
public final class DailyRatePricingPolicy implements PricingPolicy {

    private final Map<CarType, BigDecimal> dailyRates = new EnumMap<>(CarType.class);

    public DailyRatePricingPolicy(Map<CarType, BigDecimal> rates) {
        for (CarType type : CarType.values()) {
            BigDecimal rate = rates.get(type);
            if (rate == null) {
                throw new IllegalArgumentException("Missing daily rate for " + type);
            }
            if (rate.signum() < 0) {
                throw new IllegalArgumentException("Daily rate must not be negative for " + type);
            }
            dailyRates.put(type, rate.setScale(2, RoundingMode.HALF_UP));
        }
    }

    @Override
    public BigDecimal calculate(CarType carType, LocalDateTime start, int days) {
        if (days <= 0) {
            throw new IllegalArgumentException("days must be positive");
        }
        return dailyRates.get(carType).multiply(BigDecimal.valueOf(days));
    }
}
