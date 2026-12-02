package edu.marketplace.domain;

public record BuyerAddress(
        long id,
        String label,
        String recipientName,
        String addressLine,
        String city,
        String postalCode,
        boolean defaultAddress
) {}
