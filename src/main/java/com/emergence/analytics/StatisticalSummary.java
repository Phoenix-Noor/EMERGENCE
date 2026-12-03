package com.emergence.analytics;

/**
 * Descriptive statistical summary of a numeric dataset.
 */
public record StatisticalSummary(
        int count,
        double mean,
        double median,
        double standardDeviation,
        double min,
        double max
) {
    public static final StatisticalSummary EMPTY = new StatisticalSummary(0, 0.0, 0.0, 0.0, 0.0, 0.0);
}
