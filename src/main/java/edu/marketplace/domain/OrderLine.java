package edu.marketplace.domain;

import java.math.BigDecimal;

public record OrderLine(
        long productId,
        String productName,
        BigDecimal unitPrice,
        int quantity
) {
    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
