package com.parkassist.payment.dto;

import com.parkassist.payment.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record RecordPaymentRequest(@NotNull UUID sessionId, @NotNull PaymentMethod paymentMethod) {
}
