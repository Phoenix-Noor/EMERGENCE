package com.emergence.analytics;

import com.emergence.agent.AgentTraits;
import com.emergence.game.StrategyType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable point-in-time snapshot of all simulation metrics across ecosystem,
 * game theory, swarm, social network, and evolutionary subsystems.
 */
public record MetricsSnapshot(
        long tick,
        int totalPopulation,
        long totalBirths,
        long totalDeaths,
        long intervalBirths,
        long intervalDeaths,
        double birthRate,
        double deathRate,
        double survivalRate,
        double averageEnergy,
        double averageHealth,
        double averageAge,
        double totalResourcesAvailable,
        double totalResourcesConsumed,
        double intervalResourcesConsumed,
        double cooperationRate,
        double defectionRate,
        double averagePayoff,
        int activeGroupCount,
        long totalGroupsFormed,
        long totalGroupsDissolved,
        double averageGroupSize,
        double averageGroupCohesion,
        double socialNetworkDensity,
        double averageTrust,
        int maxGeneration,
        double averageGeneration,
        double populationDiversity,
        AgentTraits meanTraits,
        Map<StrategyType, Long> strategyDistribution
) {
    public MetricsSnapshot {
        Objects.requireNonNull(meanTraits, "meanTraits must not be null");
        Map<StrategyType, Long> copy = new EnumMap<>(StrategyType.class);
        for (StrategyType type : StrategyType.values()) {
            copy.put(type, strategyDistribution != null ? strategyDistribution.getOrDefault(type, 0L) : 0L);
        }
        strategyDistribution = Collections.unmodifiableMap(copy);
    }
}
