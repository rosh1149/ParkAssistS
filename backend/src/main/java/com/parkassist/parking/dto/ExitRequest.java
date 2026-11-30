package com.parkassist.parking.dto;

import com.parkassist.payment.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ExitRequest(UUID paymentId, PaymentMethod paymentMethod) {
}
