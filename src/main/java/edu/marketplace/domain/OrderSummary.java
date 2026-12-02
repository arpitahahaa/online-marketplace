package edu.marketplace.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrderSummary(
        long id,
        long buyerId,
        long sellerId,
        String buyerName,
        String sellerName,
        BigDecimal total,
        OrderStatus status,
        LocalDateTime createdAt,
        String deliveryRecipient,
        String deliveryAddress
) {}
