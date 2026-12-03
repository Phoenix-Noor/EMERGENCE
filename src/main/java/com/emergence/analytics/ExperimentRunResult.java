package com.emergence.analytics;

import com.emergence.agent.AgentSurvivalRecord;
import com.emergence.core.SimulationConfig;
import com.emergence.game.StrategyType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Complete result of a single seeded simulation run executed by {@link ExperimentRunner}.
 */
public record ExperimentRunResult(
        String runId,
        String experimentId,
        String experimentName,
        long seed,
        int durationTicks,
        long executionTimeMillis,
        SimulationConfig config,
        AgentBehaviorMode behaviorMode,
        MetricsSnapshot finalSnapshot,
        double populationGrowthRate,
        TraitDistribution traitDistribution,
        TraitCorrelationReport survivalCorrelations,
        Map<StrategyType, StrategyEffectiveness> strategyEffectiveness,
        EvolutionaryTrend evolutionaryTrend,
        List<MetricsSnapshot> history,
        List<AgentSurvivalRecord> agentRecords
) {
    public ExperimentRunResult {
        Objects.requireNonNull(runId, "runId must not be null");
        Objects.requireNonNull(experimentId, "experimentId must not be null");
        Objects.requireNonNull(experimentName, "experimentName must not be null");
        Objects.requireNonNull(config, "config must not be null");
        Objects.requireNonNull(behaviorMode, "behaviorMode must not be null");
        Objects.requireNonNull(finalSnapshot, "finalSnapshot must not be null");
        Objects.requireNonNull(traitDistribution, "traitDistribution must not be null");
        Objects.requireNonNull(survivalCorrelations, "survivalCorrelations must not be null");
        Objects.requireNonNull(evolutionaryTrend, "evolutionaryTrend must not be null");
        strategyEffectiveness = strategyEffectiveness == null
                ? Map.of()
                : Collections.unmodifiableMap(new EnumMap<>(strategyEffectiveness));
        history = history == null ? List.of() : Collections.unmodifiableList(List.copyOf(history));
        agentRecords = agentRecords == null ? List.of() : Collections.unmodifiableList(List.copyOf(agentRecords));
    }
}
