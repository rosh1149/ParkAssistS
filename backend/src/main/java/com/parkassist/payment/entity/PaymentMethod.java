package com.parkassist.payment.entity;

/**
 * How a payment was (or is being) settled.
 * <ul>
 *   <li>CASH, UPI, CARD, OTHER: settled at the counter and recorded as completed by the operator.</li>
 *   <li>BANK_TRANSFER: the customer transfers to the facility's configured bank account. The payment is
 *       created as PENDING and only becomes COMPLETED after an operator or administrator verifies receipt.</li>
 * </ul>
 */
public enum PaymentMethod {
    CASH,
    UPI,
    CARD,
    OTHER,
    BANK_TRANSFER;

    public boolean requiresVerification() {
        return this == BANK_TRANSFER;
    }
}
