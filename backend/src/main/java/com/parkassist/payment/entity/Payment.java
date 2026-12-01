package com.parkassist.payment.entity;

import com.parkassist.auth.entity.User;
import com.parkassist.parking.entity.ParkingSession;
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
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments", indexes = {
        @jakarta.persistence.Index(name = "idx_payment_session", columnList = "session_id"),
        @jakarta.persistence.Index(name = "idx_payment_time", columnList = "payment_time")
})
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private ParkingSession session;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 16)
    private PaymentStatus paymentStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 16)
    private PaymentMethod paymentMethod;

    @CreationTimestamp
    @Column(name = "payment_time", nullable = false, updatable = false)
    private Instant paymentTime;

    /** Customer-supplied transaction reference (UTR / bank reference) for bank transfers. */
    @Column(name = "transaction_reference", length = 64)
    private String transactionReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recorded_by_user_id", updatable = false)
    private User recordedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by_user_id")
    private User verifiedBy;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "verification_note", length = 255)
    private String verificationNote;

    protected Payment() {
    }

    public Payment(ParkingSession session, BigDecimal amount, PaymentStatus paymentStatus, PaymentMethod paymentMethod) {
        this.session = session;
        this.amount = amount;
        this.paymentStatus = paymentStatus;
        this.paymentMethod = paymentMethod;
    }

    public Payment(ParkingSession session, BigDecimal amount, PaymentStatus paymentStatus, PaymentMethod paymentMethod,
                   User recordedBy, String transactionReference) {
        this(session, amount, paymentStatus, paymentMethod);
        this.recordedBy = recordedBy;
        this.transactionReference = transactionReference;
    }

    public UUID getId() { return id; }
    public ParkingSession getSession() { return session; }
    public BigDecimal getAmount() { return amount; }
    public PaymentStatus getPaymentStatus() { return paymentStatus; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public Instant getPaymentTime() { return paymentTime; }
    public String getTransactionReference() { return transactionReference; }
    public User getRecordedBy() { return recordedBy; }
    public User getVerifiedBy() { return verifiedBy; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public String getVerificationNote() { return verificationNote; }

    /** Settles a pending payment once receipt has been confirmed. */
    public void verify(User verifier, Instant when, String note) {
        if (paymentStatus != PaymentStatus.PENDING) {
            throw new IllegalStateException("Only pending payments can be verified");
        }
        this.paymentStatus = PaymentStatus.COMPLETED;
        this.verifiedBy = verifier;
        this.verifiedAt = when;
        this.verificationNote = note;
    }

    /** Marks a pending payment as failed (funds not received / reference invalid). */
    public void reject(User verifier, Instant when, String note) {
        if (paymentStatus != PaymentStatus.PENDING) {
            throw new IllegalStateException("Only pending payments can be rejected");
        }
        this.paymentStatus = PaymentStatus.FAILED;
        this.verifiedBy = verifier;
        this.verifiedAt = when;
        this.verificationNote = note;
    }
}
