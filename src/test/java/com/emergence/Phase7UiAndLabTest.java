package com.emergence;

import com.emergence.agent.Agent;
import com.emergence.agent.AgentTraits;
import com.emergence.analytics.ExperimentComparison;
import com.emergence.analytics.ExperimentConfig;
import com.emergence.core.SimulationConfig;
import com.emergence.core.SimulationState;
import com.emergence.game.GameMove;
import com.emergence.persistence.ConfigManager;
import com.emergence.persistence.DatabaseManager;
import com.emergence.persistence.PersistenceException;
import com.emergence.ui.AnalyticsDashboardPane;
import com.emergence.ui.DatabaseHistoryPane;
import com.emergence.ui.EmergenceApp;
import com.emergence.ui.ExperimentLabPane;
import com.emergence.world.Position;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.LineChart;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Automated JavaFX integration tests for Phase 7:
 * Dashboard integration, Experiment Lab background execution & cancellation,
 * Database History UI, Configuration application, and full Simulation lifecycle.
 */
class Phase7UiAndLabTest {

    @BeforeAll
    static void initJavaFx() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS), "JavaFX toolkit failed to start");
        Platform.setImplicitExit(false);
    }

    @AfterAll
    static void exitJavaFx() {
        Platform.setImplicitExit(false);
    }

    @Test
    void fullLaboratoryTabsLifecycleDashboardExperimentLabAndDatabaseHistory() throws Exception {
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        AtomicReference<EmergenceApp> appRef = new AtomicReference<>();
        CountDownLatch startLatch = new CountDownLatch(1);

        Platform.runLater(() -> {
            Stage stage = new Stage();
            EmergenceApp app = new EmergenceApp(DatabaseManager.inMemory());
            app.start(stage);
            stageRef.set(stage);
            appRef.set(app);
            startLatch.countDown();
        });
        assertTrue(startLatch.await(15, TimeUnit.SECONDS), "EmergenceApp failed to start");

        EmergenceApp app = appRef.get();
        Stage stage = stageRef.get();
        Scene scene = stage.getScene();
        assertNotNull(scene);

        TabPane mainTabs = app.getMainTabPane();
        assertNotNull(mainTabs);
        assertEquals(4, mainTabs.getTabs().size());

        // 1. Test Start, Pause, Resume, Step, Reset and custom config application
        Button stepBtn = findButton(scene.getRoot(), "Step");
        Button pauseBtn = findButton(scene.getRoot(), "Pause");
        Button resumeBtn = findButton(scene.getRoot(), "Resume");
        Button resetBtn = findButton(scene.getRoot(), "Reset");
        assertNotNull(stepBtn);
        assertNotNull(pauseBtn);
        assertNotNull(resumeBtn);
        assertNotNull(resetBtn);

        runOnFxAndWait(() -> {
            SimulationConfig fastCfg = new SimulationConfig();
            fastCfg.setWorldWidth(25);
            fastCfg.setWorldHeight(25);
            fastCfg.setInitialPopulation(12);
            fastCfg.setMaxPopulation(60);
            fastCfg.setRandomSeed(99L);
            fastCfg.setAnalyticsSampleInterval(1);
            app.applySimulationConfig(fastCfg);
        });
        assertEquals(25, app.getSimulation().getConfig().getWorldWidth());
        assertEquals(12, app.getSimulation().getContext().getLivingPopulationCount());

        runOnFxAndWait(stepBtn::fire);
        assertEquals(1L, app.getSimulation().getContext().getClock().getCurrentTick());

        runOnFxAndWait(resumeBtn::fire);
        Thread.sleep(350);
        runOnFxAndWait(pauseBtn::fire);
        assertEquals(SimulationState.PAUSED, app.getSimulation().getState());
        assertTrue(app.getSimulation().getContext().getClock().getCurrentTick() >= 1L);

        // 2. Verify Live Analytics Dashboard receives real simulation metrics and charts
        AnalyticsDashboardPane dashboard = app.getAnalyticsDashboardPane();
        assertNotNull(dashboard);
        runOnFxAndWait(() -> {
            mainTabs.getSelectionModel().select(1);
            dashboard.refresh(app.getSimulation(), true);
        });
        @SuppressWarnings("rawtypes")
        List<LineChart> lineCharts = findAll(dashboard, LineChart.class);
        @SuppressWarnings("rawtypes")
        List<BarChart> barCharts = findAll(dashboard, BarChart.class);
        assertEquals(8, lineCharts.size(), "Dashboard should display 8 time-series LineCharts");
        assertEquals(2, barCharts.size(), "Dashboard should display 2 distribution BarCharts");
        assertFalse(((LineChart<?, ?>) lineCharts.get(0)).getData().get(0).getData().isEmpty(),
                "Population chart should contain live data points");

        // 3. Verify Database & History tab saves current simulation session
        DatabaseHistoryPane historyPane = app.getDatabaseHistoryPane();
        runOnFxAndWait(() -> mainTabs.getSelectionModel().select(3));
        AtomicReference<String> savedSessionId = new AtomicReference<>();
        runOnFxAndWait(() -> savedSessionId.set(historyPane.saveCurrentSimulationSession()));
        assertNotNull(savedSessionId.get());
        assertEquals(1, historyPane.getSessionCount());

        // 4. Verify Experiment Lab background execution, batch comparison, and DB save
        ExperimentLabPane labPane = app.getExperimentLabPane();
        runOnFxAndWait(() -> mainTabs.getSelectionModel().select(2));

        SimulationConfig expBase = new SimulationConfig();
        expBase.setWorldWidth(20);
        expBase.setWorldHeight(20);
        expBase.setInitialPopulation(10);
        expBase.setMaxPopulation(50);
        ExperimentConfig expCfg = new ExperimentConfig("UI Lab Test", "Fast headless UI test", 8, expBase)
                .withSeedRange(10L, 2);

        AtomicReference<Task<ExperimentComparison>> taskRef = new AtomicReference<>();
        runOnFxAndWait(() -> {
            labPane.loadConfigIntoForm(expCfg);
            labPane.addCurrentConfigToBatch();
            taskRef.set(labPane.runBatchAsync());
        });

        Task<ExperimentComparison> runningTask = taskRef.get();
        assertNotNull(runningTask);
        ExperimentComparison comparison = runningTask.get(30, TimeUnit.SECONDS);
        assertEquals(1, comparison.experiments().size());
        assertEquals(2, comparison.experiments().get(0).runCount());

        // Allow FX callback to update comparison table and save to SQLite
        runOnFxAndWait(() -> {
            assertEquals(1, labPane.getComparisonResults().size());
            labPane.saveResultsToDatabase();
        });
        runOnFxAndWait(historyPane::refreshAll);
        assertEquals(1, historyPane.getExperimentConfigCount());

        // 5. Verify background experiment cancellation works cleanly
        SimulationConfig heavyBase = new SimulationConfig();
        heavyBase.setWorldWidth(60);
        heavyBase.setWorldHeight(60);
        heavyBase.setInitialPopulation(60);
        heavyBase.setMaxPopulation(200);
        ExperimentConfig longCfg = new ExperimentConfig("Cancel Target", "Long run", 5000, heavyBase)
                .withSeedRange(1L, 5);

        AtomicReference<Task<ExperimentComparison>> cancelTaskRef = new AtomicReference<>();
        runOnFxAndWait(() -> {
            labPane.loadConfigIntoForm(longCfg);
            cancelTaskRef.set(labPane.runCurrentExperimentAsync());
        });
        Thread.sleep(100);
        runOnFxAndWait(labPane::cancelRunningExperiment);
        Thread.sleep(150);
        assertTrue(cancelTaskRef.get().isCancelled() || !labPane.isExperimentRunning(),
                "Cancelled background experiment must stop promptly");

        // 6. Verify Reset resets simulation & dashboard safely
        runOnFxAndWait(() -> {
            mainTabs.getSelectionModel().select(0);
            resetBtn.fire();
        });
        assertEquals(0L, app.getSimulation().getContext().getClock().getCurrentTick());

        runOnFxAndWait(() -> {
            app.shutdown();
            stage.close();
        });
    }

    @Test
    void jsonConfigImportAppliedToAppAndDashboardHandlesZeroPopulation(@TempDir Path tempDir) throws Exception {
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        AtomicReference<EmergenceApp> appRef = new AtomicReference<>();
        CountDownLatch startLatch = new CountDownLatch(1);

        Platform.runLater(() -> {
            Stage stage = new Stage();
            EmergenceApp app = new EmergenceApp(DatabaseManager.inMemory());
            app.start(stage);
            stageRef.set(stage);
            appRef.set(app);
            startLatch.countDown();
        });
        assertTrue(startLatch.await(15, TimeUnit.SECONDS), "EmergenceApp failed to start");

        EmergenceApp app = appRef.get();
        Stage stage = stageRef.get();

        SimulationConfig emptyPopCfg = ConfigManager.createDefaultSimulationConfig();
        emptyPopCfg.setWorldWidth(15);
        emptyPopCfg.setWorldHeight(15);
        emptyPopCfg.setInitialPopulation(0);
        emptyPopCfg.setMaxPopulation(20);
        emptyPopCfg.setRandomSeed(123L);

        Path cfgFile = tempDir.resolve("zero-pop-config.json");
        ConfigManager.exportSimulationConfig(emptyPopCfg, cfgFile);
        SimulationConfig imported = ConfigManager.importSimulationConfig(cfgFile);

        runOnFxAndWait(() -> {
            app.applySimulationConfig(imported);
            app.getSimulation().stepTick();
            app.getMainTabPane().getSelectionModel().select(1);
            app.getAnalyticsDashboardPane().refresh(app.getSimulation(), true);
        });

        assertEquals(0, app.getSimulation().getContext().getLivingPopulationCount());
        assertEquals(15, app.getSimulation().getConfig().getWorldWidth());
        assertThrows(PersistenceException.class,
                () -> ConfigManager.fromSimulationConfigJson("{\"worldWidth\": -5}"));

        runOnFxAndWait(() -> {
            app.shutdown();
            stage.close();
        });
    }

    @Test
    void hoverModeDisplaysFullDetailsForAgentsAndRelationships() throws Exception {
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        AtomicReference<EmergenceApp> appRef = new AtomicReference<>();
        CountDownLatch startLatch = new CountDownLatch(1);

        Platform.runLater(() -> {
            Stage stage = new Stage();
            EmergenceApp app = new EmergenceApp(DatabaseManager.inMemory());
            app.start(stage);
            stageRef.set(stage);
            appRef.set(app);
            startLatch.countDown();
        });
        assertTrue(startLatch.await(15, TimeUnit.SECONDS), "EmergenceApp failed to start");

        EmergenceApp app = appRef.get();
        Stage stage = stageRef.get();

        SimulationConfig cfg = ConfigManager.createDefaultSimulationConfig();
        cfg.setWorldWidth(20);
        cfg.setWorldHeight(20);
        cfg.setInitialPopulation(0);
        cfg.setWaterFraction(0.0);
        cfg.setHazardFraction(0.0);
        cfg.setForestFraction(0.0);
        cfg.setMaxPopulation(10);

        runOnFxAndWait(() -> {
            app.applySimulationConfig(cfg);
            var ctx = app.getSimulation().getContext();
            AgentTraits traits = new AgentTraits(0.2, 0.8, 0.7, 0.5, 0.4, 0.6);
            Agent a1 = ctx.spawnAgent(new Position(2, 10), 75.0, 1, traits);
            Agent a2 = ctx.spawnAgent(new Position(16, 10), 65.0, 1, traits);
            assertNotNull(a1);
            assertNotNull(a2);
            app.getSimulation().getSocialNetwork().recordGameInteraction(a1, a2, GameMove.COOPERATE, 1L);
            app.getSimulation().getSocialNetwork().recordGameInteraction(a2, a1, GameMove.DEFECT, 1L);
            app.getSimulation().stepTick();
        });

        assertTrue(app.isHoverModeEnabled());
        Canvas canvas = app.getWorldCanvas();
        double cellSize = Math.max(1.0, Math.min(canvas.getWidth() / 20.0, canvas.getHeight() / 20.0));

        // 1. Hover over agent #1
        runOnFxAndWait(() -> {
            Agent a1 = app.getSimulation().getContext().getAgents().get(0);
            double ax = (a1.getPosition().x() + 0.5) * cellSize;
            double ay = (a1.getPosition().y() + 0.5) * cellSize;
            app.handleCanvasHover(ax, ay);
        });
        assertTrue(app.isHoverOverlayVisible(), "Hover overlay should appear over an agent");
        String agentText = app.getHoverOverlayText();
        assertTrue(agentText.contains("AGENT #"), "Should show agent header: " + agentText);
        assertTrue(agentText.contains("--- Traits ---"), "Should show traits");
        assertTrue(agentText.contains("--- Social & Memory ---"), "Should show social & memory stats");
        assertTrue(agentText.contains("--- Decision ---"), "Should show decision breakdown");

        // 2. Hover over the midpoint of the relationship edge between agent #1 and agent #2
        runOnFxAndWait(() -> {
            var agents = app.getSimulation().getContext().getAgents();
            Agent a1 = agents.get(0);
            Agent a2 = agents.get(1);
            double midX = ((a1.getPosition().x() + a2.getPosition().x()) * 0.5 + 0.5) * cellSize;
            double midY = ((a1.getPosition().y() + a2.getPosition().y()) * 0.5 + 0.5) * cellSize;
            app.handleCanvasHover(midX, midY);
        });
        assertTrue(app.isHoverOverlayVisible(), "Hover overlay should appear over a relationship link");
        String relText = app.getHoverOverlayText();
        assertTrue(relText.contains("RELATIONSHIP:"), "Should show relationship header: " + relText);
        assertTrue(relText.contains("Trust:"), "Should show trust metric");
        assertTrue(relText.contains("Strength:"), "Should show strength metric");
        assertTrue(relText.contains("Reverse Link"), "Should show reverse link info");

        // 3. Disable Hover Mode via UI checkbox and verify overlay disappears
        CheckBox hoverCheck = findCheckBox(stage.getScene().getRoot(), "Hover Mode");
        assertNotNull(hoverCheck, "Hover Mode checkbox should exist in toolbar");
        runOnFxAndWait(hoverCheck::fire);
        assertFalse(app.isHoverModeEnabled(), "Clicking Hover Mode checkbox should disable hover mode");
        assertFalse(app.isHoverOverlayVisible(), "Hover overlay must hide when Hover Mode is disabled");

        runOnFxAndWait(() -> {
            app.shutdown();
            stage.close();
        });
    }

    private static CheckBox findCheckBox(Parent root, String text) {
        for (Node n : collectAll(root)) {
            if (n instanceof CheckBox cb && text.equals(cb.getText())) {
                return cb;
            }
        }
        return null;
    }

    private static void runOnFxAndWait(Runnable action) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> err = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                err.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(15, TimeUnit.SECONDS), "FX action timed out");
        if (err.get() != null) {
            throw new AssertionError("FX thread threw exception", err.get());
        }
    }

    private static Button findButton(Parent root, String text) {
        for (Node n : collectAll(root)) {
            if (n instanceof Button b && text.equals(b.getText())) {
                return b;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Node> List<T> findAll(Parent root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Node n : collectAll(root)) {
            if (type.isInstance(n)) {
                found.add((T) n);
            }
        }
        return found;
    }

    private static List<Node> collectAll(Parent root) {
        List<Node> list = new ArrayList<>();
        for (Node child : root.getChildrenUnmodifiable()) {
            list.add(child);
            if (child instanceof Parent p) {
                list.addAll(collectAll(p));
            }
        }
        return list;
    }
}
