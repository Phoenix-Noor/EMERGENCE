package com.emergence.ui;

import com.emergence.agent.Agent;
import com.emergence.agent.AgentTraits;
import com.emergence.analytics.ExperimentPresets;
import com.emergence.core.Simulation;
import com.emergence.core.SimulationConfig;
import com.emergence.core.SimulationEvent;
import com.emergence.core.SimulationState;
import com.emergence.decision.DecisionEngine;
import com.emergence.decision.DecisionRecord;
import com.emergence.decision.UtilityBreakdown;
import com.emergence.game.InteractionOutcome;
import com.emergence.game.StrategyType;
import com.emergence.persistence.ConfigManager;
import com.emergence.persistence.DatabaseManager;
import com.emergence.persistence.EmergenceRepository;
import com.emergence.social.Relationship;
import com.emergence.swarm.AgentGroup;
import com.emergence.world.Cell;
import com.emergence.world.Position;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Slider;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.net.URL;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Main JavaFX desktop application entry point for EMERGENCE — Scientific Multi-Agent Laboratory.
 */
public class EmergenceApp extends Application {

    private static final Logger LOG = LoggerFactory.getLogger(EmergenceApp.class);
    private static final String TRAIT_ASSIGNED = "Trait-Assigned";

    private Simulation simulation;
    private WorldRenderer renderer;
    private Canvas worldCanvas;

    private ScheduledExecutorService executor;
    private ScheduledFuture<?> tickTask;
    private final Object simLock = new Object();

    private DatabaseManager databaseManager;
    private EmergenceRepository repository;

    private Long selectedAgentId;
    private boolean hoverModeEnabled = true;
    private Long hoveredAgentId;
    private WorldRenderer.RelationshipHit hoveredRelationship;
    private double lastHoverMouseX = -1.0;
    private double lastHoverMouseY = -1.0;
    private double lastDragX;
    private double lastDragY;

    private StackPane worldContainer;
    private VBox hoverOverlayCard;
    private Label hoverTitleLabel;
    private Label hoverBodyLabel;

    // Main Tabs & Panels
    private TabPane mainTabPane;
    private Tab analyticsTab;
    private AnalyticsDashboardPane analyticsDashboardPane;
    private ExperimentLabPane experimentLabPane;
    private DatabaseHistoryPane databaseHistoryPane;

    // Toolbar controls
    private TextField seedField;
    private Slider speedSlider;
    private Label speedValue;

    // Parameter form controls
    private TextField paramWidthField;
    private TextField paramHeightField;
    private TextField paramInitPopField;
    private TextField paramMaxPopField;
    private TextField paramFoodDensityField;
    private TextField paramRegenRateField;
    private TextField paramMaxResourceField;
    private TextField paramMutRateField;
    private TextField paramMutStrengthField;
    private CheckBox paramEvolutionCheck;
    private CheckBox paramSwarmCheck;
    private CheckBox paramShareCheck;
    private CheckBox paramGameCheck;
    private ComboBox<String> paramStrategyCombo;
    private ComboBox<ExperimentPresets.Preset> paramPresetCombo;

    // Status labels & inspector
    private Label tickLabel;
    private Label popLabel;
    private Label resourceLabel;
    private Label birthsDeathsLabel;
    private Label gameMetricsLabel;
    private Label swarmMetricsLabel;
    private Label socialMetricsLabel;
    private Label evolutionMetricsLabel;
    private Label stateLabel;
    private Label inspectorLabel;
    private ListView<String> eventListView;

    public EmergenceApp() {
    }

    public EmergenceApp(DatabaseManager customDatabaseManager) {
        this.databaseManager = customDatabaseManager;
    }

