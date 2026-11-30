package com.parkassist.pricing.entity;

import com.parkassist.facility.entity.Facility;
import com.parkassist.parking.entity.ParkingArea;
import com.parkassist.parking.entity.VehicleCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "pricing_rules", uniqueConstraints = @UniqueConstraint(name = "uk_pricing_scope_vehicle_model", columnNames = {"facility_id", "parking_area_id", "vehicle_category", "pricing_model"}))
public class PricingRule {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false, updatable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parking_area_id")
    private ParkingArea area;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_category", nullable = false, length = 24)
    private VehicleCategory vehicleCategory;

    @Column(name = "supports_ev", nullable = false)
    private boolean electricVehicle;

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_model", nullable = false, length = 16)
    private PricingModel pricingModel;

    @Column(name = "base_rate", nullable = false, precision = 12, scale = 2)
    private BigDecimal baseRate;

    @Column(name = "hourly_rate", precision = 12, scale = 2)
    private BigDecimal hourlyRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_timing", nullable = false, length = 20)
    private PaymentTiming paymentTiming;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected PricingRule() {
    }

    public PricingRule(Facility facility, ParkingArea area, VehicleCategory vehicleCategory, boolean electricVehicle, PricingModel pricingModel, BigDecimal baseRate, BigDecimal hourlyRate, PaymentTiming paymentTiming) {
        this.facility = facility;
        this.area = area;
        this.vehicleCategory = vehicleCategory;
        this.electricVehicle = electricVehicle;
        this.pricingModel = pricingModel;
        this.baseRate = baseRate;
        this.hourlyRate = hourlyRate;
        this.paymentTiming = paymentTiming;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public ParkingArea getArea() { return area; }
    public VehicleCategory getVehicleCategory() { return vehicleCategory; }
    public boolean isElectricVehicle() { return electricVehicle; }
    public PricingModel getPricingModel() { return pricingModel; }
    public BigDecimal getBaseRate() { return baseRate; }
    public BigDecimal getHourlyRate() { return hourlyRate; }
    public PaymentTiming getPaymentTiming() { return paymentTiming; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public void configure(PricingModel pricingModel, BigDecimal baseRate, BigDecimal hourlyRate, PaymentTiming paymentTiming) {
        this.pricingModel = pricingModel;
        this.baseRate = baseRate;
        this.hourlyRate = hourlyRate;
        this.paymentTiming = paymentTiming;
    }
}
