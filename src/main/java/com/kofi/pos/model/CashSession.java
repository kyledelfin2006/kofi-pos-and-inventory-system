package com.kofi.pos.model; // Domain-model package.

import java.math.BigDecimal;      // Exact money.
import java.time.LocalDateTime;   // Date with time.

/** One cash-drawer shift, from the opening float to the counted cash at closing. */
public record CashSession(
        long id,                  // Increasing identifier.
        LocalDateTime openedAt,   // When the drawer was opened.
        String openedBy,          // Who opened it.
        BigDecimal openingFloat,  // Cash in the drawer at the start.
        LocalDateTime closedAt,   // Null while the session is still open.
        String closedBy,          // Blank while open.
        BigDecimal cashSales,     // Completed sales, frozen at closing (zero while open).
        BigDecimal refunds,       // Cash returned for voided sales made before this session.
        BigDecimal countedCash) { // Cash counted at closing; null while open.

    public boolean isOpen() { return closedAt == null; }

    /** Cash that should be in a closed drawer: float + sales - refunds. */
    public BigDecimal expectedCash() { return openingFloat.add(cashSales).subtract(refunds); }

    /** Counted minus expected: negative means short, positive means over. Zero while open. */
    public BigDecimal difference() { return countedCash == null ? BigDecimal.ZERO : countedCash.subtract(expectedCash()); }
}
