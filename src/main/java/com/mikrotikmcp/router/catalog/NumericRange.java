package com.mikrotikmcp.router.catalog;

public record NumericRange(int minimum, int maximum) {
    public NumericRange {
        if (minimum > maximum) throw new IllegalArgumentException("minimum must not exceed maximum");
    }
}
