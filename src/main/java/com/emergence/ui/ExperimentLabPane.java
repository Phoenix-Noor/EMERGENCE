package com.emergence.ui;

import com.emergence.analytics.AgentBehaviorMode;
import com.emergence.analytics.CsvExporter;
import com.emergence.analytics.ExperimentComparison;
import com.emergence.analytics.ExperimentConfig;
import com.emergence.analytics.ExperimentPresets;
import com.emergence.analytics.ExperimentRunner;
import com.emergence.analytics.ExperimentSummary;
import com.emergence.core.SimulationConfig;
import com.emergence.game.StrategyType;
import com.emergence.persistence.ConfigManager;
import com.emergence.persistence.EmergenceRepository;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Interactive Experiment Laboratory pane enabling single and batch headless experiments,
 * background execution with progress & cancellation, statistical comparisons, charts,
 * CSV export, and SQLite persistence using Phase 6 components.
 */
public final class ExperimentLabPane extends SplitPane {

    private static final String TRAIT_ASSIGNED_LABEL = "Trait-Assigned (Mixed)";

    private final ExperimentRunner runner = new ExperimentRunner();
    private final EmergenceRepository repository;
    private final Runnable onDatabaseUpdated;

    private final ExecutorService experimentExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "emergence-experiment-worker");
        t.setDaemon(true);
        return t;
    });

    // Form fields
    private final ComboBox<ExperimentPresets.Preset> presetCombo = new ComboBox<>();
    private final TextField nameField = UiHelpers.darkField("Balanced Experiment", 180, "Descriptive name for this experiment");
    private final TextField descField = UiHelpers.darkField("Controlled parameter experiment", 180, "Optional experiment notes");
    private final TextField widthField = UiHelpers.darkField("40", 75, "Grid width (positive integer)");
    private final TextField heightField = UiHelpers.darkField("40", 75, "Grid height (positive integer)");
    private final TextField initPopField = UiHelpers.darkField("25", 75, "Initial population count");
    private final TextField maxPopField = UiHelpers.darkField("120", 75, "Maximum carrying capacity");
    private final TextField durationField = UiHelpers.darkField("50", 75, "Ticks simulated per run");
    private final TextField foodDensityField = UiHelpers.darkField("0.20", 75, "Initial food cell density [0.0 - 1.0]");
    private final TextField regenRateField = UiHelpers.darkField("0.35", 75, "Resource regeneration per tick (>= 0)");
    private final TextField maxResourceField = UiHelpers.darkField("25.0", 75, "Maximum resource per cell (> 0)");
    private final TextField mutationRateField = UiHelpers.darkField("0.25", 75, "Mutation probability per trait [0.0 - 1.0]");
    private final TextField mutationStrengthField = UiHelpers.darkField("0.10", 75, "Maximum mutation delta (>= 0)");
    private final ComboBox<AgentBehaviorMode> behaviorCombo = new ComboBox<>();
    private final ComboBox<String> gameStrategyCombo = new ComboBox<>();
    private final TextField startSeedField = UiHelpers.darkField("42", 75, "Starting random seed for run #1");
    private final TextField runCountField = UiHelpers.darkField("3", 75, "Number of seeded runs per experiment");

    // Batch queue & state
    private final ObservableList<ExperimentConfig> batchQueue = FXCollections.observableArrayList();
    private final TableView<ExperimentConfig> batchTable = new TableView<>(batchQueue);

    private final Button runSingleBtn = UiHelpers.styledButton("Run Single", "#1f6feb", "Execute configured experiment across all runs in background");
    private final Button addBatchBtn = UiHelpers.styledButton("Add to Batch", "#21262d", "Queue current configuration for multi-experiment batch comparison");
    private final Button clearBatchBtn = UiHelpers.styledButton("Clear Batch", "#21262d", "Clear queued batch experiments");
    private final Button runBatchBtn = UiHelpers.styledButton("Run Batch", "#2ea043", "Execute all queued experiments and compare results");
    private final Button cancelBtn = UiHelpers.styledButton("Cancel", "#da3633", "Cancel the active background experiment");

    private final ProgressBar progressBar = new ProgressBar(0.0);
    private final Label statusLabel = UiHelpers.styledLabel("Ready. Configure parameters or load a preset.");

    // Results & Comparison
    private final ObservableList<ExperimentSummary> resultSummaries = FXCollections.observableArrayList();
    private final TableView<ExperimentSummary> comparisonTable = new TableView<>(resultSummaries);
    private final TextArea summaryTextArea = new TextArea();
    private final XYChart.Series<String, Number> compPopSeries = new XYChart.Series<>();
    private final XYChart.Series<String, Number> compSurvSeries = new XYChart.Series<>();
    private final XYChart.Series<String, Number> compCoopSeries = new XYChart.Series<>();

    private final Button exportCompCsvBtn = UiHelpers.styledButton("Export Comparison CSV", "#30363d", "Export side-by-side experiment comparison to CSV");
    private final Button exportRunsCsvBtn = UiHelpers.styledButton("Export Selected Runs CSV", "#30363d", "Export individual seeded runs of selected experiment to CSV");
    private final Button saveDbBtn = UiHelpers.styledButton("Save Results to SQLite", "#8957e5", "Persist all completed experiment configs and runs to SQLite");

    private volatile Task<?> activeTask;
    private volatile AtomicBoolean activeCancelFlag = new AtomicBoolean(false);

    public ExperimentLabPane(EmergenceRepository repository, Runnable onDatabaseUpdated) {
        this.repository = repository;
        this.onDatabaseUpdated = onDatabaseUpdated;

        getItems().addAll(buildConfigSidebar(), buildResultsArea());
        setDividerPositions(0.36);

        loadPreset(ExperimentPresets.getDefault());
        updateActionStates(false);
    }

    private ScrollPane buildConfigSidebar() {
        presetCombo.getItems().setAll(ExperimentPresets.all());
        presetCombo.getSelectionModel().selectFirst();
        UiHelpers.attachTooltip(presetCombo, "Select a pre-configured scientific experiment preset");
        Button loadPresetBtn = UiHelpers.styledButton("Load", "#30363d", "Load selected preset values into form");
        loadPresetBtn.setOnAction(e -> {
            ExperimentPresets.Preset p = presetCombo.getValue();
            if (p != null) {
                loadPreset(p);
                statusLabel.setText("Loaded preset: " + p.name());
            }
        });

        Button resetDefaultBtn = UiHelpers.styledButton("Defaults", "#30363d", "Restore default experiment configuration");
        resetDefaultBtn.setOnAction(e -> {
            loadConfigIntoForm(ConfigManager.createDefaultExperimentConfig());
            statusLabel.setText("Restored default experiment configuration.");
        });

        behaviorCombo.getItems().setAll(AgentBehaviorMode.values());
        behaviorCombo.getSelectionModel().selectFirst();
        UiHelpers.attachTooltip(behaviorCombo, "Decision engine used by agents each tick");

        gameStrategyCombo.getItems().add(TRAIT_ASSIGNED_LABEL);
        for (StrategyType st : StrategyType.values()) {
            gameStrategyCombo.getItems().add(st.name());
        }
        gameStrategyCombo.getSelectionModel().selectFirst();
        UiHelpers.attachTooltip(gameStrategyCombo, "Optional override forcing all initial agents to a specific Prisoner's Dilemma strategy");

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(7);

        int r = 0;
        grid.add(UiHelpers.styledLabel("Preset:"), 0, r);
        HBox presetRow = new HBox(6, presetCombo, loadPresetBtn, resetDefaultBtn);
        HBox.setHgrow(presetCombo, Priority.ALWAYS);
        grid.add(presetRow, 1, r++);

        grid.add(UiHelpers.styledLabel("Name:"), 0, r);
        grid.add(nameField, 1, r++);
        grid.add(UiHelpers.styledLabel("Description:"), 0, r);
        grid.add(descField, 1, r++);

        grid.add(UiHelpers.styledLabel("World W x H:"), 0, r);
        grid.add(new HBox(6, widthField, UiHelpers.styledLabel("x"), heightField), 1, r++);

        grid.add(UiHelpers.styledLabel("Pop (Init / Max):"), 0, r);
        grid.add(new HBox(6, initPopField, UiHelpers.styledLabel("/"), maxPopField), 1, r++);

        grid.add(UiHelpers.styledLabel("Duration (Ticks):"), 0, r);
        grid.add(durationField, 1, r++);

        grid.add(UiHelpers.styledLabel("Food Density:"), 0, r);
        grid.add(foodDensityField, 1, r++);

        grid.add(UiHelpers.styledLabel("Regen / Max Cell:"), 0, r);
        grid.add(new HBox(6, regenRateField, UiHelpers.styledLabel("/"), maxResourceField), 1, r++);

        grid.add(UiHelpers.styledLabel("Mutation (Rate / Str):"), 0, r);
        grid.add(new HBox(6, mutationRateField, UiHelpers.styledLabel("/"), mutationStrengthField), 1, r++);

        grid.add(UiHelpers.styledLabel("Behavior Mode:"), 0, r);
        grid.add(behaviorCombo, 1, r++);

        grid.add(UiHelpers.styledLabel("Game Strategy:"), 0, r);
        grid.add(gameStrategyCombo, 1, r++);

        grid.add(UiHelpers.styledLabel("Seed / Runs:"), 0, r);
        grid.add(new HBox(6, startSeedField, UiHelpers.styledLabel("x"), runCountField), 1, r);

        runSingleBtn.setOnAction(e -> runCurrentExperimentAsync());
        addBatchBtn.setOnAction(e -> addCurrentConfigToBatch());
        clearBatchBtn.setOnAction(e -> {
            batchQueue.clear();
            statusLabel.setText("Batch queue cleared.");
        });
        runBatchBtn.setOnAction(e -> runBatchAsync());
        cancelBtn.setOnAction(e -> cancelRunningExperiment());

        HBox actionRow1 = new HBox(8, runSingleBtn, addBatchBtn, clearBatchBtn);
        HBox actionRow2 = new HBox(8, runBatchBtn, cancelBtn);

        buildBatchTable();

        progressBar.setMaxWidth(Double.MAX_VALUE);
        progressBar.setPrefHeight(14);
        statusLabel.setWrapText(true);

        VBox box = new VBox(10,
                UiHelpers.sectionHeader("EXPERIMENT CONFIGURATION"),
                grid,
                actionRow1,
                actionRow2,
                new Separator(),
                UiHelpers.sectionHeader("BATCH QUEUE"),
                batchTable,
                progressBar,
                statusLabel
        );
        box.setPadding(new Insets(12));

        ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        return scroll;
    }

    @SuppressWarnings("unchecked")
    private void buildBatchTable() {
        TableColumn<ExperimentConfig, String> colName = new TableColumn<>("Queued Experiment");
        colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getName()));
        TableColumn<ExperimentConfig, String> colTicks = new TableColumn<>("Ticks");
        colTicks.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getDurationTicks())));
        TableColumn<ExperimentConfig, String> colRuns = new TableColumn<>("Runs");
        colRuns.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getSeeds().size())));
        TableColumn<ExperimentConfig, String> colMut = new TableColumn<>("Mut");
        colMut.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.2f", c.getValue().getBaseConfig().getMutationRate())));

        batchTable.getColumns().setAll(colName, colTicks, colRuns, colMut);
        batchTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        batchTable.setPrefHeight(140);
    }

    @SuppressWarnings("unchecked")
    private VBox buildResultsArea() {
        TableColumn<ExperimentSummary, String> colExp = new TableColumn<>("Experiment");
        colExp.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name()));

        TableColumn<ExperimentSummary, String> colRuns = new TableColumn<>("Runs");
        colRuns.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().runCount())));

        TableColumn<ExperimentSummary, String> colPop = new TableColumn<>("Mean Pop (±SD)");
        colPop.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f (±%.1f)",
                c.getValue().finalPopulationStats().mean(),
                c.getValue().finalPopulationStats().standardDeviation())));

        TableColumn<ExperimentSummary, String> colSurv = new TableColumn<>("Survival %");
        colSurv.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f%%",
                c.getValue().survivalRateStats().mean() * 100.0)));

        TableColumn<ExperimentSummary, String> colCoop = new TableColumn<>("Coop %");
        colCoop.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f%%",
                c.getValue().cooperationRateStats().mean() * 100.0)));

        TableColumn<ExperimentSummary, String> colEnergy = new TableColumn<>("Avg Energy");
        colEnergy.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f",
                c.getValue().averageEnergyStats().mean())));

        TableColumn<ExperimentSummary, String> colGen = new TableColumn<>("Max Gen");
        colGen.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f",
                c.getValue().maxGenerationStats().mean())));

        TableColumn<ExperimentSummary, String> colDiv = new TableColumn<>("Diversity");
        colDiv.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.3f",
                c.getValue().diversityStats().mean())));

        comparisonTable.getColumns().setAll(colExp, colRuns, colPop, colSurv, colCoop, colEnergy, colGen, colDiv);
        comparisonTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        comparisonTable.setPrefHeight(200);

        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Experiment");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Value");
        BarChart<String, Number> compChart = new BarChart<>(xAxis, yAxis);
        compChart.setTitle("Experiment Comparison (Population, Survival %, Cooperation %)");
        compChart.setAnimated(false);
        compChart.setPrefHeight(240);
        compPopSeries.setName("Mean Pop");
        compSurvSeries.setName("Survival %");
        compCoopSeries.setName("Cooperation %");
        compChart.getData().addAll(compPopSeries, compSurvSeries, compCoopSeries);

        summaryTextArea.setEditable(false);
        summaryTextArea.setPrefHeight(160);
        summaryTextArea.setStyle("-fx-control-inner-background: #0d1117; -fx-text-fill: #c9d1d9; -fx-font-family: 'Consolas', monospace; -fx-font-size: 11px;");

        exportCompCsvBtn.setOnAction(e -> exportComparisonCsv());
        exportRunsCsvBtn.setOnAction(e -> exportSelectedRunsCsv());
        saveDbBtn.setOnAction(e -> saveResultsToDatabase());

        HBox exportBar = new HBox(8, exportCompCsvBtn, exportRunsCsvBtn, saveDbBtn);
        exportBar.setAlignment(Pos.CENTER_LEFT);

        VBox.setVgrow(summaryTextArea, Priority.ALWAYS);

        VBox right = new VBox(10,
                UiHelpers.sectionHeader("SIDE-BY-SIDE EXPERIMENT COMPARISON"),
                comparisonTable,
                exportBar,
                compChart,
                UiHelpers.sectionHeader("STATISTICAL SUMMARY REPORT"),
                summaryTextArea
        );
        right.setPadding(new Insets(12));
        return right;
    }

    public void loadPreset(ExperimentPresets.Preset preset) {
        if (preset != null) {
            loadConfigIntoForm(preset.copyConfig());
        }
    }

    public void loadConfigIntoForm(ExperimentConfig cfg) {
        SimulationConfig sc = cfg.getBaseConfig();
        nameField.setText(cfg.getName());
        descField.setText(cfg.getDescription());
        widthField.setText(String.valueOf(sc.getWorldWidth()));
        heightField.setText(String.valueOf(sc.getWorldHeight()));
        initPopField.setText(String.valueOf(sc.getInitialPopulation()));
        maxPopField.setText(String.valueOf(sc.getMaxPopulation()));
        durationField.setText(String.valueOf(cfg.getDurationTicks()));
        foodDensityField.setText(String.format(Locale.US, "%.2f", sc.getInitialFoodCellDensity()));
        regenRateField.setText(String.format(Locale.US, "%.2f", sc.getResourceRegenerationRate()));
        maxResourceField.setText(String.format(Locale.US, "%.1f", sc.getMaxCellResource()));
        mutationRateField.setText(String.format(Locale.US, "%.2f", sc.getMutationRate()));
        mutationStrengthField.setText(String.format(Locale.US, "%.2f", sc.getMutationStrength()));
        behaviorCombo.setValue(cfg.getBehaviorMode());
        if (sc.getInitialStrategyOverride() != null) {
            gameStrategyCombo.setValue(sc.getInitialStrategyOverride().name());
        } else {
            gameStrategyCombo.setValue(TRAIT_ASSIGNED_LABEL);
        }
        List<Long> seeds = cfg.getSeeds();
        startSeedField.setText(String.valueOf(seeds.isEmpty() ? 42L : seeds.get(0)));
        runCountField.setText(String.valueOf(Math.max(1, seeds.size())));
    }

    public ExperimentConfig parseConfigFromForm() {
        String name = nameField.getText() == null ? "" : nameField.getText().trim();
        String desc = descField.getText() == null ? "" : descField.getText().trim();
        int width = parseInt(widthField, "World Width");
        int height = parseInt(heightField, "World Height");
        int initPop = parseInt(initPopField, "Initial Population");
        int maxPop = parseInt(maxPopField, "Max Population");
        int duration = parseInt(durationField, "Duration Ticks");
        double foodDensity = parseDouble(foodDensityField, "Food Density");
        double regen = parseDouble(regenRateField, "Regeneration Rate");
        double maxRes = parseDouble(maxResourceField, "Max Cell Resource");
        double mutRate = parseDouble(mutationRateField, "Mutation Rate");
        double mutStrength = parseDouble(mutationStrengthField, "Mutation Strength");
        long startSeed = parseLong(startSeedField, "Starting Seed");
        int runCount = parseInt(runCountField, "Run Count");

        SimulationConfig sim = new SimulationConfig();
        sim.setWorldWidth(width);
        sim.setWorldHeight(height);
        sim.setInitialPopulation(initPop);
        sim.setMaxPopulation(maxPop);
        sim.setInitialFoodCellDensity(foodDensity);
        sim.setResourceRegenerationRate(regen);
        sim.setMaxCellResource(maxRes);
        sim.setMutationRate(mutRate);
        sim.setMutationStrength(mutStrength);
        sim.setAnalyticsSampleInterval(Math.max(1, duration / 40));

        String stratChoice = gameStrategyCombo.getValue();
        if (stratChoice != null && !TRAIT_ASSIGNED_LABEL.equals(stratChoice)) {
            sim.setInitialStrategyOverride(StrategyType.valueOf(stratChoice));
        }

        ExperimentConfig cfg = new ExperimentConfig(name, desc, duration, sim);
        cfg.setBehaviorMode(Objects.requireNonNullElse(behaviorCombo.getValue(), AgentBehaviorMode.DECISION_ENGINE));
        cfg.withSeedRange(startSeed, runCount);
        cfg.validate();
        return cfg;
    }

    public boolean addCurrentConfigToBatch() {
        try {
            ExperimentConfig cfg = parseConfigFromForm();
            batchQueue.add(cfg);
            statusLabel.setText("Added '" + cfg.getName() + "' to batch queue (" + batchQueue.size() + " queued).");
            return true;
        } catch (IllegalArgumentException ex) {
            statusLabel.setText("Validation error: " + ex.getMessage());
            UiHelpers.showError("Invalid Experiment Configuration", ex.getMessage());
            return false;
        }
    }

    public Task<ExperimentComparison> runCurrentExperimentAsync() {
        ExperimentConfig cfg;
        try {
            cfg = parseConfigFromForm();
        } catch (IllegalArgumentException ex) {
            statusLabel.setText("Validation error: " + ex.getMessage());
            UiHelpers.showError("Invalid Experiment Configuration", ex.getMessage());
            return null;
        }
        return launchBackgroundBatch(List.of(cfg));
    }

    public Task<ExperimentComparison> runBatchAsync() {
        if (batchQueue.isEmpty()) {
            if (!addCurrentConfigToBatch()) {
                return null;
            }
        }
        return launchBackgroundBatch(new ArrayList<>(batchQueue));
    }

    private Task<ExperimentComparison> launchBackgroundBatch(List<ExperimentConfig> configs) {
        if (isExperimentRunning()) {
            statusLabel.setText("An experiment is already running.");
            return null;
        }
        AtomicBoolean cancelFlag = new AtomicBoolean(false);
        this.activeCancelFlag = cancelFlag;

        Task<ExperimentComparison> task = new Task<>() {
            @Override
            protected ExperimentComparison call() {
                updateMessage("Running " + configs.size() + " experiment(s)...");
                updateProgress(0, 1);
                return runner.runBatch(configs, (done, total) -> {
                    updateProgress(done, total);
                    updateMessage(String.format(Locale.US, "Completed run %d of %d", done, total));
                }, () -> cancelFlag.get() || isCancelled());
            }
        };

        this.activeTask = task;
        progressBar.progressProperty().bind(task.progressProperty());
        statusLabel.textProperty().bind(task.messageProperty());
        updateActionStates(true);

        task.setOnSucceeded(e -> {
            cleanupTaskBindings();
            ExperimentComparison comparison = task.getValue();
            applyComparisonResults(comparison);
            statusLabel.setText("Completed " + comparison.experiments().size() + " experiment(s).");
        });

        task.setOnCancelled(e -> {
            cleanupTaskBindings();
            progressBar.setProgress(0.0);
            statusLabel.setText("Experiment execution cancelled.");
        });

        task.setOnFailed(e -> {
            cleanupTaskBindings();
            Throwable ex = task.getException();
            if (ex instanceof CancellationException) {
                progressBar.setProgress(0.0);
                statusLabel.setText("Experiment execution cancelled.");
            } else {
                String msg = ex != null ? ex.getMessage() : "Unknown failure";
                statusLabel.setText("Experiment failed: " + msg);
                UiHelpers.showError("Experiment Execution Failed", msg);
            }
        });

        experimentExecutor.submit(task);
        return task;
    }

    public void cancelRunningExperiment() {
        activeCancelFlag.set(true);
        Task<?> task = activeTask;
        if (task != null) {
            task.cancel(true);
        }
    }

    public boolean isExperimentRunning() {
        Task<?> task = activeTask;
        return task != null && task.isRunning();
    }

    public List<ExperimentSummary> getComparisonResults() {
        return List.copyOf(resultSummaries);
    }

    private void cleanupTaskBindings() {
        progressBar.progressProperty().unbind();
        statusLabel.textProperty().unbind();
        activeTask = null;
        updateActionStates(false);
    }

    private void updateActionStates(boolean running) {
        runSingleBtn.setDisable(running);
        addBatchBtn.setDisable(running);
        clearBatchBtn.setDisable(running);
        runBatchBtn.setDisable(running);
        cancelBtn.setDisable(!running);
    }

    private void applyComparisonResults(ExperimentComparison comparison) {
        resultSummaries.setAll(comparison.experiments());
        if (!resultSummaries.isEmpty()) {
            comparisonTable.getSelectionModel().selectFirst();
        }

        List<XYChart.Data<String, Number>> popData = new ArrayList<>();
        List<XYChart.Data<String, Number>> survData = new ArrayList<>();
        List<XYChart.Data<String, Number>> coopData = new ArrayList<>();
        for (ExperimentSummary s : comparison.experiments()) {
            String label = s.name();
            popData.add(new XYChart.Data<>(label, s.finalPopulationStats().mean()));
            survData.add(new XYChart.Data<>(label, s.survivalRateStats().mean() * 100.0));
            coopData.add(new XYChart.Data<>(label, s.cooperationRateStats().mean() * 100.0));
        }
        compPopSeries.getData().setAll(popData);
        compSurvSeries.getData().setAll(survData);
        compCoopSeries.getData().setAll(coopData);

        StringBuilder report = new StringBuilder();
        report.append(comparison.formatComparisonTable()).append(System.lineSeparator());
        ExperimentSummary bestSurv = comparison.highestSurvivalExperiment();
        ExperimentSummary bestPop = comparison.highestPopulationExperiment();
        ExperimentSummary bestCoop = comparison.highestCooperationExperiment();
        if (bestSurv != null) {
            report.append(String.format(Locale.US, "Highest Survival: %s (%.1f%%)%n",
                    bestSurv.name(), bestSurv.survivalRateStats().mean() * 100.0));
        }
        if (bestPop != null) {
            report.append(String.format(Locale.US, "Highest Mean Population: %s (%.2f)%n",
                    bestPop.name(), bestPop.finalPopulationStats().mean()));
        }
        if (bestCoop != null) {
            report.append(String.format(Locale.US, "Highest Cooperation: %s (%.1f%%)%n",
                    bestCoop.name(), bestCoop.cooperationRateStats().mean() * 100.0));
        }
        summaryTextArea.setText(report.toString());
    }

    private void exportComparisonCsv() {
        if (resultSummaries.isEmpty()) {
            UiHelpers.showInfo("No Results", "Run an experiment first before exporting comparison CSV.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Experiment Comparison CSV");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files", "*.csv"));
        chooser.setInitialFileName("experiment_comparison.csv");
        File file = chooser.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
        if (file == null) return;
        try {
            CsvExporter.exportComparison(new ExperimentComparison(resultSummaries), file.toPath());
            statusLabel.setText("Exported comparison CSV to " + file.getName());
        } catch (Exception ex) {
            UiHelpers.showError("CSV Export Failed", ex.getMessage());
        }
    }

    private void exportSelectedRunsCsv() {
        ExperimentSummary selected = comparisonTable.getSelectionModel().getSelectedItem();
        if (selected == null && !resultSummaries.isEmpty()) {
            selected = resultSummaries.get(0);
        }
        if (selected == null) {
            UiHelpers.showInfo("No Experiment Selected", "Run an experiment first before exporting run CSV.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Experiment Runs CSV");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files", "*.csv"));
        chooser.setInitialFileName("experiment_runs.csv");
        File file = chooser.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
        if (file == null) return;
        try {
            CsvExporter.exportExperimentRuns(selected, file.toPath());
            statusLabel.setText("Exported " + selected.runCount() + " run(s) to " + file.getName());
        } catch (Exception ex) {
            UiHelpers.showError("CSV Export Failed", ex.getMessage());
        }
    }

    public void saveResultsToDatabase() {
        if (repository == null) {
            UiHelpers.showError("Database Unavailable", "SQLite repository is not initialized.");
            return;
        }
        if (resultSummaries.isEmpty()) {
            UiHelpers.showInfo("No Results", "Run an experiment before saving results to SQLite.");
            return;
        }
        try {
            for (ExperimentSummary summary : resultSummaries) {
                repository.saveExperimentSummary(summary);
            }
            statusLabel.setText("Saved " + resultSummaries.size() + " experiment summary(s) to SQLite.");
            if (onDatabaseUpdated != null) {
                Platform.runLater(onDatabaseUpdated);
            }
        } catch (Exception ex) {
            UiHelpers.showError("SQLite Persistence Error", ex.getMessage());
        }
    }

    public void shutdown() {
        cancelRunningExperiment();
        experimentExecutor.shutdownNow();
    }

    private static int parseInt(TextField field, String label) {
        try {
            return Integer.parseInt(field.getText().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + " must be a valid integer.");
        }
    }

    private static long parseLong(TextField field, String label) {
        try {
            return Long.parseLong(field.getText().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + " must be a valid integer seed.");
        }
    }

    private static double parseDouble(TextField field, String label) {
        try {
            double v = Double.parseDouble(field.getText().trim());
            if (!Double.isFinite(v)) {
                throw new IllegalArgumentException(label + " must be a finite number.");
            }
            return v;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + " must be a valid decimal number.");
        }
    }
}
