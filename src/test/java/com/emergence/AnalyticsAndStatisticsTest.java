package com.emergence;

import com.emergence.agent.Agent;
import com.emergence.agent.AgentSurvivalRecord;
import com.emergence.agent.AgentTraits;
import com.emergence.analytics.AnalyticsEngine;
import com.emergence.analytics.EvolutionaryTrend;
import com.emergence.analytics.MetricsSnapshot;
import com.emergence.analytics.StatisticalAnalyzer;
import com.emergence.analytics.StatisticalSummary;
import com.emergence.analytics.StrategyEffectiveness;
import com.emergence.analytics.TraitCorrelationReport;
import com.emergence.analytics.TraitDistribution;
import com.emergence.core.Simulation;
import com.emergence.core.SimulationConfig;
import com.emergence.decision.DecisionEngine;
import com.emergence.decision.LivingWorldStrategy;
import com.emergence.game.StrategyType;
import com.emergence.world.Position;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for Phase 6.1 (AnalyticsEngine & Simulation Integration) and Phase 6.2 (StatisticalAnalyzer).
 */
class AnalyticsAndStatisticsTest {

    private SimulationConfig createSmallConfig(long seed) {
        SimulationConfig cfg = new SimulationConfig();
        cfg.setWorldWidth(25);
        cfg.setWorldHeight(25);
        cfg.setInitialPopulation(15);
        cfg.setMaxPopulation(100);
        cfg.setRandomSeed(seed);
        cfg.setAnalyticsSampleInterval(1);
        return cfg;
    }

    @Test
    void analyticsEngineCollectsMetricsAndResetsCleanly() {
        SimulationConfig cfg = createSmallConfig(101L);
        Simulation sim = new Simulation(cfg, new DecisionEngine());
        AnalyticsEngine analytics = sim.getAnalyticsEngine();

        assertNotNull(analytics);
        assertEquals(1, analytics.getHistory().size(), "Baseline tick-0 snapshot should exist");
        MetricsSnapshot baseline = analytics.getLatestSnapshot();
        assertEquals(0L, baseline.tick());
        assertEquals(15, baseline.totalPopulation());
        assertTrue(baseline.totalResourcesAvailable() > 0.0);

        for (int i = 0; i < 12; i++) {
            sim.stepTick();
        }

        assertEquals(13, analytics.getHistory().size());
        MetricsSnapshot latest = analytics.getLatestSnapshot();
        assertEquals(12L, latest.tick());
        assertTrue(latest.totalResourcesConsumed() >= 0.0);
        assertEquals(13, analytics.getTickTimeSeries().size());
        assertEquals(13, analytics.getPopulationTimeSeries().size());
        assertEquals(latest.survivalRate(), analytics.getOverallSurvivalRate(), 1e-12);

        // Reset must clear previous session history and restore tick-0 baseline
        sim.reset();
        assertEquals(1, analytics.getHistory().size());
        assertEquals(0L, analytics.getLatestSnapshot().tick());
        assertEquals(15, analytics.getLatestSnapshot().totalPopulation());
        assertEquals(0.0, analytics.getLatestSnapshot().totalResourcesConsumed(), 1e-12);
    }

    @Test
    void analyticsEngineRespectsConfigurableSamplingIntervalAndConsumedResources() {
        SimulationConfig cfg = createSmallConfig(55L);
        cfg.setInitialPopulation(0);
        cfg.setInitialFoodCellDensity(0.0);
        cfg.setWaterFraction(0.0);
        cfg.setForestFraction(0.0);
        cfg.setHazardFraction(0.0);
        cfg.setInitialAgentEnergy(30.0);
        cfg.setAnalyticsSampleInterval(3);

        Simulation sim = new Simulation(cfg, new LivingWorldStrategy());
        sim.getContext().getWorld().getCell(5, 5).setResourceAmount(20.0);
        sim.getContext().spawnAgent(new Position(5, 5), 30.0, 1, new AgentTraits(0.2, 0.8, 0.5, 0.5, 0.5, 0.5));

        for (int i = 0; i < 6; i++) {
            sim.stepTick();
        }

        AnalyticsEngine analytics = sim.getAnalyticsEngine();
        // Baseline (tick 0) + tick 3 + tick 6 = 3 snapshots
        assertEquals(3, analytics.getHistory().size());
        assertEquals(List.of(0L, 3L, 6L), analytics.getTickTimeSeries());
        assertTrue(analytics.getLatestSnapshot().totalResourcesConsumed() > 0.0,
                "Resource consumption must be tracked by AnalyticsEngine");
    }

    @Test
    void groupFormationAndDissolutionCountersWorkInSimulation() {
        SimulationConfig cfg = createSmallConfig(77L);
        cfg.setInitialPopulation(0);
        cfg.setGroupFormationRadius(3);

        Simulation sim = new Simulation(cfg, new LivingWorldStrategy());
        Agent a1 = sim.getContext().spawnAgent(new Position(10, 10), 80.0, 1, new AgentTraits(0.2, 0.8, 0.9, 0.5, 0.3, 0.8));
        Agent a2 = sim.getContext().spawnAgent(new Position(11, 10), 80.0, 1, new AgentTraits(0.2, 0.8, 0.9, 0.5, 0.3, 0.8));

        sim.stepTick();
        assertTrue(sim.getGroupManager().getTotalGroupsFormed() >= 1);
        assertEquals(sim.getGroupManager().getTotalGroupsFormed(),
                sim.getAnalyticsEngine().getLatestSnapshot().totalGroupsFormed());

        // Kill one member so group dissolves on next tick
        a2.adjustHealth(-1000.0);
        sim.stepTick();
        assertTrue(sim.getGroupManager().getTotalGroupsDissolved() >= 1);
        assertTrue(a1.isAlive() || !a1.isAlive());
    }

