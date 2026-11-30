package com.parkassist.payment.dto;

import com.parkassist.payment.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record RecordPaymentRequest(@NotNull UUID sessionId, @NotNull PaymentMethod paymentMethod,
                                   @Size(max = 30) String transactionReference) {
    public RecordPaymentRequest(UUID sessionId, PaymentMethod paymentMethod) {
        this(sessionId, paymentMethod, null);
    }
}
