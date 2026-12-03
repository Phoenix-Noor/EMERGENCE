package com.emergence.analytics;

import java.util.Objects;

/**
 * Per-trait descriptive statistical distribution across a population or cohort.
 */
public record TraitDistribution(
        StatisticalSummary aggression,
        StatisticalSummary cooperation,
        StatisticalSummary sociability,
        StatisticalSummary exploration,
        StatisticalSummary riskTolerance,
        StatisticalSummary trustPropensity
) {
    public static final TraitDistribution EMPTY = new TraitDistribution(
            StatisticalSummary.EMPTY,
            StatisticalSummary.EMPTY,
            StatisticalSummary.EMPTY,
            StatisticalSummary.EMPTY,
            StatisticalSummary.EMPTY,
            StatisticalSummary.EMPTY
    );

    public TraitDistribution {
        Objects.requireNonNull(aggression, "aggression summary must not be null");
        Objects.requireNonNull(cooperation, "cooperation summary must not be null");
        Objects.requireNonNull(sociability, "sociability summary must not be null");
        Objects.requireNonNull(exploration, "exploration summary must not be null");
        Objects.requireNonNull(riskTolerance, "riskTolerance summary must not be null");
        Objects.requireNonNull(trustPropensity, "trustPropensity summary must not be null");
    }
}
