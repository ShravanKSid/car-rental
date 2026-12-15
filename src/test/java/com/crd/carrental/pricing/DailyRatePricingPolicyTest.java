package com.crd.carrental.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.crd.carrental.model.CarType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DailyRatePricingPolicyTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 21, 10, 0);

    private static final Map<CarType, BigDecimal> RATES = Map.of(
            CarType.SEDAN, new BigDecimal("45"),
            CarType.SUV, new BigDecimal("70.50"),
            CarType.VAN, new BigDecimal("95.00"));

    private final DailyRatePricingPolicy policy = new DailyRatePricingPolicy(RATES);

    @Test
    void multipliesDailyRateByDays() {
        assertEquals(new BigDecimal("135.00"), policy.calculate(CarType.SEDAN, START, 3));
        assertEquals(new BigDecimal("211.50"), policy.calculate(CarType.SUV, START, 3));
        assertEquals(new BigDecimal("95.00"), policy.calculate(CarType.VAN, START, 1));
    }

    @Test
    void rejectsNonPositiveDays() {
        assertThrows(IllegalArgumentException.class, () -> policy.calculate(CarType.SEDAN, START, 0));
        assertThrows(IllegalArgumentException.class, () -> policy.calculate(CarType.SEDAN, START, -2));
    }

    @Test
    void rejectsMissingRate() {
        Map<CarType, BigDecimal> incomplete = Map.of(CarType.SEDAN, BigDecimal.TEN);
        assertThrows(IllegalArgumentException.class, () -> new DailyRatePricingPolicy(incomplete));
    }

    @Test
    void rejectsNegativeRate() {
        Map<CarType, BigDecimal> negative = Map.of(
                CarType.SEDAN, new BigDecimal("-1"),
                CarType.SUV, BigDecimal.TEN,
                CarType.VAN, BigDecimal.TEN);
        assertThrows(IllegalArgumentException.class, () -> new DailyRatePricingPolicy(negative));
    }
}
