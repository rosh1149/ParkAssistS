package com.parkassist.parking.dto;

import com.parkassist.payment.entity.PaymentMethod;

import java.util.UUID;

/**
 * Completes an exit. {@code paymentMethod} optionally collects the outstanding balance in the same step
 * (counter methods only). {@code paymentId} is accepted for backwards compatibility and is not required.
 */
public record ExitRequest(UUID paymentId, PaymentMethod paymentMethod) {
}
