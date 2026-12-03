package com.emergence;

import com.emergence.analytics.AgentBehaviorMode;
import com.emergence.analytics.ExperimentConfig;
import com.emergence.analytics.ExperimentPresets;
import com.emergence.analytics.ExperimentRunner;
import com.emergence.analytics.ExperimentSummary;
import com.emergence.core.SimulationConfig;
import com.emergence.game.StrategyType;
import com.emergence.persistence.ConfigManager;
import com.emergence.persistence.DatabaseCsvExporter;
import com.emergence.persistence.DatabaseManager;
import com.emergence.persistence.EmergenceRepository;
import com.emergence.persistence.PersistedExperimentResultRecord;
import com.emergence.persistence.PersistedMetricRecord;
import com.emergence.persistence.PersistenceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for Phase 7.5 Configuration Management, validation, presets, and stored DB CSV export.
 */
class ConfigManagementTest {

    @Test
    void jsonExportAndImportRoundTripsSimulationAndExperimentConfigs(@TempDir Path tempDir) {
        SimulationConfig simCfg = ConfigManager.createDefaultSimulationConfig();
        simCfg.setWorldWidth(64);
        simCfg.setWorldHeight(48);
        simCfg.setInitialPopulation(32);
        simCfg.setMaxPopulation(150);
        simCfg.setMutationRate(0.42);
        simCfg.setMutationStrength(0.15);
        simCfg.setInitialStrategyOverride(StrategyType.CONDITIONAL_COOPERATION);
        simCfg.setRandomSeed(777L);

        Path simJson = tempDir.resolve("sim-config.json");
        ConfigManager.exportSimulationConfig(simCfg, simJson);
        assertTrue(Files.exists(simJson));

        SimulationConfig loadedSim = ConfigManager.importSimulationConfig(simJson);
        assertEquals(64, loadedSim.getWorldWidth());
        assertEquals(48, loadedSim.getWorldHeight());
        assertEquals(32, loadedSim.getInitialPopulation());
        assertEquals(0.42, loadedSim.getMutationRate(), 1e-12);
        assertEquals(StrategyType.CONDITIONAL_COOPERATION, loadedSim.getInitialStrategyOverride());
        assertEquals(777L, loadedSim.getRandomSeed());

        ExperimentConfig expCfg = new ExperimentConfig("Saved Exp", "Round-trip JSON", 75, simCfg)
                .withSeedRange(10L, 4);
        expCfg.setBehaviorMode(AgentBehaviorMode.LIVING_WORLD);

        Path expJson = tempDir.resolve("exp-config.json");
        ConfigManager.exportExperimentConfig(expCfg, expJson);
        ExperimentConfig loadedExp = ConfigManager.importExperimentConfig(expJson);
        assertEquals("Saved Exp", loadedExp.getName());
        assertEquals(75, loadedExp.getDurationTicks());
        assertEquals(AgentBehaviorMode.LIVING_WORLD, loadedExp.getBehaviorMode());
        assertEquals(List.of(10L, 11L, 12L, 13L), loadedExp.getSeeds());
    }

    @Test
    void rejectsInvalidJsonAndOutOfRangeParametersWithClearMessages(@TempDir Path tempDir) throws Exception {
        assertThrows(PersistenceException.class, () -> ConfigManager.fromSimulationConfigJson(""));
        assertThrows(PersistenceException.class, () -> ConfigManager.fromSimulationConfigJson("{not-valid-json"));

        PersistenceException unknownFieldEx = assertThrows(PersistenceException.class,
                () -> ConfigManager.fromSimulationConfigJson("{\"unknownProperty\": 123}"));
        assertTrue(unknownFieldEx.getMessage().contains("Invalid SimulationConfig JSON"));

        PersistenceException badMutEx = assertThrows(PersistenceException.class,
                () -> ConfigManager.fromSimulationConfigJson("{\"mutationRate\": 1.8}"));
        assertTrue(badMutEx.getMessage().contains("mutationRate"));

        Path missing = tempDir.resolve("does-not-exist.json");
        assertThrows(PersistenceException.class, () -> ConfigManager.importSimulationConfig(missing));

        Path badTerrain = tempDir.resolve("bad-terrain.json");
        Files.writeString(badTerrain, "{\"waterFraction\": 0.6, \"forestFraction\": 0.5}");
        PersistenceException terrainEx = assertThrows(PersistenceException.class,
                () -> ConfigManager.importSimulationConfig(badTerrain));
        assertTrue(terrainEx.getMessage().contains("Terrain fractions"));
    }

    @Test
    void validationCatchesInvalidConfigBoundsAndDefaultsRestoreCleanly() {
        SimulationConfig def = ConfigManager.createDefaultSimulationConfig();
        assertEquals(100, def.getWorldWidth());
        assertEquals(42L, def.getRandomSeed());
        assertDoesNotThrow(def::validate);

        SimulationConfig invalid = def.copy();
        invalid.setInitialPopulation(500);
        invalid.setMaxPopulation(100);
        assertThrows(IllegalArgumentException.class, invalid::validate);

        SimulationConfig invalidFood = def.copy();
        invalidFood.setInitialFoodCellDensity(-0.1);
        assertThrows(IllegalArgumentException.class, invalidFood::validate);

        ExperimentConfig defExp = ConfigManager.createDefaultExperimentConfig();
        assertDoesNotThrow(defExp::validate);
    }

    @Test
    void presetsAreValidIsolatedAndDiscoverable() {
        List<ExperimentPresets.Preset> presets = ExperimentPresets.all();
        assertTrue(presets.size() >= 5);
        for (ExperimentPresets.Preset p : presets) {
            assertDoesNotThrow(() -> p.copyConfig().validate());
        }
        ExperimentPresets.Preset scarcity = ExperimentPresets.findByName("SCARCITY");
        assertNotNull(scarcity);
        ExperimentConfig copyA = scarcity.copyConfig();
        copyA.setName("Modified");
        assertNotEquals("Modified", scarcity.copyConfig().getName());
    }

    @Test
    void databaseCsvExporterWritesStoredMetricsAndResults(@TempDir Path tempDir) throws Exception {
        SimulationConfig base = new SimulationConfig();
        base.setWorldWidth(20);
        base.setWorldHeight(20);
        base.setInitialPopulation(10);
        base.setMaxPopulation(50);
        base.setAnalyticsSampleInterval(2);

        ExperimentConfig exp = new ExperimentConfig("DB CSV Exp", "Test", 6, base).withSeedRange(1L, 2);
        ExperimentSummary summary = new ExperimentRunner().runExperiment(exp);

        try (DatabaseManager db = DatabaseManager.inMemory()) {
            EmergenceRepository repo = new EmergenceRepository(db);
            repo.saveExperimentSummary(summary);

            List<PersistedExperimentResultRecord> results = repo.loadExperimentResults(exp.getExperimentId());
            List<PersistedMetricRecord> metrics = repo.loadSessionMetrics(results.get(0).sessionId());

            Path resCsv = tempDir.resolve("stored_results.csv");
            Path metCsv = tempDir.resolve("stored_metrics.csv");
            DatabaseCsvExporter.exportStoredExperimentResults(results, resCsv);
            DatabaseCsvExporter.exportStoredMetrics(metrics, metCsv);

            assertEquals(3, Files.readAllLines(resCsv).size()); // header + 2 runs
            assertTrue(Files.readAllLines(metCsv).size() >= 4); // header + ticks 0,2,4,6
        }
    }
}
