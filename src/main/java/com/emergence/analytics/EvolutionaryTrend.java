package com.emergence.analytics;

import com.emergence.agent.AgentTraits;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Per-generation population summaries and linear evolutionary slopes across generations.
 */
public record EvolutionaryTrend(
        List<GenerationSummary> generationSummaries,
        double aggressionSlope,
        double cooperationSlope,
        double sociabilitySlope,
        double explorationSlope,
        double riskToleranceSlope,
        double trustPropensitySlope,
        double diversityChange
) {
    public static final EvolutionaryTrend EMPTY = new EvolutionaryTrend(
            List.of(), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    );

    public EvolutionaryTrend {
        generationSummaries = generationSummaries == null
                ? List.of()
                : Collections.unmodifiableList(List.copyOf(generationSummaries));
    }

    public record GenerationSummary(
            int generation,
            int agentCount,
            int survivingCount,
            double survivalRate,
            double meanAge,
            double meanOffspringCount,
            AgentTraits meanTraits,
            double traitDiversity
    ) {
        public GenerationSummary {
            Objects.requireNonNull(meanTraits, "meanTraits must not be null");
        }
    }
}
