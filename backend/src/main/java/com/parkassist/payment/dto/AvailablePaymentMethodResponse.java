package com.parkassist.payment.dto;

import com.parkassist.payment.entity.PaymentMethod;

/**
 * Enabled payment method as shown to operators and, through them, to customers.
 * Payee details are included only where the customer needs them to pay (bank transfer, UPI).
 */
public record AvailablePaymentMethodResponse(
        PaymentMethod method,
        String label,
        String instructions,
        boolean requiresVerification,
        PayeeDetails payee
) {
    public record PayeeDetails(String accountHolderName, String bankName, String accountNumber, String ifscCode,
                               String branchName, String upiId) {
    }
}
