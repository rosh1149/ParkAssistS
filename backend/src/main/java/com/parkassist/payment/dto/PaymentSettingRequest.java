package com.parkassist.payment.dto;

import jakarta.validation.constraints.Size;

/**
 * Admin update of one payment method. A blank {@code accountNumber} on update keeps the stored number,
 * so administrators do not have to re-enter it to change other fields.
 */
public record PaymentSettingRequest(
        boolean enabled,
        @Size(max = 60) String displayLabel,
        @Size(max = 500) String instructions,
        @Size(max = 120) String accountHolderName,
        @Size(max = 30) String accountNumber,
        @Size(max = 120) String bankName,
        @Size(max = 11) String ifscCode,
        @Size(max = 120) String branchName,
        @Size(max = 100) String upiId
) {
}
