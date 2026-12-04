package com.emergence.ui;

import com.emergence.analytics.AgentBehaviorMode;
import com.emergence.core.Simulation;
import com.emergence.persistence.DatabaseCsvExporter;
import com.emergence.persistence.EmergenceRepository;
import com.emergence.persistence.PersistedExperimentConfigRecord;
import com.emergence.persistence.PersistedExperimentResultRecord;
import com.emergence.persistence.PersistedMetricRecord;
import com.emergence.persistence.PersistedPopulationStatRecord;
import com.emergence.persistence.PersistedSessionRecord;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * SQLite history browser allowing users to save simulation sessions, inspect historical
 * analytics metrics, compare stored experiments, and export stored records to CSV.
 * Never deletes existing persisted records.
 */
public final class DatabaseHistoryPane extends BorderPane {

    private final EmergenceRepository repository;
    private final Supplier<Simulation> simulationSupplier;
    private final Object simLock;

    private final TextField sessionNameField = UiHelpers.darkField("Lab Session", 180, "Name used when saving the current simulation session");
    private final Label statusLabel = UiHelpers.styledLabel("Database ready.");

    // Sessions & Metrics
    private final ObservableList<PersistedSessionRecord> sessions = FXCollections.observableArrayList();
    private final TableView<PersistedSessionRecord> sessionTable = new TableView<>(sessions);
    private final ObservableList<PersistedMetricRecord> sessionMetrics = FXCollections.observableArrayList();
    private final TableView<PersistedMetricRecord> metricsTable = new TableView<>(sessionMetrics);
    private final TextArea popStatsArea = new TextArea();
    private final XYChart.Series<Number, Number> histPopSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> histCoopSeries = new XYChart.Series<>();

    // Experiments & Results
    private final ObservableList<PersistedExperimentConfigRecord> experimentConfigs = FXCollections.observableArrayList();
    private final TableView<PersistedExperimentConfigRecord> experimentConfigTable = new TableView<>(experimentConfigs);
    private final ObservableList<PersistedExperimentResultRecord> experimentResults = FXCollections.observableArrayList();
    private final TableView<PersistedExperimentResultRecord> experimentResultTable = new TableView<>(experimentResults);
    private final TextArea experimentCompareArea = new TextArea();

    public DatabaseHistoryPane(
            EmergenceRepository repository,
            Supplier<Simulation> simulationSupplier,
            Object simLock
    ) {
        this.repository = repository;
        this.simulationSupplier = simulationSupplier;
        this.simLock = simLock != null ? simLock : new Object();

        setPadding(new Insets(10));
        setTop(buildTopBar());
        setCenter(buildMainTabs());

        refreshAll();
    }

