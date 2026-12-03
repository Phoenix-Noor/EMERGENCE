package com.emergence;

import com.emergence.analytics.AgentBehaviorMode;
import com.emergence.analytics.CsvExporter;
import com.emergence.analytics.ExperimentComparison;
import com.emergence.analytics.ExperimentConfig;
import com.emergence.analytics.ExperimentRunner;
import com.emergence.analytics.ExperimentSummary;
import com.emergence.analytics.MetricsSnapshot;
import com.emergence.analytics.StatisticalAnalyzer;
import com.emergence.core.Simulation;
import com.emergence.core.SimulationConfig;
import com.emergence.decision.DecisionEngine;
import com.emergence.game.StrategyType;
import com.emergence.persistence.DatabaseManager;
import com.emergence.persistence.EmergenceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end Phase 6 integration verification across Simulation, AnalyticsEngine,
 * StatisticalAnalyzer, ExperimentRunner, CsvExporter, and SQLite EmergenceRepository.
 */
class Phase6IntegrationTest {

    @Test
    void handlesZeroPopulationExtinctionSafelyInAnalyticsAndStats() {
        SimulationConfig cfg = new SimulationConfig();
        cfg.setWorldWidth(12);
        cfg.setWorldHeight(12);
        cfg.setInitialPopulation(4);
        cfg.setMaxPopulation(20);
        cfg.setInitialFoodCellDensity(0.0);
        cfg.setResourceRegenerationRate(0.0);
        cfg.setWaterFraction(0.0);
        cfg.setForestFraction(0.0);
        cfg.setHazardFraction(0.0);
        cfg.setInitialAgentEnergy(3.0);
        cfg.setBaseMetabolismCost(1.5);
        cfg.setRandomSeed(12L);

        Simulation sim = new Simulation(cfg, new DecisionEngine());
        for (int i = 0; i < 6; i++) {
            sim.stepTick();
        }

        MetricsSnapshot latest = sim.getAnalyticsEngine().getLatestSnapshot();
        assertEquals(0, latest.totalPopulation());
        assertEquals(0.0, latest.survivalRate(), 1e-12);
        assertEquals(0.0, latest.averageEnergy(), 1e-12);
        assertEquals(0.0, latest.populationDiversity(), 1e-12);

        double growth = StatisticalAnalyzer.populationGrowthRate(sim.getAnalyticsEngine().getHistory());
        assertEquals(-1.0, growth, 1e-12);
    }

    @Test
    void fullHeadlessExperimentWorkflowWithCsvExportAndSqlitePersistence(@TempDir Path tempDir) throws Exception {
        SimulationConfig base = new SimulationConfig();
        base.setWorldWidth(30);
        base.setWorldHeight(30);
        base.setInitialPopulation(18);
        base.setMaxPopulation(100);
        base.setAnalyticsSampleInterval(5);

        ExperimentConfig coopHighResource = new ExperimentConfig(
                "Coop High Resource",
                "Abundant food, low mutation, Always Cooperate",
                25,
                base
        ).withSeedRange(700L, 2)
                .withResourceAvailability(0.35, 0.6, 25.0)
                .withMutation(0.10, 0.05)
                .withStrategyOverride(StrategyType.ALWAYS_COOPERATE);

        ExperimentConfig titForTatHighMutation = new ExperimentConfig(
                "TFT High Mutation",
                "Moderate food, higher mutation, Tit-for-Tat",
                25,
                base
        ).withSeedRange(700L, 2)
                .withResourceAvailability(0.18, 0.35, 25.0)
                .withMutation(0.45, 0.18)
                .withStrategyOverride(StrategyType.TIT_FOR_TAT);

        ExperimentRunner runner = new ExperimentRunner();
        ExperimentComparison comparison = runner.runBatch(List.of(coopHighResource, titForTatHighMutation));

        assertEquals(2, comparison.experiments().size());
        ExperimentSummary s1 = comparison.experiments().get(0);
        ExperimentSummary s2 = comparison.experiments().get(1);

        assertEquals(2, s1.runCount());
        assertEquals(2, s2.runCount());
        // Tick 0 baseline + ticks 5, 10, 15, 20, 25 = 6 snapshots
        assertEquals(6, s1.runs().get(0).history().size());

        Path dbPath = tempDir.resolve("phase6_lab.db");
        Path compCsv = tempDir.resolve("comparison.csv");
        Path runsCsv = tempDir.resolve("s1_runs.csv");
        Path histCsv = tempDir.resolve("s1_run0_history.csv");

        CsvExporter.exportComparison(comparison, compCsv);
        CsvExporter.exportExperimentRuns(s1, runsCsv);
        CsvExporter.exportRunHistory(s1.runs().get(0), histCsv);

        assertTrue(Files.size(compCsv) > 0);
        assertTrue(Files.size(runsCsv) > 0);
        assertTrue(Files.size(histCsv) > 0);

        try (DatabaseManager db = new DatabaseManager(dbPath)) {
            EmergenceRepository repo = new EmergenceRepository(db);
            repo.saveExperimentSummary(s1);
            repo.saveExperimentSummary(s2);

            assertEquals(2, repo.listExperimentConfigs().size());
            assertEquals(4, repo.listSessions().size());
            assertEquals(2, repo.loadExperimentResults(coopHighResource.getExperimentId()).size());
            assertEquals(2, repo.loadExperimentResults(titForTatHighMutation.getExperimentId()).size());
        }

        // Also verify standalone Simulation session persistence works independently
        Simulation standalone = new Simulation(base, new DecisionEngine());
        for (int i = 0; i < 10; i++) {
            standalone.stepTick();
        }
        try (DatabaseManager db = new DatabaseManager(dbPath)) {
            EmergenceRepository repo = new EmergenceRepository(db);
            String sid = repo.saveSimulationSession(standalone, "Standalone Run", AgentBehaviorMode.DECISION_ENGINE);
            assertTrue(repo.findSession(sid).isPresent());
            assertEquals(3, repo.loadSessionMetrics(sid).size()); // ticks 0, 5, 10
        }
    }
}
