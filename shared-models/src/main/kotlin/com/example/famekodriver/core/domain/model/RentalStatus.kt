package com.example.famekodriver.core.domain.model

enum class RentalStatus {
    PENDING_OWNER_APPROVAL,
    APPROVED_AWAITING_PAYMENT,
    BOOKED,
    ACTIVE,
    RETURN_PENDING,
    COMPLETED,
    REJECTED,
    CANCELLED,
    EXPIRED,
    // Backwards Compatibility Aliases
    PENDING,
    APPROVED,
    ASSIGNED
}
