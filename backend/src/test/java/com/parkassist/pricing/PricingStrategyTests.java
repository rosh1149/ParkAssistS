package com.parkassist.pricing;

import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.entity.PricingModel;
import com.parkassist.pricing.entity.PricingRule;
import com.parkassist.pricing.entity.PricingSlab;
import com.parkassist.pricing.service.DailyPricingStrategy;
import com.parkassist.pricing.service.FlatPricingStrategy;
import com.parkassist.pricing.service.HourlyPricingStrategy;
import com.parkassist.pricing.service.SlabPricingStrategy;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PricingStrategyTests {

    @Test
    void flatPricingUsesConfiguredAmount() {
        PricingRule rule = rule(PricingModel.FLAT, "25.00", null);
        assertEquals(new BigDecimal("25.00"), new FlatPricingStrategy().calculate(rule, List.of(), Duration.ofMinutes(1)));
    }

    @Test
    void hourlyPricingRoundsUpToNextHour() {
        PricingRule rule = rule(PricingModel.HOURLY, "1.00", "10.00");
        // Base rate (1.00) + Hourly rate (10.00) * BilledHours
        assertEquals(new BigDecimal("11.00"), new HourlyPricingStrategy().calculate(rule, List.of(), Duration.ofHours(1)));
        assertEquals(new BigDecimal("21.00"), new HourlyPricingStrategy().calculate(rule, List.of(), Duration.ofMinutes(61)));
        assertEquals(new BigDecimal("21.00"), new HourlyPricingStrategy().calculate(rule, List.of(), Duration.ofHours(1).plusSeconds(1)));

        // User requirement test: Base rate = ₹30, Hourly rate = ₹20, Duration = 2 hours 10 minutes -> ₹30 + (₹20 * 3) = ₹90
        PricingRule exampleRule = rule(PricingModel.HOURLY, "30.00", "20.00");
        Duration duration = Duration.ofHours(2).plusMinutes(10);
        assertEquals(new BigDecimal("90.00"), new HourlyPricingStrategy().calculate(exampleRule, List.of(), duration));
    }

    @Test
    void dailyPricingRoundsUpToNextDay() {
        PricingRule rule = rule(PricingModel.DAILY, "100.00", null);
        assertEquals(new BigDecimal("100.00"), new DailyPricingStrategy().calculate(rule, List.of(), Duration.ofHours(24)));
        assertEquals(new BigDecimal("200.00"), new DailyPricingStrategy().calculate(rule, List.of(), Duration.ofHours(24).plusMinutes(1)));
    }

    @Test
    void slabBoundariesUseUpperBoundInclusiveRanges() {
        PricingRule rule = rule(PricingModel.SLAB, "1.00", null);
        List<PricingSlab> slabs = List.of(
                new PricingSlab(rule, 0, 120, new BigDecimal("50.00")),
                new PricingSlab(rule, 120, null, new BigDecimal("100.00")));
        SlabPricingStrategy strategy = new SlabPricingStrategy();
        assertEquals(new BigDecimal("50.00"), strategy.calculate(rule, slabs, Duration.ofMinutes(119)));
        assertEquals(new BigDecimal("50.00"), strategy.calculate(rule, slabs, Duration.ofMinutes(120)));
        assertEquals(new BigDecimal("100.00"), strategy.calculate(rule, slabs, Duration.ofMinutes(120).plusSeconds(1)));
        assertEquals(new BigDecimal("100.00"), strategy.calculate(rule, slabs, Duration.ofMinutes(121)));
    }

    private PricingRule rule(PricingModel model, String baseRate, String hourlyRate) {
        return new PricingRule(null, null, VehicleCategory.FOUR_WHEELER, false, model,
                new BigDecimal(baseRate), hourlyRate == null ? null : new BigDecimal(hourlyRate), PaymentTiming.PAY_AT_EXIT);
    }
}
