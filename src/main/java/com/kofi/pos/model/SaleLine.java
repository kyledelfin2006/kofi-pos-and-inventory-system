package com.kofi.pos.model; // Domain-model package.

import java.math.BigDecimal; // Exact decimal type: never use double for money.

/** A historical, price-locked line on a receipt. */
public record SaleLine(
        String receiptNo,       // Receipt this line belongs to.
        String sku,             // Product code at the time of sale.
        String productName,     // Product name copied at sale time (so later renames don't change history).
        BigDecimal unitPrice,   // Price per unit at sale time.
        int quantity,           // Units sold.
        BigDecimal lineTotal,   // unitPrice x quantity.
        BigDecimal unitCost,    // Cost per unit at sale time; null for sales recorded before costs were kept.
        int discountedQuantity, // Units that received the Senior/PWD discount.
        BigDecimal lineDiscount, // 20% amount; null on older receipts, which only have a receipt discount.
        BigDecimal lineVatExempt) { // VAT removed from this line; null on older receipts.

    /** A line from before discounts were recorded per line. */
    public SaleLine(String receiptNo, String sku, String productName, BigDecimal unitPrice, int quantity,
                    BigDecimal lineTotal, BigDecimal unitCost) {
        this(receiptNo, sku, productName, unitPrice, quantity, lineTotal, unitCost, 0, null, null);
    }
}
