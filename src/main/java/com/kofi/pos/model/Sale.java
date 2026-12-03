package com.kofi.pos.model; // Domain-model package.

import java.math.BigDecimal;   // Exact decimal type for money.
import java.time.LocalDateTime; // Timestamp type.

/** A completed or voided receipt. */
public record Sale(
        String receiptNo,          // Unique receipt id such as R-20261112-0001.
        LocalDateTime soldAt,      // When the sale was completed.
        String cashier,            // Username of the cashier who made the sale.
        BigDecimal subtotal,       // Sum of the lines before discount.
        BigDecimal discount,       // Peso value of the discount.
        BigDecimal total,          // subtotal - vatExempt - discount.
        BigDecimal cashTendered,   // Cash handed over by the customer.
        BigDecimal changeAmount,   // cashTendered - total.
        String status,             // "COMPLETED" or "VOID".
        String voidReason,         // Why the sale was voided (blank otherwise).
        DiscountType discountType, // NONE also covers older receipts with a typed peso discount.
        String holderName,         // Senior/PWD cardholder (blank otherwise).
        String idNumber,           // Their ID number (blank otherwise).
        BigDecimal vatExempt) {    // VAT removed before the 20%.

    /** A receipt without a Senior/PWD discount. */
    public Sale(String receiptNo, LocalDateTime soldAt, String cashier, BigDecimal subtotal, BigDecimal discount,
                BigDecimal total, BigDecimal cashTendered, BigDecimal changeAmount, String status, String voidReason) {
        this(receiptNo, soldAt, cashier, subtotal, discount, total, cashTendered, changeAmount, status, voidReason,
                DiscountType.NONE, "", "", new BigDecimal("0.00"));
    }

    /** Returns a copy of this sale marked VOID with the given reason; the original record is unchanged. */
    public Sale voided(String reason) {
        // Copy every field as-is, but force the status to "VOID" and store the reason.
        return new Sale(receiptNo, soldAt, cashier, subtotal, discount, total,
                cashTendered, changeAmount, "VOID", reason, discountType, holderName, idNumber, vatExempt);
    }
}
