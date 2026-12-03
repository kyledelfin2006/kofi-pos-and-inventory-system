package com.kofi.pos.model; // Domain-model package.

import java.math.BigDecimal;
import java.util.List;

/** One day's sales. Voided receipts count only in the two void figures, on the day they were sold. */
public record DailySummary(int receipts, BigDecimal grossSales, BigDecimal discounts, BigDecimal vatExempt,
                           BigDecimal netSales, int voidedReceipts, BigDecimal voidedTotal, List<CashierTotal> cashiers) {
    /** Completed receipts and net sales of one cashier. */
    public record CashierTotal(String cashier, int receipts, BigDecimal netSales) { }
}
