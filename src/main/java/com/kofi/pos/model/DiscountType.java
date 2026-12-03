package com.kofi.pos.model; // Domain-model package.

/** The statutory 20% discount applied to a receipt, if any. */
public enum DiscountType {
    NONE("None"), SENIOR("Senior Citizen (20%)"), PWD("PWD (20%)");

    private final String label;

    DiscountType(String label) { this.label = label; }

    public String label() { return label; }

    @Override public String toString() { return label; } // Shown in the checkout drop-down.
}