    @Override
    public void start(Stage stage) {
        initPersistence();

        SimulationConfig config = ConfigManager.createDefaultSimulationConfig();
        simulation = new Simulation(config, new DecisionEngine());
        renderer = new WorldRenderer();
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "emergence-sim-thread");
            t.setDaemon(true);
            return t;
        });

        analyticsDashboardPane = new AnalyticsDashboardPane();
        databaseHistoryPane = new DatabaseHistoryPane(repository, () -> simulation, simLock);
        experimentLabPane = new ExperimentLabPane(repository, () -> {
            if (databaseHistoryPane != null) {
                databaseHistoryPane.refreshAll();
            }
        });

        BorderPane simulationLabPane = new BorderPane();
        simulationLabPane.setTop(buildToolbar(stage));
        simulationLabPane.setCenter(buildSimulationCenter());
        simulationLabPane.setBottom(buildStatusBar());

        Tab simTab = new Tab("Simulation World", simulationLabPane);
        simTab.setClosable(false);

        analyticsTab = new Tab("Live Analytics Dashboard", analyticsDashboardPane);
        analyticsTab.setClosable(false);

        Tab expTab = new Tab("Experiment Lab", experimentLabPane);
        expTab.setClosable(false);

        Tab dbTab = new Tab("Database & History", databaseHistoryPane);
        dbTab.setClosable(false);

        mainTabPane = new TabPane(simTab, analyticsTab, expTab, dbTab);
        mainTabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (newTab == analyticsTab) {
                synchronized (simLock) {
                    analyticsDashboardPane.refresh(simulation, true);
                }
            } else if (newTab == dbTab) {
                databaseHistoryPane.refreshAll();
            }
        });

        Scene scene = new Scene(mainTabPane, 1380, 860);
        URL cssUrl = getClass().getResource("/styles/emergence-dark.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        stage.setTitle("EMERGENCE — Multi-Agent Artificial Life Laboratory");
        stage.setMinWidth(980);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> shutdown());
        stage.show();

        syncParameterFormFromConfig(config);
        refreshUI(true);
    }

    private void initPersistence() {
        if (databaseManager != null) {
            repository = new EmergenceRepository(databaseManager);
            return;
        }
        try {
            Path dbPath = Path.of("emergence-lab.db");
            databaseManager = new DatabaseManager(dbPath);
            repository = new EmergenceRepository(databaseManager);
        } catch (Exception ex) {
            LOG.warn("Could not open file-based SQLite DB, falling back to in-memory DB: {}", ex.getMessage());
            databaseManager = DatabaseManager.inMemory();
            repository = new EmergenceRepository(databaseManager);
        }
    }

    private VBox buildToolbar(Stage stage) {
        Button startBtn = UiHelpers.styledButton("Start", "#1f6feb", "Start continuous simulation ticks");
        Button pauseBtn = UiHelpers.styledButton("Pause", "#9e6a03", "Pause simulation execution");
        Button resumeBtn = UiHelpers.styledButton("Resume", "#0969da", "Resume paused simulation");
        Button stepBtn = UiHelpers.styledButton("Step", "#2ea043", "Advance simulation by exactly one discrete tick");
        Button resetBtn = UiHelpers.styledButton("Reset", "#da3633", "Reinitialize world and reset session metrics");

        startBtn.setOnAction(e -> startLoop());
        pauseBtn.setOnAction(e -> pauseLoop());
        resumeBtn.setOnAction(e -> resumeLoop());
        stepBtn.setOnAction(e -> {
            pauseLoop();
            synchronized (simLock) {
                simulation.stepTick();
            }
            refreshUI(true);
        });
        resetBtn.setOnAction(e -> {
            pauseLoop();
            synchronized (simLock) {
                simulation.reset();
                selectedAgentId = null;
            }
            clearHoverState();
            renderer.resetView();
            refreshUI(true);
        });

        Label speedTitle = UiHelpers.styledLabel("Speed (TPS):");
        speedSlider = new Slider(1, 30, simulation.getConfig().getTicksPerSecond());
        speedSlider.setPrefWidth(120);
        UiHelpers.attachTooltip(speedSlider, "Simulation target speed in ticks per second (1 - 30)");
        speedValue = UiHelpers.styledLabel(String.valueOf((int) speedSlider.getValue()));
        speedSlider.valueProperty().addListener((obs, oldV, newV) -> {
            int tps = Math.max(1, newV.intValue());
            speedValue.setText(String.valueOf(tps));
            synchronized (simLock) {
                simulation.getConfig().setTicksPerSecond(tps);
            }
            if (tickTask != null && !tickTask.isCancelled()) {
                startLoop();
            }
        });

        Label seedTitle = UiHelpers.styledLabel("Seed:");
        seedField = UiHelpers.darkField(String.valueOf(simulation.getConfig().getRandomSeed()), 76,
                "Deterministic RNG seed controlling terrain, spawns, and evolution");
        Button applySeedBtn = UiHelpers.styledButton("Apply", "#30363d", "Apply seed and reset world");
        applySeedBtn.setOnAction(e -> applySeedFromField());

        Button saveSessionBtn = UiHelpers.styledButton("Save Session", "#8957e5", "Save current simulation session and metrics to SQLite");
        saveSessionBtn.setOnAction(e -> {
            String sid = databaseHistoryPane.saveCurrentSimulationSession();
            if (sid != null) {
                LOG.info("Saved simulation session {} to SQLite", sid);
            }
        });

        Button exportJsonBtn = UiHelpers.styledButton("Export JSON", "#30363d", "Export current simulation configuration to JSON");
        exportJsonBtn.setOnAction(e -> handleExportConfig(stage));
        Button importJsonBtn = UiHelpers.styledButton("Import JSON", "#30363d", "Import simulation configuration from JSON and reset world");
        importJsonBtn.setOnAction(e -> handleImportConfig(stage));

        HBox row1 = new HBox(8,
                startBtn, pauseBtn, resumeBtn, stepBtn, resetBtn,
                new Separator(),
                speedTitle, speedSlider, speedValue,
                new Separator(),
                seedTitle, seedField, applySeedBtn,
                new Separator(),
                saveSessionBtn, exportJsonBtn, importJsonBtn
        );
        row1.setAlignment(Pos.CENTER_LEFT);

        CheckBox terrainLayer = UiHelpers.layerCheck("Terrain", true, "Show grassland, forest, water, and hazard terrain", v -> { renderer.setShowTerrain(v); renderCanvas(); });
        CheckBox resourceLayer = UiHelpers.layerCheck("Resources", true, "Show renewable food cells", v -> { renderer.setShowResources(v); renderCanvas(); });
        CheckBox groupLayer = UiHelpers.layerCheck("Groups", true, "Show emergent swarm groups and centroids", v -> { renderer.setShowGroups(v); renderCanvas(); });
        CheckBox socialLayer = UiHelpers.layerCheck("Social", true, "Show directed trust links (green=high, red=low)", v -> { renderer.setShowSocial(v); renderCanvas(); });
        CheckBox agentLayer = UiHelpers.layerCheck("Agents", true, "Show autonomous agents", v -> { renderer.setShowAgents(v); renderCanvas(); });
        CheckBox strategyColorLayer = UiHelpers.layerCheck("Strategy Colors", true, "Color agents by Prisoner's Dilemma strategy (unchecked = energy gradient)", v -> { renderer.setColorByStrategy(v); renderCanvas(); });
        CheckBox hoverModeLayer = UiHelpers.layerCheck("Hover Mode", true, "Show full details overlay when hovering over an agent or social relationship", this::setHoverModeEnabled);
        Button resetViewBtn = UiHelpers.styledButton("Reset Zoom", "#30363d", "Reset canvas pan and zoom");
        resetViewBtn.setOnAction(e -> { renderer.resetView(); renderCanvas(); });

        HBox row2 = new HBox(12,
                UiHelpers.sectionHeader("LAYERS:"),
                terrainLayer, resourceLayer, groupLayer, socialLayer, agentLayer, strategyColorLayer,
                new Separator(),
                hoverModeLayer,
                new Separator(),
                resetViewBtn
        );
        row2.setAlignment(Pos.CENTER_LEFT);

        VBox toolbar = new VBox(6, row1, row2);
        toolbar.getStyleClass().add("toolbar-bar");
        toolbar.setPadding(new Insets(8, 12, 8, 12));
        return toolbar;
    }

    private SplitPane buildSimulationCenter() {
        BorderPane worldArea = new BorderPane();
        worldArea.setCenter(buildWorldPane());
        worldArea.setBottom(buildLegendBar());

        SplitPane split = new SplitPane(worldArea, buildRightSidebar());
        split.setDividerPositions(0.73);
        return split;
    }

    private StackPane buildWorldPane() {
        worldContainer = new StackPane();
        worldContainer.setStyle("-fx-background-color: #0d1117;");
        worldCanvas = new Canvas(800, 640);

        hoverTitleLabel = new Label();
        hoverTitleLabel.setStyle("-fx-text-fill: #58a6ff; -fx-font-weight: bold; -fx-font-size: 12px;");
        hoverBodyLabel = new Label();
        hoverBodyLabel.setWrapText(false);
        hoverBodyLabel.setStyle("-fx-text-fill: #e6edf3; -fx-font-size: 11px; -fx-font-family: 'Consolas', monospace;");

        hoverOverlayCard = new VBox(5, hoverTitleLabel, hoverBodyLabel);
        hoverOverlayCard.setPadding(new Insets(9, 11, 9, 11));
        hoverOverlayCard.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        hoverOverlayCard.setMouseTransparent(true);
        hoverOverlayCard.setVisible(false);
        hoverOverlayCard.setStyle(
                "-fx-background-color: rgba(22, 27, 34, 0.95);"
                        + " -fx-border-color: #58a6ff;"
                        + " -fx-border-width: 1;"
                        + " -fx-border-radius: 6;"
                        + " -fx-background-radius: 6;"
                        + " -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.65), 12, 0.2, 0, 4);"
        );
        StackPane.setAlignment(hoverOverlayCard, Pos.TOP_LEFT);

        worldContainer.widthProperty().addListener((obs, o, n) -> {
            worldCanvas.setWidth(Math.max(100, n.doubleValue()));
            renderCanvas();
        });
        worldContainer.heightProperty().addListener((obs, o, n) -> {
            worldCanvas.setHeight(Math.max(100, n.doubleValue()));
            renderCanvas();
        });

        worldCanvas.setOnScroll(e -> {
            double factor = e.getDeltaY() > 0 ? 1.15 : 0.87;
            renderer.adjustZoom(factor, e.getX(), e.getY());
            if (hoverModeEnabled) {
                handleCanvasHover(e.getX(), e.getY());
            } else {
                renderCanvas();
            }
        });

        worldCanvas.setOnMousePressed(e -> {
            lastDragX = e.getX();
            lastDragY = e.getY();
        });

        worldCanvas.setOnMouseDragged(e -> {
            renderer.pan(e.getX() - lastDragX, e.getY() - lastDragY);
            lastDragX = e.getX();
            lastDragY = e.getY();
            clearHoverState();
            renderCanvas();
        });

        worldCanvas.setOnMouseMoved(e -> handleCanvasHover(e.getX(), e.getY()));
        worldCanvas.setOnMouseExited(e -> {
            clearHoverState();
            renderCanvas();
        });

        worldCanvas.setOnMouseClicked(e -> {
            if (e.isStillSincePress()) {
                synchronized (simLock) {
                    Agent hitAgent = renderer.findAgentAtScreen(e.getX(), e.getY(), worldCanvas, simulation.getContext());
                    if (hitAgent != null) {
                        selectedAgentId = hitAgent.getId();
                    } else {
                        Position gridPos = renderer.screenToGrid(e.getX(), e.getY(), worldCanvas, simulation.getContext().getWorld());
                        if (gridPos != null) {
                            selectedAgentId = simulation.getContext().getAgents().stream()
                                    .filter(Agent::isAlive)
                                    .filter(a -> a.getPosition().equals(gridPos))
                                    .min(Comparator.comparingLong(Agent::getId))
                                    .map(Agent::getId)
                                    .orElse(null);
                        }
                    }
                }
                refreshUI(false);
            }
        });

        worldContainer.getChildren().addAll(worldCanvas, hoverOverlayCard);
        return worldContainer;
    }

    private FlowPane buildLegendBar() {
        FlowPane legend = new FlowPane(12, 4);
        legend.setPadding(new Insets(5, 10, 5, 10));
        legend.setStyle("-fx-background-color: #161b22; -fx-border-color: #30363d; -fx-border-width: 1 0 0 0;");
        legend.getChildren().add(UiHelpers.sectionHeader("LEGEND:"));
        for (StrategyType st : StrategyType.values()) {
            Circle dot = new Circle(4.5, WorldRenderer.colorForStrategy(st));
            Label lbl = new Label(st.getDisplayName());
            lbl.setStyle("-fx-font-size: 10px; -fx-text-fill: #8b949e;");
            HBox item = new HBox(4, dot, lbl);
            item.setAlignment(Pos.CENTER_LEFT);
            legend.getChildren().add(item);
        }
        Label hint = new Label("| Scroll=Zoom  Drag=Pan  Hover=Inspect Agent/Link  Click=Pin Agent");
        hint.setStyle("-fx-font-size: 10px; -fx-text-fill: #6e7681;");
        legend.getChildren().add(hint);
        return legend;
    }

    private TabPane buildRightSidebar() {
        inspectorLabel = new Label("Click an agent on the grid to inspect its state and traits.");
        inspectorLabel.setWrapText(true);
        inspectorLabel.setStyle("-fx-text-fill: #e6edf3; -fx-font-size: 12px; -fx-font-family: 'Consolas', monospace;");

        eventListView = new ListView<>();
        eventListView.setStyle("-fx-control-inner-background: #0d1117; -fx-text-fill: #c9d1d9; -fx-font-size: 11px;");
        VBox.setVgrow(eventListView, Priority.ALWAYS);

        VBox inspectorPanel = new VBox(8,
                UiHelpers.sectionHeader("AGENT INSPECTOR"),
                inspectorLabel,
                new Separator(),
                UiHelpers.sectionHeader("RECENT EVENTS"),
                eventListView
        );
        inspectorPanel.setPadding(new Insets(10));
        inspectorPanel.setStyle("-fx-background-color: #161b22;");

        Tab inspectorTab = new Tab("Inspector & Events", inspectorPanel);
        inspectorTab.setClosable(false);

        Tab paramsTab = new Tab("Parameters & Presets", buildParametersPanel());
        paramsTab.setClosable(false);

        TabPane sidebarTabs = new TabPane(inspectorTab, paramsTab);
        sidebarTabs.setMinWidth(310);
        sidebarTabs.setPrefWidth(360);
        return sidebarTabs;
    }

    private ScrollPane buildParametersPanel() {
        paramPresetCombo = new ComboBox<>();
        paramPresetCombo.getItems().setAll(ExperimentPresets.all());
        paramPresetCombo.getSelectionModel().selectFirst();
        Button loadPresetBtn = UiHelpers.styledButton("Load", "#30363d", "Load preset parameters into simulation config form");
        loadPresetBtn.setOnAction(e -> {
            ExperimentPresets.Preset p = paramPresetCombo.getValue();
            if (p != null) {
                syncParameterFormFromConfig(p.copyConfig().getBaseConfig());
            }
        });

        paramWidthField = UiHelpers.darkField("100", 70, "World grid width (> 0)");
        paramHeightField = UiHelpers.darkField("100", 70, "World grid height (> 0)");
        paramInitPopField = UiHelpers.darkField("100", 70, "Initial living agents");
        paramMaxPopField = UiHelpers.darkField("400", 70, "Maximum population cap");
        paramFoodDensityField = UiHelpers.darkField("0.18", 70, "Initial food cell fraction [0.0 - 1.0]");
        paramRegenRateField = UiHelpers.darkField("0.35", 70, "Per-tick food regeneration rate (>= 0)");
        paramMaxResourceField = UiHelpers.darkField("25.0", 70, "Maximum food per cell (> 0)");
        paramMutRateField = UiHelpers.darkField("0.25", 70, "Genetic trait mutation probability [0.0 - 1.0]");
        paramMutStrengthField = UiHelpers.darkField("0.10", 70, "Maximum mutation delta (>= 0)");

        paramEvolutionCheck = new CheckBox("Evolution & Inheritance");
        paramSwarmCheck = new CheckBox("Swarm Flocking");
        paramShareCheck = new CheckBox("Swarm Resource Sharing");
        paramGameCheck = new CheckBox("Game Theory Interactions");

        paramStrategyCombo = new ComboBox<>();
        paramStrategyCombo.getItems().add(TRAIT_ASSIGNED);
        for (StrategyType st : StrategyType.values()) {
            paramStrategyCombo.getItems().add(st.name());
        }
        paramStrategyCombo.getSelectionModel().selectFirst();

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(7);
        int r = 0;
        grid.add(UiHelpers.styledLabel("Preset:"), 0, r);
        grid.add(new HBox(6, paramPresetCombo, loadPresetBtn), 1, r++);
        grid.add(UiHelpers.styledLabel("Width x Height:"), 0, r);
        grid.add(new HBox(6, paramWidthField, UiHelpers.styledLabel("x"), paramHeightField), 1, r++);
        grid.add(UiHelpers.styledLabel("Pop (Init / Max):"), 0, r);
        grid.add(new HBox(6, paramInitPopField, UiHelpers.styledLabel("/"), paramMaxPopField), 1, r++);
        grid.add(UiHelpers.styledLabel("Food Density:"), 0, r);
        grid.add(paramFoodDensityField, 1, r++);
        grid.add(UiHelpers.styledLabel("Regen / Max Cell:"), 0, r);
        grid.add(new HBox(6, paramRegenRateField, UiHelpers.styledLabel("/"), paramMaxResourceField), 1, r++);
        grid.add(UiHelpers.styledLabel("Mutation (R / S):"), 0, r);
        grid.add(new HBox(6, paramMutRateField, UiHelpers.styledLabel("/"), paramMutStrengthField), 1, r++);
        grid.add(UiHelpers.styledLabel("Initial Strategy:"), 0, r);
        grid.add(paramStrategyCombo, 1, r);

        Button applyBtn = UiHelpers.styledButton("Apply & Reset World", "#2ea043", "Validate parameters and restart simulation with updated config");
        applyBtn.setOnAction(e -> applyParametersFromForm());

        Button defaultsBtn = UiHelpers.styledButton("Restore Defaults", "#30363d", "Reset parameters back to default EMERGENCE values");
        defaultsBtn.setOnAction(e -> applySimulationConfig(ConfigManager.createDefaultSimulationConfig()));

        VBox box = new VBox(10,
                UiHelpers.sectionHeader("SIMULATION PARAMETERS"),
                grid,
                paramEvolutionCheck,
                paramSwarmCheck,
                paramShareCheck,
                paramGameCheck,
                new HBox(8, applyBtn, defaultsBtn)
        );
        box.setPadding(new Insets(10));
        box.setStyle("-fx-background-color: #161b22;");

        ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        return scroll;
    }

    private FlowPane buildStatusBar() {
        tickLabel = UiHelpers.styledLabel("Tick: 0");
        popLabel = UiHelpers.styledLabel("Population: 0");
        resourceLabel = UiHelpers.styledLabel("Resources: 0.0");
        birthsDeathsLabel = UiHelpers.styledLabel("Births: 0 | Deaths: 0");
        gameMetricsLabel = UiHelpers.styledLabel("Coop: 0.0% | Avg Payoff: 0.00");
        swarmMetricsLabel = UiHelpers.styledLabel("Groups: 0 | Avg Size: 0.0");
        socialMetricsLabel = UiHelpers.styledLabel("Edges: 0 | Trust: 0.50");
        evolutionMetricsLabel = UiHelpers.styledLabel("MaxGen: 1 | Div: 0.000");
        stateLabel = UiHelpers.styledLabel("State: IDLE");

        FlowPane status = new FlowPane(16, 4,
                stateLabel, tickLabel, popLabel, resourceLabel,
                birthsDeathsLabel, gameMetricsLabel, swarmMetricsLabel,
                socialMetricsLabel, evolutionMetricsLabel
        );
        status.getStyleClass().add("status-bar");
        status.setPadding(new Insets(7, 12, 7, 12));
        return status;
    }

    private void applySeedFromField() {
        try {
            long newSeed = Long.parseLong(seedField.getText().trim());
            pauseLoop();
            synchronized (simLock) {
                simulation.getConfig().setRandomSeed(newSeed);
                simulation.reset();
                selectedAgentId = null;
            }
            refreshUI(true);
        } catch (NumberFormatException ex) {
            seedField.setText(String.valueOf(simulation.getConfig().getRandomSeed()));
            UiHelpers.showError("Invalid Seed", "Seed must be a valid 64-bit integer.");
        }
    }

    private void applyParametersFromForm() {
        try {
            SimulationConfig updated = simulation.getConfig().copy();
            updated.setWorldWidth(Integer.parseInt(paramWidthField.getText().trim()));
            updated.setWorldHeight(Integer.parseInt(paramHeightField.getText().trim()));
            updated.setInitialPopulation(Integer.parseInt(paramInitPopField.getText().trim()));
            updated.setMaxPopulation(Integer.parseInt(paramMaxPopField.getText().trim()));
            updated.setInitialFoodCellDensity(Double.parseDouble(paramFoodDensityField.getText().trim()));
            updated.setResourceRegenerationRate(Double.parseDouble(paramRegenRateField.getText().trim()));
            updated.setMaxCellResource(Double.parseDouble(paramMaxResourceField.getText().trim()));
            updated.setMutationRate(Double.parseDouble(paramMutRateField.getText().trim()));
            updated.setMutationStrength(Double.parseDouble(paramMutStrengthField.getText().trim()));
            updated.setEvolutionEnabled(paramEvolutionCheck.isSelected());
            updated.setSwarmEnabled(paramSwarmCheck.isSelected());
            updated.setSwarmResourceSharingEnabled(paramShareCheck.isSelected());
            updated.setGameTheoryEnabled(paramGameCheck.isSelected());

            String strat = paramStrategyCombo.getValue();
            updated.setInitialStrategyOverride(
                    (strat == null || TRAIT_ASSIGNED.equals(strat)) ? null : StrategyType.valueOf(strat)
            );
            updated.validate();
            applySimulationConfig(updated);
        } catch (IllegalArgumentException ex) {
            UiHelpers.showError("Invalid Parameter", ex.getMessage());
        }
    }

    public void applySimulationConfig(SimulationConfig newConfig) {
        newConfig.validate();
        pauseLoop();
        synchronized (simLock) {
            simulation = new Simulation(newConfig.copy(), new DecisionEngine());
            selectedAgentId = null;
        }
        clearHoverState();
        syncParameterFormFromConfig(newConfig);
        renderer.resetView();
        refreshUI(true);
    }

    private void syncParameterFormFromConfig(SimulationConfig cfg) {
        if (seedField != null) {
            seedField.setText(String.valueOf(cfg.getRandomSeed()));
        }
        if (speedSlider != null) {
            speedSlider.setValue(cfg.getTicksPerSecond());
            speedValue.setText(String.valueOf(cfg.getTicksPerSecond()));
        }
        if (paramWidthField == null) {
            return;
        }
        paramWidthField.setText(String.valueOf(cfg.getWorldWidth()));
        paramHeightField.setText(String.valueOf(cfg.getWorldHeight()));
        paramInitPopField.setText(String.valueOf(cfg.getInitialPopulation()));
        paramMaxPopField.setText(String.valueOf(cfg.getMaxPopulation()));
        paramFoodDensityField.setText(String.format(Locale.US, "%.2f", cfg.getInitialFoodCellDensity()));
        paramRegenRateField.setText(String.format(Locale.US, "%.2f", cfg.getResourceRegenerationRate()));
        paramMaxResourceField.setText(String.format(Locale.US, "%.1f", cfg.getMaxCellResource()));
        paramMutRateField.setText(String.format(Locale.US, "%.2f", cfg.getMutationRate()));
        paramMutStrengthField.setText(String.format(Locale.US, "%.2f", cfg.getMutationStrength()));
        paramEvolutionCheck.setSelected(cfg.isEvolutionEnabled());
        paramSwarmCheck.setSelected(cfg.isSwarmEnabled());
        paramShareCheck.setSelected(cfg.isSwarmResourceSharingEnabled());
        paramGameCheck.setSelected(cfg.isGameTheoryEnabled());
        paramStrategyCombo.setValue(cfg.getInitialStrategyOverride() != null
                ? cfg.getInitialStrategyOverride().name()
                : TRAIT_ASSIGNED);
    }

    private void handleExportConfig(Stage stage) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Simulation Configuration (JSON)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON Files", "*.json"));
        chooser.setInitialFileName("emergence-config.json");
        File file = chooser.showSaveDialog(stage);
        if (file == null) return;
        try {
            SimulationConfig snapshot;
            synchronized (simLock) {
                snapshot = simulation.getConfig().copy();
            }
            ConfigManager.exportSimulationConfig(snapshot, file.toPath());
            UiHelpers.showInfo("Configuration Exported", "Saved configuration to:\n" + file.getAbsolutePath());
        } catch (Exception ex) {
            UiHelpers.showError("Export Failed", ex.getMessage());
        }
    }

    private void handleImportConfig(Stage stage) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import Simulation Configuration (JSON)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON Files", "*.json"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) return;
        try {
            SimulationConfig imported = ConfigManager.importSimulationConfig(file.toPath());
            applySimulationConfig(imported);
            UiHelpers.showInfo("Configuration Imported", "Applied configuration from:\n" + file.getName());
        } catch (Exception ex) {
            UiHelpers.showError("Invalid Configuration File", ex.getMessage());
        }
    }

    private void startLoop() {
        scheduleTickLoop(false);
    }

    private void resumeLoop() {
        scheduleTickLoop(true);
    }

    private void scheduleTickLoop(boolean resumeOnly) {
        if (tickTask != null && !tickTask.isCancelled()) {
            tickTask.cancel(false);
        }
        synchronized (simLock) {
            if (resumeOnly) {
                simulation.resume();
                if (simulation.getState() == SimulationState.IDLE) {
                    simulation.start();
                }
            } else {
                simulation.start();
            }
        }
        long periodMs = Math.max(10L, 1000L / simulation.getConfig().getTicksPerSecond());
        tickTask = executor.scheduleAtFixedRate(() -> {
            synchronized (simLock) {
                if (simulation.getState() == SimulationState.RUNNING) {
                    simulation.stepTick();
                }
            }
            Platform.runLater(() -> refreshUI(false));
        }, 0, periodMs, TimeUnit.MILLISECONDS);
    }

    private void pauseLoop() {
        if (tickTask != null) {
            tickTask.cancel(false);
        }
        synchronized (simLock) {
            simulation.pause();
        }
        refreshUI(false);
    }

    private void refreshUI(boolean forceDashboardRefresh) {
        renderCanvas();
        synchronized (simLock) {
            var ctx = simulation.getContext();
            stateLabel.setText("State: " + simulation.getState());
            tickLabel.setText("Tick: " + ctx.getClock().getCurrentTick());
            popLabel.setText("Population: " + ctx.getLivingPopulationCount());
            resourceLabel.setText(String.format(Locale.US, "Resources: %.1f", ctx.getWorld().getTotalResources()));
            birthsDeathsLabel.setText("Births: " + ctx.getTotalBirths() + " | Deaths: " + ctx.getTotalDeaths());

            var gameEngine = simulation.getGameTheoryEngine();
            gameMetricsLabel.setText(String.format(Locale.US, "Coop: %.1f%% | Avg Payoff: %.2f",
                    gameEngine.getCooperationFrequency() * 100.0,
                    gameEngine.getAveragePayoff()));
            var gm = simulation.getGroupManager();
            swarmMetricsLabel.setText(String.format(Locale.US, "Groups: %d | Avg Size: %.1f",
                    gm.getGroupCount(), gm.getAverageGroupSize()));
            var sn = simulation.getSocialNetwork();
            socialMetricsLabel.setText(String.format(Locale.US, "Edges: %d | Trust: %.2f",
                    sn.getTotalEdgeCount(), sn.getAverageTrust()));
            var ev = simulation.getEvolutionEngine();
            evolutionMetricsLabel.setText(String.format(Locale.US, "MaxGen: %d | Div: %.3f",
                    ev.getMaxGeneration(), ev.getTraitDiversity()));

            updateInspector(ctx, sn);
            if (hoverModeEnabled && lastHoverMouseX >= 0 && lastHoverMouseY >= 0) {
                updateHoverAt(lastHoverMouseX, lastHoverMouseY, ctx, sn);
            }

            List<SimulationEvent> events = ctx.getEventBus().getRecentEvents();
            int startIdx = Math.max(0, events.size() - 25);
            eventListView.getItems().setAll(
                    events.subList(startIdx, events.size()).stream()
                            .map(e -> String.format("[T%d] %s: %s", e.tick(), e.category(), e.message()))
                            .toList()
            );

            if (mainTabPane != null && (forceDashboardRefresh || mainTabPane.getSelectionModel().getSelectedItem() == analyticsTab)) {
                analyticsDashboardPane.refresh(simulation, forceDashboardRefresh);
            }
        }
    }

    private void updateInspector(com.emergence.core.SimulationContext ctx, com.emergence.social.SocialNetwork sn) {
        if (selectedAgentId == null) {
            inspectorLabel.setText("Click an agent on the grid to inspect its state and traits.");
            return;
        }
        Agent selected = ctx.getAgents().stream()
                .filter(a -> a.getId() == selectedAgentId)
                .findFirst()
                .orElse(null);
        if (selected == null) {
            inspectorLabel.setText("Selected agent #" + selectedAgentId + " is no longer active.");
            return;
        }
        inspectorLabel.setText(formatAgentDetails(selected, ctx, sn, false));
    }

    private String formatAgentDetails(
            Agent agent,
            com.emergence.core.SimulationContext ctx,
            com.emergence.social.SocialNetwork sn,
            boolean includeFullDetails
    ) {
        AgentTraits t = agent.getTraits();
        DecisionRecord dr = agent.getLastDecision();
        String decisionInfo;
        if (dr == null) {
            decisionInfo = "None";
        } else {
            StringBuilder dsb = new StringBuilder();
            dsb.append(String.format(Locale.US, "%s (U=%.2f)%nReason: %s",
                    dr.selectedAction(), dr.selectedUtility(), dr.reason()));
            UtilityBreakdown bd = dr.utilityBreakdown();
            if (bd != null) {
                dsb.append(String.format(Locale.US,
                        "%n--- Utility Breakdown ---%nSurv: %+.2f | Res: %+.2f%nSoc:  %+.2f | Risk: %+.2f%nMargin vs %s: ΔU=%.2f",
                        bd.survivalContribution(), bd.resourcesContribution(),
                        bd.socialContribution(), bd.riskContribution(),
                        bd.runnerUpAction(), bd.decisionMargin()));
            }
            decisionInfo = dsb.toString();
        }

        var outgoing = sn.getOutgoingRelationships(agent.getId());
        int connCount = outgoing.size();
        double rep = sn.getReputation(agent.getId());

        String groupInfo = "None";
        if (agent.getGroupId() > 0) {
            AgentGroup group = simulation.getGroupManager().getGroup(agent.getGroupId());
            if (includeFullDetails && group != null) {
                groupInfo = String.format(Locale.US, "#%d (size=%d, cohesion=%.2f)",
                        group.getId(), group.size(), group.getCohesion());
            } else {
                groupInfo = "#" + agent.getGroupId();
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US,
                "ID: #%d (Gen %d | Parent #%d | Kids: %d)%nGroup: %s | Pos: (%d, %d)%n",
                agent.getId(), agent.getGeneration(), agent.getParentId(), agent.getOffspringCount(),
                groupInfo, agent.getPosition().x(), agent.getPosition().y()));

        if (includeFullDetails) {
            Cell cell = ctx.getWorld().getCell(agent.getPosition());
            sb.append(String.format(Locale.US,
                    "Cell: %s | Food: %.1f / %.1f%n",
                    cell.getTerrain(), cell.getResourceAmount(), cell.getMaxResource()));
        }

        sb.append(String.format(Locale.US,
                "State: %s | Signal: %s%nStrategy: %s%nAction: %s | Age: %d | Cooldown: %d%nEnergy: %.1f / %.1f%nHealth: %.1f / %.1f%n"
                        + "--- Traits ---%nAggression:  %.2f | Coop:  %.2f%nSociability: %.2f | Expl:  %.2f%nRisk Tol.:   %.2f | Trust: %.2f%n",
                agent.getState(), agent.isSignalActive() ? "ON" : "OFF",
                agent.getStrategyType().getDisplayName(),
                agent.getLastActionName(), agent.getAge(), agent.getReproductionCooldown(),
                agent.getEnergy(), agent.getMaxEnergy(),
                agent.getHealth(), agent.getMaxHealth(),
                t.aggression(), t.cooperation(),
                t.sociability(), t.exploration(),
                t.riskTolerance(), t.trustPropensity()));

        if (includeFullDetails) {
            int incomingCount = 0;
            for (Agent other : ctx.getAgents()) {
                if (other.isAlive() && other.getId() != agent.getId()
                        && sn.getRelationship(other.getId(), agent.getId()) != null) {
                    incomingCount++;
                }
            }
            double avgOutTrust = outgoing.isEmpty() ? 0.5 : outgoing.stream()
                    .mapToDouble(Relationship::getTrust).average().orElse(0.5);
            sb.append(String.format(Locale.US,
                    "--- Social & Memory ---%nReputation: %.2f | Out: %d (avgTrust=%.2f) | In: %d%n"
                            + "Msgs: %d | KnownFood: %d | KnownHazards: %d | Games: %d%n",
                    rep, connCount, avgOutTrust, incomingCount,
                    agent.getMemory().getMessagesReceived(),
                    agent.getMemory().getKnownResourceLocations().size(),
                    agent.getMemory().getKnownHazards().size(),
                    agent.getMemory().getAllInteractions().size()));
        } else {
            sb.append(String.format(Locale.US,
                    "--- Social ---%nReputation: %.2f | Links: %d | Msgs: %d%n",
                    rep, connCount, agent.getMemory().getMessagesReceived()));
        }

        sb.append(String.format(Locale.US, "--- Decision ---%n%s", decisionInfo));
        return sb.toString();
    }

    private String formatRelationshipDetails(
            WorldRenderer.RelationshipHit hit,
            com.emergence.core.SimulationContext ctx,
            com.emergence.social.SocialNetwork sn
    ) {
        Agent src = hit.source();
        Agent dst = hit.target();
        Relationship fwd = hit.forward();
        Relationship rev = hit.reverse();
        long tick = ctx.getClock().getCurrentTick();

        int manhattan = src.getPosition().manhattanDistanceTo(dst.getPosition());
        double euclidean = src.getPosition().euclideanDistanceTo(dst.getPosition());

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US,
                "Source: #%d (%s) at (%d,%d) | E=%.1f | Rep=%.2f%n"
                        + "Target: #%d (%s) at (%d,%d) | E=%.1f | Rep=%.2f%n"
                        + "Distance: %d cells (%.1f Euclidean)%n"
                        + "--- Link #%d -> #%d ---%n"
                        + "Trust: %.3f (%s) | Strength: %.3f (%s)%n"
                        + "Interactions: %d | Last Tick: %d (%d ticks ago)%n",
                src.getId(), src.getStrategyType().getDisplayName(), src.getPosition().x(), src.getPosition().y(),
                src.getEnergy(), sn.getReputation(src.getId()),
                dst.getId(), dst.getStrategyType().getDisplayName(), dst.getPosition().x(), dst.getPosition().y(),
                dst.getEnergy(), sn.getReputation(dst.getId()),
                manhattan, euclidean,
                src.getId(), dst.getId(),
                fwd.getTrust(), classifyTrust(fwd.getTrust()),
                fwd.getStrength(), classifyStrength(fwd.getStrength(), tick - fwd.getLastInteractionTick()),
                fwd.getInteractionCount(), fwd.getLastInteractionTick(),
                Math.max(0L, tick - fwd.getLastInteractionTick())));

        if (rev != null) {
            sb.append(String.format(Locale.US,
                    "--- Reverse Link #%d -> #%d ---%n"
                            + "Trust: %.3f (%s) | Strength: %.3f (%s)%n"
                            + "Interactions: %d | Last Tick: %d (%d ticks ago)%n",
                    dst.getId(), src.getId(),
                    rev.getTrust(), classifyTrust(rev.getTrust()),
                    rev.getStrength(), classifyStrength(rev.getStrength(), tick - rev.getLastInteractionTick()),
                    rev.getInteractionCount(), rev.getLastInteractionTick(),
                    Math.max(0L, tick - rev.getLastInteractionTick())));
        } else {
            sb.append(String.format(Locale.US,
                    "--- Reverse Link #%d -> #%d ---%nNone (one-way relationship)%n",
                    dst.getId(), src.getId()));
        }

        List<InteractionOutcome> history = src.getMemory().getInteractionsWith(dst.getId());
        sb.append("--- Recent Game History ---\n");
        if (history.isEmpty()) {
            sb.append("No recent rounds retained in memory");
        } else {
            int start = Math.max(0, history.size() - 3);
            for (int i = start; i < history.size(); i++) {
                InteractionOutcome o = history.get(i);
                sb.append(String.format(Locale.US, "T%d: %s vs %s (Payoff %.1f / %.1f)%n",
                        o.tick(), o.selfMove(), o.partnerMove(), o.selfPayoff(), o.partnerPayoff()));
            }
            if (sb.charAt(sb.length() - 1) == '\n') {
                sb.setLength(sb.length() - 1);
            }
        }
        return sb.toString();
    }

    private static String classifyTrust(double trust) {
        if (trust >= 0.6) return "High Trust";
        if (trust <= 0.35) return "Low / Distrust";
        return "Moderate";
    }

    private static String classifyStrength(double strength, long idleTicks) {
        if (idleTicks > 15) {
            return String.format(Locale.US, "Decaying, idle %dt", idleTicks);
        }
        return strength >= 0.6 ? "Strong" : "Active";
    }

    public void handleCanvasHover(double mouseX, double mouseY) {
        lastHoverMouseX = mouseX;
        lastHoverMouseY = mouseY;
        if (!hoverModeEnabled) {
            clearHoverState();
            renderCanvas();
            return;
        }
        synchronized (simLock) {
            updateHoverAt(mouseX, mouseY, simulation.getContext(), simulation.getSocialNetwork());
        }
        renderCanvas();
    }

    private void updateHoverAt(
            double mouseX,
            double mouseY,
            com.emergence.core.SimulationContext ctx,
            com.emergence.social.SocialNetwork sn
    ) {
        if (!hoverModeEnabled || hoverOverlayCard == null) {
            clearHoverState();
            return;
        }
        Agent hitAgent = renderer.findAgentAtScreen(mouseX, mouseY, worldCanvas, ctx);
        if (hitAgent != null) {
            hoveredAgentId = hitAgent.getId();
            hoveredRelationship = null;
            hoverTitleLabel.setText(String.format(Locale.US, "AGENT #%d (Gen %d)", hitAgent.getId(), hitAgent.getGeneration()));
            hoverBodyLabel.setText(formatAgentDetails(hitAgent, ctx, sn, true));
            showHoverCardAt(mouseX, mouseY);
            return;
        }

        WorldRenderer.RelationshipHit hitRel = renderer.findRelationshipAtScreen(mouseX, mouseY, worldCanvas, ctx, sn);
        if (hitRel != null) {
            hoveredAgentId = null;
            hoveredRelationship = hitRel;
            String arrow = hitRel.reverse() != null ? "<->" : "->";
            hoverTitleLabel.setText(String.format(Locale.US, "RELATIONSHIP: #%d %s #%d",
                    hitRel.source().getId(), arrow, hitRel.target().getId()));
            hoverBodyLabel.setText(formatRelationshipDetails(hitRel, ctx, sn));
            showHoverCardAt(mouseX, mouseY);
            return;
        }

        hoveredAgentId = null;
        hoveredRelationship = null;
        hoverOverlayCard.setVisible(false);
    }

    private void showHoverCardAt(double mouseX, double mouseY) {
        hoverOverlayCard.setVisible(true);
        hoverOverlayCard.applyCss();
        hoverOverlayCard.autosize();
        double cardW = Math.max(240.0, hoverOverlayCard.prefWidth(-1));
        double cardH = Math.max(120.0, hoverOverlayCard.prefHeight(-1));
        double maxW = worldContainer != null && worldContainer.getWidth() > 0 ? worldContainer.getWidth() : worldCanvas.getWidth();
        double maxH = worldContainer != null && worldContainer.getHeight() > 0 ? worldContainer.getHeight() : worldCanvas.getHeight();

        double tx = mouseX + 16.0;
        if (tx + cardW + 8.0 > maxW) {
            tx = Math.max(8.0, mouseX - cardW - 16.0);
        }
        double ty = mouseY + 16.0;
        if (ty + cardH + 8.0 > maxH) {
            ty = Math.max(8.0, maxH - cardH - 8.0);
        }
        hoverOverlayCard.setTranslateX(tx);
        hoverOverlayCard.setTranslateY(ty);
    }

    private void clearHoverState() {
        hoveredAgentId = null;
        hoveredRelationship = null;
        lastHoverMouseX = -1.0;
        lastHoverMouseY = -1.0;
        if (hoverOverlayCard != null) {
            hoverOverlayCard.setVisible(false);
        }
    }

    public void setHoverModeEnabled(boolean enabled) {
        this.hoverModeEnabled = enabled;
        if (!enabled) {
            clearHoverState();
            renderCanvas();
        }
    }

    public boolean isHoverModeEnabled() {
        return hoverModeEnabled;
    }

    public boolean isHoverOverlayVisible() {
        return hoverOverlayCard != null && hoverOverlayCard.isVisible();
    }

    public String getHoverOverlayText() {
        if (hoverTitleLabel == null || hoverBodyLabel == null) {
            return "";
        }
        return hoverTitleLabel.getText() + "\n" + hoverBodyLabel.getText();
    }

    public WorldRenderer getRenderer() {
        return renderer;
    }

    public Canvas getWorldCanvas() {
        return worldCanvas;
    }

    private void renderCanvas() {
        synchronized (simLock) {
            renderer.render(
                    worldCanvas,
                    simulation.getContext(),
                    simulation.getGroupManager(),
                    simulation.getSocialNetwork(),
                    selectedAgentId,
                    hoveredAgentId,
                    hoveredRelationship
            );
        }
    }

    public Simulation getSimulation() {
        synchronized (simLock) {
            return simulation;
        }
    }

    public AnalyticsDashboardPane getAnalyticsDashboardPane() {
        return analyticsDashboardPane;
    }

    public ExperimentLabPane getExperimentLabPane() {
        return experimentLabPane;
    }

    public DatabaseHistoryPane getDatabaseHistoryPane() {
        return databaseHistoryPane;
    }

    public TabPane getMainTabPane() {
        return mainTabPane;
    }

    public void shutdown() {
        if (tickTask != null) {
            tickTask.cancel(true);
        }
        if (executor != null) {
            executor.shutdownNow();
        }
        if (experimentLabPane != null) {
            experimentLabPane.shutdown();
        }
        synchronized (simLock) {
            if (simulation != null) {
                simulation.stop();
            }
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
