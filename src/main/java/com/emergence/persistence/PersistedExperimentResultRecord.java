package com.emergence.persistence;

/**
 * Query projection representing a persisted experiment run result row.
 */
public record PersistedExperimentResultRecord(
        String runId,
        String experimentId,
        String sessionId,
        long seed,
        int durationTicks,
        long executionTimeMs,
        int finalPopulation,
        double survivalRate,
        double populationGrowthRate,
        double cooperationRate,
        double averageEnergy,
        int maxGeneration,
        double populationDiversity,
        double totalResourcesConsumed,
        String strategyEffectivenessJson,
        String evolutionaryTrendJson,
        String recordedAt
) {
}
