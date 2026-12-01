package com.parkassist.payment.entity;

import com.parkassist.auth.entity.User;
import com.parkassist.facility.entity.Facility;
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
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Facility-level configuration of one payment method. The bank account number is stored encrypted
 * (AES-GCM) together with its last four digits for masked display.
 */
@Entity
@Table(name = "facility_payment_methods",
        uniqueConstraints = @UniqueConstraint(name = "uk_facility_payment_method", columnNames = {"facility_id", "payment_method"}))
public class PaymentMethodSetting {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false, updatable = false)
    private Facility facility;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 16, updatable = false)
    private PaymentMethod method;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "display_label", length = 60)
    private String displayLabel;

    @Column(length = 500)
    private String instructions;

    @Column(name = "account_holder_name", length = 120)
    private String accountHolderName;

    @Column(name = "account_number_encrypted", length = 512)
    private String accountNumberEncrypted;

    @Column(name = "account_number_last4", length = 4)
    private String accountNumberLast4;

    @Column(name = "bank_name", length = 120)
    private String bankName;

    @Column(name = "ifsc_code", length = 11)
    private String ifscCode;

    @Column(name = "branch_name", length = 120)
    private String branchName;

    @Column(name = "upi_id", length = 100)
    private String upiId;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_user_id")
    private User updatedBy;

    protected PaymentMethodSetting() {
    }

    public PaymentMethodSetting(Facility facility, PaymentMethod method) {
        this.facility = facility;
        this.method = method;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public PaymentMethod getMethod() { return method; }
    public boolean isEnabled() { return enabled; }
    public String getDisplayLabel() { return displayLabel; }
    public String getInstructions() { return instructions; }
    public String getAccountHolderName() { return accountHolderName; }
    public String getAccountNumberEncrypted() { return accountNumberEncrypted; }
    public String getAccountNumberLast4() { return accountNumberLast4; }
    public String getBankName() { return bankName; }
    public String getIfscCode() { return ifscCode; }
    public String getBranchName() { return branchName; }
    public String getUpiId() { return upiId; }
    public Instant getUpdatedAt() { return updatedAt; }
    public User getUpdatedBy() { return updatedBy; }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void setDisplayLabel(String displayLabel) { this.displayLabel = displayLabel; }
    public void setInstructions(String instructions) { this.instructions = instructions; }
    public void setAccountHolderName(String accountHolderName) { this.accountHolderName = accountHolderName; }
    public void setBankName(String bankName) { this.bankName = bankName; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }
    public void setBranchName(String branchName) { this.branchName = branchName; }
    public void setUpiId(String upiId) { this.upiId = upiId; }
    public void setUpdatedBy(User updatedBy) { this.updatedBy = updatedBy; }

    public void setAccountNumber(String encrypted, String last4) {
        this.accountNumberEncrypted = encrypted;
        this.accountNumberLast4 = last4;
    }
}
