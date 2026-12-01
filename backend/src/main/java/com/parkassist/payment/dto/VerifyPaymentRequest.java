package com.parkassist.payment.dto;

import jakarta.validation.constraints.Size;

/** Decision on a pending (unverified) payment such as a bank transfer. */
public record VerifyPaymentRequest(boolean approved, @Size(max = 255) String note) {
}
