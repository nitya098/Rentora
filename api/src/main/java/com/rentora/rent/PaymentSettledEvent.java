package com.rentora.rent;

import java.util.UUID;

/** Published inside the transaction that settles a payment, so other features can react (deposit settlement). */
public record PaymentSettledEvent(UUID tenancyId, UUID paymentId) {}
