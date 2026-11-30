package com.parkassist.payment.dto;

import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(UUID id, UUID sessionId, BigDecimal amount, PaymentStatus paymentStatus, PaymentMethod paymentMethod, Instant paymentTime) {
}