    private HBox buildTopBar() {
        Button saveSessionBtn = UiHelpers.styledButton("Save Current Session", "#2ea043", "Persist current simulation config, session, and metrics history to SQLite");
        saveSessionBtn.setOnAction(e -> saveCurrentSimulationSession());

        Button refreshBtn = UiHelpers.styledButton("Refresh DB", "#1f6feb", "Reload saved sessions and experiments from SQLite");
        refreshBtn.setOnAction(e -> refreshAll());

        HBox bar = new HBox(10,
                UiHelpers.styledLabel("Session Name:"),
                sessionNameField,
                saveSessionBtn,
                refreshBtn,
                statusLabel
        );
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(6, 4, 10, 4));
        return bar;
    }

    private TabPane buildMainTabs() {
        Tab sessionsTab = new Tab("Simulation Sessions & Historical Metrics", buildSessionsView());
        sessionsTab.setClosable(false);

        Tab experimentsTab = new Tab("Saved Experiments & Result Comparison", buildExperimentsView());
        experimentsTab.setClosable(false);

        TabPane tabs = new TabPane(sessionsTab, experimentsTab);
        return tabs;
    }

    @SuppressWarnings("unchecked")
    private SplitPane buildSessionsView() {
        TableColumn<PersistedSessionRecord, String> colName = new TableColumn<>("Session Name");
        colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name()));
        TableColumn<PersistedSessionRecord, String> colTicks = new TableColumn<>("Ticks");
        colTicks.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().totalTicks())));
        TableColumn<PersistedSessionRecord, String> colPop = new TableColumn<>("Final Pop");
        colPop.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().finalPopulation())));
        TableColumn<PersistedSessionRecord, String> colBirths = new TableColumn<>("Births/Deaths");
        colBirths.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().totalBirths() + " / " + c.getValue().totalDeaths()));
        TableColumn<PersistedSessionRecord, String> colTime = new TableColumn<>("Started");
        colTime.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().startedAt()));

        sessionTable.getColumns().setAll(colName, colTicks, colPop, colBirths, colTime);
        sessionTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        sessionTable.getSelectionModel().selectedItemProperty().addListener((obs, o, selected) -> {
            if (selected != null) {
                loadMetricsForSession(selected);
            }
        });

        VBox left = new VBox(8, UiHelpers.sectionHeader("SAVED SIMULATION SESSIONS"), sessionTable);
        VBox.setVgrow(sessionTable, Priority.ALWAYS);
        left.setPadding(new Insets(8));

        TableColumn<PersistedMetricRecord, String> mTick = new TableColumn<>("Tick");
        mTick.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().tick())));
        TableColumn<PersistedMetricRecord, String> mPop = new TableColumn<>("Pop");
        mPop.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().totalPopulation())));
        TableColumn<PersistedMetricRecord, String> mSurv = new TableColumn<>("Survival %");
        mSurv.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f%%", c.getValue().survivalRate() * 100.0)));
        TableColumn<PersistedMetricRecord, String> mEnergy = new TableColumn<>("Avg Energy");
        mEnergy.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f", c.getValue().averageEnergy())));
        TableColumn<PersistedMetricRecord, String> mCoop = new TableColumn<>("Coop %");
        mCoop.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f%%", c.getValue().cooperationRate() * 100.0)));
        TableColumn<PersistedMetricRecord, String> mGen = new TableColumn<>("Max Gen");
        mGen.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().maxGeneration())));
        TableColumn<PersistedMetricRecord, String> mDiv = new TableColumn<>("Diversity");
        mDiv.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.3f", c.getValue().populationDiversity())));

        metricsTable.getColumns().setAll(mTick, mPop, mSurv, mEnergy, mCoop, mGen, mDiv);
        metricsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        metricsTable.setPrefHeight(190);

        NumberAxis xAxis = new NumberAxis();
        xAxis.setLabel("Tick");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Value");
        LineChart<Number, Number> histChart = new LineChart<>(xAxis, yAxis);
        histChart.setTitle("Stored Session History (Population & Cooperation %)");
        histChart.setAnimated(false);
        histChart.setCreateSymbols(false);
        histChart.setPrefHeight(210);
        histPopSeries.setName("Population");
        histCoopSeries.setName("Cooperation %");
        histChart.getData().addAll(histPopSeries, histCoopSeries);

        popStatsArea.setEditable(false);
        popStatsArea.setPrefHeight(105);
        popStatsArea.setStyle("-fx-control-inner-background: #0d1117; -fx-text-fill: #c9d1d9; -fx-font-family: 'Consolas', monospace; -fx-font-size: 11px;");

        Button exportSessionCsvBtn = UiHelpers.styledButton("Export Session Metrics CSV", "#30363d", "Export selected session's stored metrics history to CSV");
        exportSessionCsvBtn.setOnAction(e -> exportSelectedSessionCsv());

        VBox right = new VBox(8,
                new HBox(10, UiHelpers.sectionHeader("HISTORICAL METRICS & POPULATION STATS"), exportSessionCsvBtn),
                metricsTable,
                histChart,
                popStatsArea
        );
        right.setPadding(new Insets(8));

        SplitPane split = new SplitPane(left, right);
        split.setDividerPositions(0.38);
        return split;
    }

    @SuppressWarnings("unchecked")
    private SplitPane buildExperimentsView() {
        TableColumn<PersistedExperimentConfigRecord, String> eName = new TableColumn<>("Experiment");
        eName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name()));
        TableColumn<PersistedExperimentConfigRecord, String> eDur = new TableColumn<>("Ticks");
        eDur.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().durationTicks())));
        TableColumn<PersistedExperimentConfigRecord, String> eRuns = new TableColumn<>("Seeds");
        eRuns.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().seeds().size())));
        TableColumn<PersistedExperimentConfigRecord, String> eMode = new TableColumn<>("Mode");
        eMode.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().behaviorMode()));

        experimentConfigTable.getColumns().setAll(eName, eDur, eRuns, eMode);
        experimentConfigTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        experimentConfigTable.getSelectionModel().selectedItemProperty().addListener((obs, o, selected) -> {
            if (selected != null) {
                loadResultsForExperiment(selected);
            }
        });

        VBox left = new VBox(8, UiHelpers.sectionHeader("SAVED EXPERIMENT CONFIGURATIONS"), experimentConfigTable);
        VBox.setVgrow(experimentConfigTable, Priority.ALWAYS);
        left.setPadding(new Insets(8));

        TableColumn<PersistedExperimentResultRecord, String> rSeed = new TableColumn<>("Seed");
        rSeed.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().seed())));
        TableColumn<PersistedExperimentResultRecord, String> rPop = new TableColumn<>("Final Pop");
        rPop.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().finalPopulation())));
        TableColumn<PersistedExperimentResultRecord, String> rSurv = new TableColumn<>("Survival %");
        rSurv.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f%%", c.getValue().survivalRate() * 100.0)));
        TableColumn<PersistedExperimentResultRecord, String> rCoop = new TableColumn<>("Coop %");
        rCoop.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f%%", c.getValue().cooperationRate() * 100.0)));
        TableColumn<PersistedExperimentResultRecord, String> rEnergy = new TableColumn<>("Avg Energy");
        rEnergy.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f", c.getValue().averageEnergy())));
        TableColumn<PersistedExperimentResultRecord, String> rGen = new TableColumn<>("Max Gen");
        rGen.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().maxGeneration())));
        TableColumn<PersistedExperimentResultRecord, String> rDiv = new TableColumn<>("Diversity");
        rDiv.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.3f", c.getValue().populationDiversity())));

        experimentResultTable.getColumns().setAll(rSeed, rPop, rSurv, rCoop, rEnergy, rGen, rDiv);
        experimentResultTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        experimentResultTable.setPrefHeight(220);

        experimentCompareArea.setEditable(false);
        experimentCompareArea.setPrefHeight(180);
        experimentCompareArea.setStyle("-fx-control-inner-background: #0d1117; -fx-text-fill: #c9d1d9; -fx-font-family: 'Consolas', monospace; -fx-font-size: 11px;");

        Button exportExpCsvBtn = UiHelpers.styledButton("Export Stored Results CSV", "#30363d", "Export stored run results for selected experiment to CSV");
        exportExpCsvBtn.setOnAction(e -> exportSelectedExperimentCsv());

        VBox.setVgrow(experimentCompareArea, Priority.ALWAYS);

        VBox right = new VBox(8,
                new HBox(10, UiHelpers.sectionHeader("STORED EXPERIMENT RESULTS"), exportExpCsvBtn),
                experimentResultTable,
                UiHelpers.sectionHeader("AGGREGATE SUMMARY"),
                experimentCompareArea
        );
        right.setPadding(new Insets(8));

        SplitPane split = new SplitPane(left, right);
        split.setDividerPositions(0.38);
        return split;
    }

    public String saveCurrentSimulationSession() {
        if (repository == null || simulationSupplier == null) {
            statusLabel.setText("Database repository unavailable.");
            return null;
        }
        String name = sessionNameField.getText() == null || sessionNameField.getText().isBlank()
                ? "Lab Session"
                : sessionNameField.getText().trim();
        try {
            String sessionId;
            synchronized (simLock) {
                Simulation sim = simulationSupplier.get();
                sessionId = repository.saveSimulationSession(sim, name, AgentBehaviorMode.DECISION_ENGINE);
            }
            refreshAll();
            if (!sessions.isEmpty()) {
                sessionTable.getSelectionModel().selectFirst();
            }
            statusLabel.setText("Saved session '" + name + "' to SQLite.");
            return sessionId;
        } catch (Exception ex) {
            statusLabel.setText("DB Error: " + ex.getMessage());
            UiHelpers.showError("Failed to Save Session", ex.getMessage());
            return null;
        }
    }

    public void refreshAll() {
        if (repository == null) {
            statusLabel.setText("Database repository unavailable.");
            return;
        }
        try {
            sessions.setAll(repository.listSessions());
            experimentConfigs.setAll(repository.listExperimentConfigs());
            if (!sessions.isEmpty() && sessionTable.getSelectionModel().getSelectedItem() == null) {
                sessionTable.getSelectionModel().selectFirst();
            }
            if (!experimentConfigs.isEmpty() && experimentConfigTable.getSelectionModel().getSelectedItem() == null) {
                experimentConfigTable.getSelectionModel().selectFirst();
            }
            statusLabel.setText(String.format(Locale.US, "Loaded %d session(s), %d experiment(s).",
                    sessions.size(), experimentConfigs.size()));
        } catch (Exception ex) {
            statusLabel.setText("Database read error: " + ex.getMessage());
        }
    }

    private void loadMetricsForSession(PersistedSessionRecord session) {
        try {
            List<PersistedMetricRecord> metrics = repository.loadSessionMetrics(session.sessionId());
            sessionMetrics.setAll(metrics);

            List<XYChart.Data<Number, Number>> popData = new ArrayList<>(metrics.size());
            List<XYChart.Data<Number, Number>> coopData = new ArrayList<>(metrics.size());
            for (PersistedMetricRecord m : metrics) {
                popData.add(new XYChart.Data<>(m.tick(), m.totalPopulation()));
                coopData.add(new XYChart.Data<>(m.tick(), m.cooperationRate() * 100.0));
            }
            histPopSeries.getData().setAll(popData);
            histCoopSeries.getData().setAll(coopData);

            List<PersistedPopulationStatRecord> popStats = repository.loadPopulationStatistics(session.sessionId());
            if (popStats.isEmpty()) {
                popStatsArea.setText("No population statistics snapshot recorded for this session.");
            } else {
                PersistedPopulationStatRecord ps = popStats.get(popStats.size() - 1);
                popStatsArea.setText(String.format(Locale.US,
                        "Tick %d Mean Traits -> Agg=%.3f | Coop=%.3f | Soc=%.3f | Exp=%.3f | Risk=%.3f | Trust=%.3f%n"
                                + "Strategy Distribution: %s%nTrait-Survival Correlation: %s",
                        ps.tick(),
                        ps.meanAggression(), ps.meanCooperation(), ps.meanSociability(),
                        ps.meanExploration(), ps.meanRiskTolerance(), ps.meanTrustPropensity(),
                        ps.strategyDistributionJson(),
                        ps.traitSurvivalCorrelationJson()
                ));
            }
        } catch (Exception ex) {
            statusLabel.setText("Failed loading session metrics: " + ex.getMessage());
        }
    }

    private void loadResultsForExperiment(PersistedExperimentConfigRecord exp) {
        try {
            List<PersistedExperimentResultRecord> results = repository.loadExperimentResults(exp.experimentId());
            experimentResults.setAll(results);
            if (results.isEmpty()) {
                experimentCompareArea.setText("Experiment: " + exp.name() + "\nNo run results stored.");
                return;
            }
            double avgPop = results.stream().mapToInt(PersistedExperimentResultRecord::finalPopulation).average().orElse(0.0);
            double avgSurv = results.stream().mapToDouble(PersistedExperimentResultRecord::survivalRate).average().orElse(0.0);
            double avgCoop = results.stream().mapToDouble(PersistedExperimentResultRecord::cooperationRate).average().orElse(0.0);
            double avgDiv = results.stream().mapToDouble(PersistedExperimentResultRecord::populationDiversity).average().orElse(0.0);
            experimentCompareArea.setText(String.format(Locale.US,
                    "Experiment: %s (%s)%nDescription: %s%nRuns: %d | Duration: %d ticks | Behavior: %s%n"
                            + "Mean Final Pop: %.2f | Mean Survival: %.1f%% | Mean Coop: %.1f%% | Mean Diversity: %.3f",
                    exp.name(), exp.experimentId(), exp.description(),
                    results.size(), exp.durationTicks(), exp.behaviorMode(),
                    avgPop, avgSurv * 100.0, avgCoop * 100.0, avgDiv
            ));
        } catch (Exception ex) {
            statusLabel.setText("Failed loading experiment results: " + ex.getMessage());
        }
    }

    private void exportSelectedSessionCsv() {
        if (sessionMetrics.isEmpty()) {
            UiHelpers.showInfo("No Metrics", "Select a saved simulation session with stored metrics first.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Stored Session Metrics CSV");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files", "*.csv"));
        chooser.setInitialFileName("session_metrics.csv");
        File file = chooser.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
        if (file == null) return;
        try {
            DatabaseCsvExporter.exportStoredMetrics(sessionMetrics, file.toPath());
            statusLabel.setText("Exported stored session metrics to " + file.getName());
        } catch (Exception ex) {
            UiHelpers.showError("CSV Export Error", ex.getMessage());
        }
    }

    private void exportSelectedExperimentCsv() {
        if (experimentResults.isEmpty()) {
            UiHelpers.showInfo("No Experiment Results", "Select a saved experiment with stored results first.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Stored Experiment Results CSV");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files", "*.csv"));
        chooser.setInitialFileName("stored_experiment_results.csv");
        File file = chooser.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
        if (file == null) return;
        try {
            DatabaseCsvExporter.exportStoredExperimentResults(experimentResults, file.toPath());
            statusLabel.setText("Exported stored experiment results to " + file.getName());
        } catch (Exception ex) {
            UiHelpers.showError("CSV Export Error", ex.getMessage());
        }
    }

    public int getSessionCount() {
        return sessions.size();
    }

    public int getExperimentConfigCount() {
        return experimentConfigs.size();
    }
}
