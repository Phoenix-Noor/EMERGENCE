package com.emergence;

import com.emergence.analytics.AgentBehaviorMode;
import com.emergence.analytics.ExperimentConfig;
import com.emergence.analytics.ExperimentRunner;
import com.emergence.analytics.ExperimentSummary;
import com.emergence.core.Simulation;
import com.emergence.core.SimulationConfig;
import com.emergence.decision.DecisionEngine;
import com.emergence.game.StrategyType;
import com.emergence.persistence.DatabaseManager;
import com.emergence.persistence.EmergenceRepository;
import com.emergence.persistence.PersistedExperimentConfigRecord;
import com.emergence.persistence.PersistedExperimentResultRecord;
import com.emergence.persistence.PersistedMetricRecord;
import com.emergence.persistence.PersistedPopulationStatRecord;
import com.emergence.persistence.PersistedSessionRecord;
import com.emergence.persistence.PersistenceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for Phase 6.4: SQLite database schema initialization, persistence, querying,
 * resource cleanup, and error handling.
 */
class SqlitePersistenceTest {

    @Test
    void schemaInitializesAllRequiredTablesInMemory() {
        try (DatabaseManager db = DatabaseManager.inMemory()) {
            List<String> tables = db.listTables();
            assertTrue(tables.contains("simulation_configs"));
            assertTrue(tables.contains("simulation_sessions"));
            assertTrue(tables.contains("analytics_metrics"));
            assertTrue(tables.contains("population_statistics"));
            assertTrue(tables.contains("experiment_configs"));
            assertTrue(tables.contains("experiment_results"));
        }
    }

    @Test
    void savesAndLoadsSimulationConfigAndSessionInFileDatabase(@TempDir Path tempDir) {
        Path dbFile = tempDir.resolve("db/emergence_test.sqlite");

        SimulationConfig cfg = new SimulationConfig();
        cfg.setWorldWidth(25);
        cfg.setWorldHeight(25);
        cfg.setInitialPopulation(14);
        cfg.setMaxPopulation(80);
        cfg.setRandomSeed(321L);
        cfg.setMutationRate(0.35);
        cfg.setAnalyticsSampleInterval(2);
        cfg.setInitialStrategyOverride(StrategyType.TIT_FOR_TAT);

        Simulation sim = new Simulation(cfg, new DecisionEngine());
        for (int i = 0; i < 8; i++) {
            sim.stepTick();
        }

        String sessionId;
        try (DatabaseManager db = new DatabaseManager(dbFile)) {
            EmergenceRepository repo = new EmergenceRepository(db);

            String configId = repo.saveSimulationConfig("cfg-1", cfg);
            Optional<SimulationConfig> loadedCfg = repo.loadSimulationConfig(configId);
            assertTrue(loadedCfg.isPresent());
            assertEquals(25, loadedCfg.get().getWorldWidth());
            assertEquals(321L, loadedCfg.get().getRandomSeed());
            assertEquals(0.35, loadedCfg.get().getMutationRate(), 1e-12);
            assertEquals(StrategyType.TIT_FOR_TAT, loadedCfg.get().getInitialStrategyOverride());

            sessionId = repo.saveSimulationSession(sim, "Test Session", AgentBehaviorMode.DECISION_ENGINE);
            assertNotNull(sessionId);
        }

        assertTrue(Files.exists(dbFile));

        // Re-open database file to confirm true disk persistence across connections
        try (DatabaseManager db2 = new DatabaseManager(dbFile)) {
            EmergenceRepository repo2 = new EmergenceRepository(db2);
            Optional<PersistedSessionRecord> sessionOpt = repo2.findSession(sessionId);
            assertTrue(sessionOpt.isPresent());
            PersistedSessionRecord session = sessionOpt.get();
            assertEquals("Test Session", session.name());
            assertEquals(8L, session.totalTicks());
            assertEquals(sim.getContext().getLivingPopulationCount(), session.finalPopulation());

            List<PersistedMetricRecord> metrics = repo2.loadSessionMetrics(sessionId);
            // Baseline (0) + 2, 4, 6, 8 = 5 rows
            assertEquals(5, metrics.size());
            assertEquals(0L, metrics.get(0).tick());
            assertEquals(8L, metrics.get(4).tick());

            List<PersistedPopulationStatRecord> popStats = repo2.loadPopulationStatistics(sessionId);
            assertEquals(1, popStats.size());
            assertEquals(8L, popStats.get(0).tick());
            assertTrue(popStats.get(0).strategyDistributionJson().contains("TIT_FOR_TAT"));
        }
    }

    @Test
    void persistsHeadlessExperimentConfigsAndResults(@TempDir Path tempDir) {
        Path dbFile = tempDir.resolve("experiments.db");

        SimulationConfig base = new SimulationConfig();
        base.setWorldWidth(20);
        base.setWorldHeight(20);
        base.setInitialPopulation(10);
        base.setMaxPopulation(60);
        base.setAnalyticsSampleInterval(2);

        ExperimentConfig expCfg = new ExperimentConfig(
                "Persisted Sweep",
                "Verifies full experiment storage",
                10,
                base
        ).withSeedRange(500L, 2)
                .withMutation(0.15, 0.08);

        ExperimentSummary summary = new ExperimentRunner().runExperiment(expCfg);

        try (DatabaseManager db = new DatabaseManager(dbFile)) {
            EmergenceRepository repo = new EmergenceRepository(db);
            repo.saveExperimentSummary(summary);

            Optional<PersistedExperimentConfigRecord> loadedExp = repo.findExperimentConfig(expCfg.getExperimentId());
            assertTrue(loadedExp.isPresent());
            assertEquals("Persisted Sweep", loadedExp.get().name());
            assertEquals(List.of(500L, 501L), loadedExp.get().seeds());
            assertEquals(0.15, loadedExp.get().baseConfig().getMutationRate(), 1e-12);

            List<PersistedExperimentResultRecord> results = repo.loadExperimentResults(expCfg.getExperimentId());
            assertEquals(2, results.size());
            assertEquals(500L, results.get(0).seed());
            assertEquals(501L, results.get(1).seed());

            // Linked session & metrics must also exist
            String firstSessionId = results.get(0).sessionId();
            assertTrue(repo.findSession(firstSessionId).isPresent());
            assertFalse(repo.loadSessionMetrics(firstSessionId).isEmpty());
            assertFalse(repo.loadPopulationStatistics(firstSessionId).isEmpty());
            assertFalse(repo.listSessions().isEmpty());
            assertFalse(repo.listExperimentConfigs().isEmpty());
        }
    }

    @Test
    void closedDatabaseThrowsPersistenceExceptionCleanly() {
        DatabaseManager db = DatabaseManager.inMemory();
        db.close();
        assertThrows(PersistenceException.class, db::getConnection);
    }
}
