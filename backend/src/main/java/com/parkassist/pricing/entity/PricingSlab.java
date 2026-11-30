package com.parkassist.pricing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.CheckConstraint;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "pricing_slabs", check = @CheckConstraint(name = "ck_pricing_slab_duration_range", constraint = "max_duration_minutes IS NULL OR min_duration_minutes < max_duration_minutes"))
public class PricingSlab {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pricing_rule_id", nullable = false, updatable = false)
    private PricingRule pricingRule;

    @Column(name = "min_duration_minutes", nullable = false)
    private int minDurationMinutes;

    @Column(name = "max_duration_minutes")
    private Integer maxDurationMinutes;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    protected PricingSlab() {
    }

    public PricingSlab(PricingRule pricingRule, int minDurationMinutes, Integer maxDurationMinutes, BigDecimal amount) {
        if (minDurationMinutes < 0 || (maxDurationMinutes != null && minDurationMinutes >= maxDurationMinutes)) {
            throw new IllegalArgumentException("Slab duration range is invalid");
        }
        this.pricingRule = pricingRule;
        this.minDurationMinutes = minDurationMinutes;
        this.maxDurationMinutes = maxDurationMinutes;
        this.amount = amount;
    }

    public UUID getId() { return id; }
    public PricingRule getPricingRule() { return pricingRule; }
    public int getMinDurationMinutes() { return minDurationMinutes; }
    public Integer getMaxDurationMinutes() { return maxDurationMinutes; }
    public BigDecimal getAmount() { return amount; }
}
