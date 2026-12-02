package edu.marketplace.domain;

import java.math.BigDecimal;
import java.time.YearMonth;

public record SalesByMonth(YearMonth month, BigDecimal amount, long orderCount) {}
