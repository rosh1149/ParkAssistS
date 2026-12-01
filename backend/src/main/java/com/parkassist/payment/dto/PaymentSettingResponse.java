package com.parkassist.payment.dto;

import com.parkassist.payment.entity.PaymentMethod;

import java.time.Instant;

/** Full configuration for administrators. */
public record PaymentSettingResponse(
        PaymentMethod method,
        boolean enabled,
        boolean configured,
        String displayLabel,
        String instructions,
        String accountHolderName,
        String accountNumber,
        String accountNumberMasked,
        boolean accountNumberUnreadable,
        String bankName,
        String ifscCode,
        String branchName,
        String upiId,
        Instant updatedAt,
        String updatedBy
) {
}