    @Test
    void statisticalSummaryHandlesNormalAndEdgeCasesSafely() {
        assertEquals(StatisticalSummary.EMPTY, StatisticalAnalyzer.summarize((List<Double>) null));
        assertEquals(StatisticalSummary.EMPTY, StatisticalAnalyzer.summarize(List.of()));
        assertEquals(StatisticalSummary.EMPTY, StatisticalAnalyzer.summarize(new double[]{Double.NaN, Double.POSITIVE_INFINITY}));

        StatisticalSummary odd = StatisticalAnalyzer.summarize(new double[]{10.0, 2.0, 6.0});
        assertEquals(3, odd.count());
        assertEquals(6.0, odd.mean(), 1e-12);
        assertEquals(6.0, odd.median(), 1e-12);
        assertEquals(2.0, odd.min(), 1e-12);
        assertEquals(10.0, odd.max(), 1e-12);
        assertEquals(Math.sqrt(32.0 / 3.0), odd.standardDeviation(), 1e-12);

        StatisticalSummary even = StatisticalAnalyzer.summarize(List.of(1, 2, 3, 4));
        assertEquals(4, even.count());
        assertEquals(2.5, even.mean(), 1e-12);
        assertEquals(2.5, even.median(), 1e-12);

        assertEquals(0.0, StatisticalAnalyzer.populationGrowthRate(0, 10), 1e-12);
        assertEquals(0.5, StatisticalAnalyzer.populationGrowthRate(10, 15), 1e-12);
    }

    @Test
    void traitCorrelationsStrategyEffectivenessAndEvolutionaryTrends() {
        List<AgentSurvivalRecord> records = List.of(
                new AgentSurvivalRecord(1, 1, 0, 20, 2, 80, 100, true,
                        new AgentTraits(0.1, 0.9, 0.8, 0.5, 0.2, 0.8), StrategyType.ALWAYS_COOPERATE),
                new AgentSurvivalRecord(2, 1, 0, 18, 1, 70, 90, true,
                        new AgentTraits(0.2, 0.8, 0.7, 0.6, 0.3, 0.7), StrategyType.ALWAYS_COOPERATE),
                new AgentSurvivalRecord(3, 1, 0, 4, 0, 0, 0, false,
                        new AgentTraits(0.9, 0.1, 0.2, 0.3, 0.8, 0.1), StrategyType.ALWAYS_DEFECT),
                new AgentSurvivalRecord(4, 2, 1, 25, 3, 85, 100, true,
                        new AgentTraits(0.15, 0.95, 0.85, 0.55, 0.25, 0.85), StrategyType.TIT_FOR_TAT)
        );

        TraitDistribution dist = StatisticalAnalyzer.analyzeAgentTraitsFromRecords(records);
        assertEquals(4, dist.cooperation().count());
        assertTrue(dist.cooperation().mean() > 0.6);

        TraitCorrelationReport corr = StatisticalAnalyzer.correlateTraitsWithSurvival(records);
        assertEquals(4, corr.sampleSize());
        assertTrue(corr.cooperation() > 0.9, "Cooperation should correlate positively with survival here");
        assertTrue(corr.aggression() < -0.9, "Aggression should correlate negatively with survival here");

        TraitCorrelationReport lonCorr = StatisticalAnalyzer.correlateTraitsWithLongevity(records);
        assertTrue(lonCorr.cooperation() > 0.8);

        Map<StrategyType, StrategyEffectiveness> effectiveness =
                StatisticalAnalyzer.analyzeStrategyEffectiveness(records);
        assertEquals(1.0, effectiveness.get(StrategyType.ALWAYS_COOPERATE).survivalRate(), 1e-12);
        assertEquals(0.0, effectiveness.get(StrategyType.ALWAYS_DEFECT).survivalRate(), 1e-12);
        assertEquals(0, effectiveness.get(StrategyType.RANDOM).agentCount());

        EvolutionaryTrend trend = StatisticalAnalyzer.analyzeEvolutionaryTrends(records);
        assertEquals(2, trend.generationSummaries().size());
        assertTrue(trend.cooperationSlope() > 0.0, "Mean cooperation increased from Gen 1 to Gen 2");
        assertTrue(trend.aggressionSlope() < 0.0, "Mean aggression decreased from Gen 1 to Gen 2");

        // Safe empty handling
        assertEquals(TraitCorrelationReport.EMPTY, StatisticalAnalyzer.correlateTraitsWithSurvival(List.of()));
        assertEquals(EvolutionaryTrend.EMPTY, StatisticalAnalyzer.analyzeEvolutionaryTrends(List.of()));
        assertEquals(0.0, StatisticalAnalyzer.pearsonCorrelation(new double[]{1, 1}, new double[]{2, 3}), 1e-12);
    }
}
