package com.emergence.analytics;

/**
 * Pearson correlation coefficients [-1.0, 1.0] between each genetic trait and a target outcome
 * (e.g., survival indicator or longevity). Returns 0.0 when correlation is undefined.
 */
public record TraitCorrelationReport(
        int sampleSize,
        double aggression,
        double cooperation,
        double sociability,
        double exploration,
        double riskTolerance,
        double trustPropensity
) {
    public static final TraitCorrelationReport EMPTY = new TraitCorrelationReport(0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
}
