package edu.marketplace.domain;

import java.math.BigDecimal;

/** A saved product together with the price the buyer saw when saving it. */
public record WishlistEntry(Product product, BigDecimal savedPrice) {}
