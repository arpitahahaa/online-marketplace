package edu.marketplace.domain;

import java.math.BigDecimal;

public record Product(
        long id,
        long sellerId,
        String name,
        String description,
        BigDecimal price,
        int stock,
        boolean active
) {}
