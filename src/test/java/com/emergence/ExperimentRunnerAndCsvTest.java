package com.emergence;

import com.emergence.analytics.AgentBehaviorMode;
import com.emergence.analytics.CsvExporter;
import com.emergence.analytics.ExperimentComparison;
import com.emergence.analytics.ExperimentConfig;
import com.emergence.analytics.ExperimentRunResult;
import com.emergence.analytics.ExperimentRunner;
import com.emergence.analytics.ExperimentSummary;
import com.emergence.analytics.SimulationExperiment;
import com.emergence.core.SimulationConfig;
import com.emergence.game.StrategyType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for Phase 6.3: Headless Experiment Runner, reproducibility, comparison, and CSV export.
 */
class ExperimentRunnerAndCsvTest {

    private SimulationConfig fastWorldConfig() {
        SimulationConfig cfg = new SimulationConfig();
        cfg.setWorldWidth(25);
        cfg.setWorldHeight(25);
        cfg.setInitialPopulation(12);
        cfg.setMaxPopulation(80);
        cfg.setAnalyticsSampleInterval(2);
        return cfg;
    }

    @Test
    void headlessExperimentProducesReproducibleResultsWithFixedSeeds() {
        ExperimentConfig expCfg = new ExperimentConfig(
                "Reproducibility Test",
                "Verifies deterministic headless execution",
                15,
                fastWorldConfig()
        ).withSeedRange(100L, 2)
                .withMutation(0.2, 0.1)
                .withResourceAvailability(0.25, 0.5, 25.0);

        SimulationExperiment experiment = new SimulationExperiment(expCfg);
        assertEquals("Reproducibility Test", experiment.getName());

        ExperimentRunner runner = new ExperimentRunner();
        List<String> progressCalls = new ArrayList<>();
        ExperimentSummary summary1 = runner.runExperiment(expCfg, (done, total) -> progressCalls.add(done + "/" + total));
        ExperimentSummary summary2 = runner.runExperiment(experiment);

        assertEquals(List.of("1/2", "2/2"), progressCalls);
        assertEquals(2, summary1.runCount());
        assertEquals(summary1.finalPopulationStats().mean(), summary2.finalPopulationStats().mean(), 1e-12);
        assertEquals(summary1.cooperationRateStats().mean(), summary2.cooperationRateStats().mean(), 1e-12);

        ExperimentRunResult r1 = summary1.runs().get(0);
        ExperimentRunResult r2 = summary2.runs().get(0);
        assertEquals(r1.finalSnapshot().totalPopulation(), r2.finalSnapshot().totalPopulation());
        assertEquals(r1.finalSnapshot().totalResourcesAvailable(), r2.finalSnapshot().totalResourcesAvailable(), 1e-12);
        assertEquals(r1.history().size(), r2.history().size());
    }

    @Test
    void batchComparisonAcrossStrategiesAndResourceSettings() {
        ExperimentConfig richCoop = new ExperimentConfig(
                "Rich Cooperative",
                "High resources + Always Cooperate",
                15,
                fastWorldConfig()
        ).withSeedRange(200L, 2)
                .withResourceAvailability(0.45, 0.8, 30.0)
                .withStrategyOverride(StrategyType.ALWAYS_COOPERATE);

        ExperimentConfig scarceDefect = new ExperimentConfig(
                "Scarce Defective",
                "Low resources + Always Defect",
                15,
                fastWorldConfig()
        ).withSeedRange(200L, 2)
                .withResourceAvailability(0.05, 0.05, 10.0)
                .withStrategyOverride(StrategyType.ALWAYS_DEFECT);
        scarceDefect.setBehaviorMode(AgentBehaviorMode.LIVING_WORLD);

        ExperimentRunner runner = new ExperimentRunner();
        ExperimentComparison comparison = runner.runBatch(List.of(richCoop, scarceDefect));

        assertEquals(2, comparison.experiments().size());
        assertNotNull(comparison.highestSurvivalExperiment());
        assertNotNull(comparison.highestPopulationExperiment());
        assertNotNull(comparison.highestCooperationExperiment());
        assertEquals("Rich Cooperative", comparison.highestCooperationExperiment().name());

        String table = comparison.formatComparisonTable();
        assertTrue(table.contains("Rich Cooperative"));
        assertTrue(table.contains("Scarce Defective"));
    }

    @Test
    void csvExporterWritesHistoryRunsAndComparisonFiles(@TempDir Path tempDir) throws Exception {
        ExperimentConfig cfgA = new ExperimentConfig("Exp A, \"Quoted\"", "Desc", 10, fastWorldConfig())
                .withSeedRange(10L, 2)
                .withAnalyticsSampleInterval(2);
        ExperimentConfig cfgB = new ExperimentConfig("Exp B", "Desc B", 10, fastWorldConfig())
                .withSeedRange(20L, 2)
                .withAnalyticsSampleInterval(2);

        ExperimentRunner runner = new ExperimentRunner();
        ExperimentComparison comparison = runner.runBatch(List.of(cfgA, cfgB));
        ExperimentSummary summaryA = comparison.experiments().get(0);
        ExperimentRunResult run0 = summaryA.runs().get(0);

        Path historyCsv = tempDir.resolve("nested/history.csv");
        Path runsCsv = tempDir.resolve("runs.csv");
        Path compCsv = tempDir.resolve("comparison.csv");

        CsvExporter.exportRunHistory(run0, historyCsv);
        CsvExporter.exportExperimentRuns(summaryA, runsCsv);
        CsvExporter.exportComparison(comparison, compCsv);

        List<String> historyLines = Files.readAllLines(historyCsv);
        assertTrue(historyLines.size() >= 6, "Header + baseline tick 0 + ticks 2,4,6,8,10");
        assertTrue(historyLines.get(0).startsWith("tick,totalPopulation,"));

        List<String> runLines = Files.readAllLines(runsCsv);
        assertEquals(3, runLines.size(), "Header + 2 seeded runs");
        assertTrue(runLines.get(1).contains("\"Exp A, \"\"Quoted\"\"\""), "RFC 4180 escaping must quote commas and quotes");

        List<String> compLines = Files.readAllLines(compCsv);
        assertEquals(3, compLines.size(), "Header + 2 experiment summaries");
    }
}
