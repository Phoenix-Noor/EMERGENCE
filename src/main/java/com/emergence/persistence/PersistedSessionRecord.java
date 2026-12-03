package com.emergence.persistence;

/**
 * Query projection representing a persisted simulation session row.
 */
public record PersistedSessionRecord(
        String sessionId,
        String configId,
        String name,
        String behaviorMode,
        String startedAt,
        String endedAt,
        long totalTicks,
        int finalPopulation,
        long totalBirths,
        long totalDeaths,
        String status
) {
}
