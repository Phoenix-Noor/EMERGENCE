package com.emergence.persistence;

/**
 * Query projection representing a persisted historical analytics metric row.
 */
public record PersistedMetricRecord(
        long id,
        String sessionId,
        long tick,
        int totalPopulation,
        long totalBirths,
        long totalDeaths,
        double birthRate,
        double deathRate,
        double survivalRate,
        double averageEnergy,
        double averageHealth,
        double averageAge,
        double resourcesAvailable,
        double resourcesConsumed,
        double cooperationRate,
        double defectionRate,
        double averagePayoff,
        int activeGroups,
        long groupsFormed,
        long groupsDissolved,
        double networkDensity,
        double averageTrust,
        int maxGeneration,
        double averageGeneration,
        double populationDiversity
) {
}
