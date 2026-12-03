package com.kofi.pos.model; // Domain-model package.

/** A product and quantity currently being prepared for checkout. */
public record CartLine(
        Product product, // The product being bought.
        int quantity,    // How many units of it are in the cart.
        int qualifying) { // Units the Senior/PWD cardholder consumes (0 to quantity).

    public CartLine(Product product, int quantity) { this(product, quantity, quantity); } // All units qualify until the cashier lowers it.
}
