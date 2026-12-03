package com.emergence.analytics;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Aggregated multi-seed statistical summary for an {@link ExperimentConfig}.
 */
public record ExperimentSummary(
        String experimentId,
        String name,
        String description,
        int runCount,
        int durationTicks,
        ExperimentConfig experimentConfig,
        StatisticalSummary finalPopulationStats,
        StatisticalSummary survivalRateStats,
        StatisticalSummary cooperationRateStats,
        StatisticalSummary averageEnergyStats,
        StatisticalSummary maxGenerationStats,
        StatisticalSummary diversityStats,
        StatisticalSummary resourcesConsumedStats,
        StatisticalSummary populationGrowthStats,
        List<ExperimentRunResult> runs
) {
    public ExperimentSummary {
        Objects.requireNonNull(experimentId, "experimentId must not be null");
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(experimentConfig, "experimentConfig must not be null");
        Objects.requireNonNull(finalPopulationStats, "finalPopulationStats must not be null");
        Objects.requireNonNull(survivalRateStats, "survivalRateStats must not be null");
        Objects.requireNonNull(cooperationRateStats, "cooperationRateStats must not be null");
        Objects.requireNonNull(averageEnergyStats, "averageEnergyStats must not be null");
        Objects.requireNonNull(maxGenerationStats, "maxGenerationStats must not be null");
        Objects.requireNonNull(diversityStats, "diversityStats must not be null");
        Objects.requireNonNull(resourcesConsumedStats, "resourcesConsumedStats must not be null");
        Objects.requireNonNull(populationGrowthStats, "populationGrowthStats must not be null");
        runs = runs == null ? List.of() : Collections.unmodifiableList(List.copyOf(runs));
    }
}
