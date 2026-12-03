package com.emergence.persistence;

import com.emergence.core.SimulationConfig;

import java.util.List;

/**
 * Query projection representing a persisted experiment configuration row.
 */
public record PersistedExperimentConfigRecord(
        String experimentId,
        String name,
        String description,
        int durationTicks,
        String behaviorMode,
        List<Long> seeds,
        SimulationConfig baseConfig,
        String createdAt
) {
}
