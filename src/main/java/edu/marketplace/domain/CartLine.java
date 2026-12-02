package edu.marketplace.domain;

public record CartLine(long productId, int quantity) {
    public CartLine {
        if (productId <= 0) {
            throw new IllegalArgumentException("Product id must be positive.");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive.");
        }
    }
}
