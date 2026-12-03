package com.kofi.pos.model; // Domain-model package.

import java.math.BigDecimal;

/** Worked-out cart amounts: total = subtotal - vatExempt - discount. */
public record Quote(BigDecimal subtotal, BigDecimal vatExempt, BigDecimal discount, BigDecimal total) { }
