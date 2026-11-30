package com.parkassist.audit.entity;

public enum AuditActionType {
    ENTRY_CREATED,
    ENTRY_DENIED,
    TICKET_ISSUED,
    MANUAL_OVERRIDE,
    STATUS_CHANGED,
    PAYMENT_RECORDED,
    EXIT_COMPLETED,
    SLOT_BLOCKED,
    ADMIN_BOOTSTRAPPED
}
