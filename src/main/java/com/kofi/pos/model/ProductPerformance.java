package com.kofi.pos.model; // Domain-model package.

import java.math.BigDecimal; // Exact money.

/** What one product earned over a report period. */
public record ProductPerformance(
        String sku,
        String productName,
        int quantity,           // Units sold.
        BigDecimal netSales,    // Sales after each receipt's discount share.
        BigDecimal cost,        // Cost of the units whose cost was recorded.
        BigDecimal profit,      // Net sales minus cost, for units with a recorded cost only.
        int uncostedQuantity) { } // Units sold before costs were recorded (left out of profit).
