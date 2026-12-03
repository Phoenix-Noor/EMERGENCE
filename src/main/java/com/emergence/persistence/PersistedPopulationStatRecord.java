package com.emergence.persistence;

/**
 * Query projection representing a persisted agent population statistics row.
 */
public record PersistedPopulationStatRecord(
        long id,
        String sessionId,
        long tick,
        double meanAggression,
        double meanCooperation,
        double meanSociability,
        double meanExploration,
        double meanRiskTolerance,
        double meanTrustPropensity,
        String traitDistributionJson,
        String strategyDistributionJson,
        String traitSurvivalCorrelationJson
) {
}
