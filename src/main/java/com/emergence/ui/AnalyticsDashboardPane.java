package com.emergence.ui;

import com.emergence.agent.AgentSurvivalRecord;
import com.emergence.agent.AgentTraits;
import com.emergence.analytics.AnalyticsEngine;
import com.emergence.analytics.MetricsSnapshot;
import com.emergence.analytics.StatisticalAnalyzer;
import com.emergence.analytics.StatisticalSummary;
import com.emergence.analytics.StrategyEffectiveness;
import com.emergence.analytics.TraitCorrelationReport;
import com.emergence.core.Simulation;
import com.emergence.game.StrategyType;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Live scientific analytics dashboard displaying real-time time-series charts,
 * distributions, survival statistics, and statistical correlations from {@link AnalyticsEngine}
 * and {@link StatisticalAnalyzer}.
 */
public final class AnalyticsDashboardPane extends ScrollPane {

    private static final int MAX_CHART_POINTS = 120;

    // KPI Cards
    private final Label kpiPop = new Label("0");
    private final Label kpiSurvival = new Label("0.0%");
    private final Label kpiGrowth = new Label("0.0%");
    private final Label kpiBirthDeath = new Label("0 / 0");
    private final Label kpiCoop = new Label("0.0%");
    private final Label kpiDiversity = new Label("0.000");
    private final Label kpiMaxGen = new Label("1");
    private final Label kpiGroupsSocial = new Label("0 grp / 0.50 trust");

    // Time-series charts & series
    private final XYChart.Series<Number, Number> popSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> birthRateSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> deathRateSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> resAvailSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> resConsumedSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> avgEnergySeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> avgHealthSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> coopSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> defectSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> diversitySeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> maxGenSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> avgGenSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> groupsSeries = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> avgTrustSeries = new XYChart.Series<>();

    // Distributions
    private final XYChart.Series<String, Number> strategySeries = new XYChart.Series<>();
    private final XYChart.Series<String, Number> traitSeries = new XYChart.Series<>();

    // Statistical summaries & survival tables
    private final Label statisticalSummaryLabel = new Label("Run simulation to compute statistical summaries.");
    private final TableView<StrategyEffectiveness> strategyTable = new TableView<>();

    private long lastRenderedTick = -1L;
    private long lastRenderWallNanos = 0L;

    public AnalyticsDashboardPane() {
        setFitToWidth(true);
        setPadding(new Insets(12));

        VBox content = new VBox(14);
        content.setPadding(new Insets(4));

        FlowPane kpiRow = new FlowPane(10, 10,
                UiHelpers.kpiCard("POPULATION", kpiPop),
                UiHelpers.kpiCard("SURVIVAL RATE", kpiSurvival),
                UiHelpers.kpiCard("GROWTH RATE", kpiGrowth),
                UiHelpers.kpiCard("BIRTHS / DEATHS", kpiBirthDeath),
                UiHelpers.kpiCard("COOPERATION", kpiCoop),
                UiHelpers.kpiCard("DIVERSITY", kpiDiversity),
                UiHelpers.kpiCard("MAX GENERATION", kpiMaxGen),
                UiHelpers.kpiCard("SWARM & TRUST", kpiGroupsSocial)
        );

        GridPane chartGrid = createTwoColumnGrid();

        popSeries.setName("Population");
        LineChart<Number, Number> popChart = createLineChart("Population Over Time", "Tick", "Agents", List.of(popSeries));

        birthRateSeries.setName("Birth Rate");
        deathRateSeries.setName("Death Rate");
        LineChart<Number, Number> birthDeathChart = createLineChart("Birth & Death Rates", "Tick", "Per-Capita/Tick", List.of(birthRateSeries, deathRateSeries));

        resAvailSeries.setName("Available");
        resConsumedSeries.setName("Consumed (Total)");
        LineChart<Number, Number> resourceChart = createLineChart("Resource Availability & Consumption", "Tick", "Units", List.of(resAvailSeries, resConsumedSeries));

        avgEnergySeries.setName("Avg Energy");
        avgHealthSeries.setName("Avg Health");
        LineChart<Number, Number> vitalsChart = createLineChart("Average Agent Energy & Health", "Tick", "Level", List.of(avgEnergySeries, avgHealthSeries));

        coopSeries.setName("Cooperation %");
        defectSeries.setName("Defection %");
        LineChart<Number, Number> gameChart = createLineChart("Cooperation vs Defection Rates", "Tick", "Percent", List.of(coopSeries, defectSeries));

        diversitySeries.setName("Trait Diversity");
        LineChart<Number, Number> diversityChart = createLineChart("Population Diversity", "Tick", "Mean StdDev", List.of(diversitySeries));

        maxGenSeries.setName("Max Gen");
        avgGenSeries.setName("Avg Gen");
        LineChart<Number, Number> genChart = createLineChart("Generation Progression", "Tick", "Generation", List.of(maxGenSeries, avgGenSeries));

        groupsSeries.setName("Active Groups");
        avgTrustSeries.setName("Avg Trust (x10)");
        LineChart<Number, Number> socialChart = createLineChart("Group Formation & Social Trust", "Tick", "Value", List.of(groupsSeries, avgTrustSeries));

        strategySeries.setName("Living Agents");
        BarChart<String, Number> strategyChart = createBarChart("Strategy Distribution", "Strategy", "Count", strategySeries);

        traitSeries.setName("Population Mean");
        BarChart<String, Number> traitChart = createBarChart("Genetic Trait Distribution", "Trait", "Mean [0-1]", traitSeries);

        chartGrid.add(popChart, 0, 0);
        chartGrid.add(birthDeathChart, 1, 0);
        chartGrid.add(resourceChart, 0, 1);
        chartGrid.add(vitalsChart, 1, 1);
        chartGrid.add(gameChart, 0, 2);
        chartGrid.add(strategyChart, 1, 2);
        chartGrid.add(traitChart, 0, 3);
        chartGrid.add(diversityChart, 1, 3);
        chartGrid.add(genChart, 0, 4);
        chartGrid.add(socialChart, 1, 4);

        VBox statsCard = buildSurvivalStatsCard();
        content.getChildren().addAll(
                UiHelpers.sectionHeader("LIVE ANALYTICS OVERVIEW"),
                kpiRow,
                chartGrid,
                statsCard
        );

        setContent(content);
    }

    @SuppressWarnings("unchecked")
    private VBox buildSurvivalStatsCard() {
        statisticalSummaryLabel.setWrapText(true);
        statisticalSummaryLabel.setStyle("-fx-text-fill: #c9d1d9; -fx-font-family: 'Consolas', monospace; -fx-font-size: 11px;");

        TableColumn<StrategyEffectiveness, String> colStrat = new TableColumn<>("Strategy");
        colStrat.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().strategyType().getDisplayName()));

        TableColumn<StrategyEffectiveness, String> colCount = new TableColumn<>("Cohort");
        colCount.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().agentCount())));

        TableColumn<StrategyEffectiveness, String> colAlive = new TableColumn<>("Alive");
        colAlive.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().survivingCount())));

        TableColumn<StrategyEffectiveness, String> colSurv = new TableColumn<>("Survival %");
        colSurv.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f%%", c.getValue().survivalRate() * 100.0)));

        TableColumn<StrategyEffectiveness, String> colAge = new TableColumn<>("Mean Age");
        colAge.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f", c.getValue().meanAge())));

        TableColumn<StrategyEffectiveness, String> colEnergy = new TableColumn<>("Mean Energy");
        colEnergy.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.1f", c.getValue().meanEnergy())));

        TableColumn<StrategyEffectiveness, String> colOffspring = new TableColumn<>("Mean Offspring");
        colOffspring.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.US, "%.2f", c.getValue().meanOffspringCount())));

        strategyTable.getColumns().setAll(colStrat, colCount, colAlive, colSurv, colAge, colEnergy, colOffspring);
        strategyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        strategyTable.setPrefHeight(205);

        VBox box = new VBox(8,
                UiHelpers.sectionHeader("STATISTICAL SUMMARY, TRAIT-SURVIVAL CORRELATION & STRATEGY EFFECTIVENESS"),
                statisticalSummaryLabel,
                strategyTable
        );
        box.getStyleClass().add("card-panel");
        return box;
    }

    public void refresh(Simulation simulation, boolean force) {
        if (simulation == null) {
            return;
        }
        long nowNanos = System.nanoTime();
        AnalyticsEngine analytics = simulation.getAnalyticsEngine();
        MetricsSnapshot latest = analytics.getLatestSnapshot();
        long currentTick = latest != null ? latest.tick() : -1L;

        if (!force && currentTick == lastRenderedTick) {
            return;
        }
        if (!force && (nowNanos - lastRenderWallNanos) < 200_000_000L) {
            return;
        }
        lastRenderedTick = currentTick;
        lastRenderWallNanos = nowNanos;

        List<MetricsSnapshot> fullHistory = analytics.getHistory();
        if (fullHistory.isEmpty() || latest == null) {
            clearDisplay();
            return;
        }

        double growth = analytics.getPopulationGrowthRate();
        kpiPop.setText(String.valueOf(latest.totalPopulation()));
        kpiSurvival.setText(String.format(Locale.US, "%.1f%%", latest.survivalRate() * 100.0));
        kpiGrowth.setText(String.format(Locale.US, "%+.1f%%", growth * 100.0));
        kpiBirthDeath.setText(latest.totalBirths() + " / " + latest.totalDeaths());
        kpiCoop.setText(String.format(Locale.US, "%.1f%%", latest.cooperationRate() * 100.0));
        kpiDiversity.setText(String.format(Locale.US, "%.3f", latest.populationDiversity()));
        kpiMaxGen.setText(String.valueOf(latest.maxGeneration()));
        kpiGroupsSocial.setText(String.format(Locale.US, "%d grp / %.2f trust",
                latest.activeGroupCount(), latest.averageTrust()));

        int fromIdx = Math.max(0, fullHistory.size() - MAX_CHART_POINTS);
        List<MetricsSnapshot> window = fullHistory.subList(fromIdx, fullHistory.size());

        List<XYChart.Data<Number, Number>> pops = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> births = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> deaths = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> resAvail = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> resCons = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> energies = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> healths = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> coops = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> defects = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> divs = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> maxGens = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> avgGens = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> grps = new ArrayList<>(window.size());
        List<XYChart.Data<Number, Number>> trusts = new ArrayList<>(window.size());

        for (MetricsSnapshot s : window) {
            long t = s.tick();
            pops.add(new XYChart.Data<>(t, s.totalPopulation()));
            births.add(new XYChart.Data<>(t, s.birthRate()));
            deaths.add(new XYChart.Data<>(t, s.deathRate()));
            resAvail.add(new XYChart.Data<>(t, s.totalResourcesAvailable()));
            resCons.add(new XYChart.Data<>(t, s.totalResourcesConsumed()));
            energies.add(new XYChart.Data<>(t, s.averageEnergy()));
            healths.add(new XYChart.Data<>(t, s.averageHealth()));
            coops.add(new XYChart.Data<>(t, s.cooperationRate() * 100.0));
            defects.add(new XYChart.Data<>(t, s.defectionRate() * 100.0));
            divs.add(new XYChart.Data<>(t, s.populationDiversity()));
            maxGens.add(new XYChart.Data<>(t, s.maxGeneration()));
            avgGens.add(new XYChart.Data<>(t, s.averageGeneration()));
            grps.add(new XYChart.Data<>(t, s.activeGroupCount()));
            trusts.add(new XYChart.Data<>(t, s.averageTrust() * 10.0));
        }

        popSeries.getData().setAll(pops);
        birthRateSeries.getData().setAll(births);
        deathRateSeries.getData().setAll(deaths);
        resAvailSeries.getData().setAll(resAvail);
        resConsumedSeries.getData().setAll(resCons);
        avgEnergySeries.getData().setAll(energies);
        avgHealthSeries.getData().setAll(healths);
        coopSeries.getData().setAll(coops);
        defectSeries.getData().setAll(defects);
        diversitySeries.getData().setAll(divs);
        maxGenSeries.getData().setAll(maxGens);
        avgGenSeries.getData().setAll(avgGens);
        groupsSeries.getData().setAll(grps);
        avgTrustSeries.getData().setAll(trusts);

        List<XYChart.Data<String, Number>> stratBars = new ArrayList<>();
        for (StrategyType type : StrategyType.values()) {
            long cnt = latest.strategyDistribution().getOrDefault(type, 0L);
            stratBars.add(new XYChart.Data<>(shortStrategyName(type), cnt));
        }
        strategySeries.getData().setAll(stratBars);

        AgentTraits mt = latest.meanTraits();
        traitSeries.getData().setAll(List.of(
                new XYChart.Data<>("Aggression", mt.aggression()),
                new XYChart.Data<>("Cooperation", mt.cooperation()),
                new XYChart.Data<>("Sociability", mt.sociability()),
                new XYChart.Data<>("Exploration", mt.exploration()),
                new XYChart.Data<>("Risk Tol.", mt.riskTolerance()),
                new XYChart.Data<>("Trust Prop.", mt.trustPropensity())
        ));

        List<AgentSurvivalRecord> allRecords = simulation.getContext().getAllAgentSurvivalRecords();
        StatisticalSummary popSummary = StatisticalAnalyzer.summarize(analytics.getPopulationTimeSeries());
        TraitCorrelationReport corr = StatisticalAnalyzer.correlateTraitsWithSurvival(allRecords);
        Map<StrategyType, StrategyEffectiveness> stratEff = StatisticalAnalyzer.analyzeStrategyEffectiveness(allRecords);

        statisticalSummaryLabel.setText(String.format(Locale.US,
                "Population History (n=%d): mean=%.2f | median=%.1f | std=%.2f | min=%.0f | max=%.0f%n"
                        + "Groups Formed/Dissolved: %d / %d | Avg Size: %.2f | Avg Cohesion: %.2f | Net Density: %.4f%n"
                        + "Trait-Survival Correlation (n=%d): Agg=%+.3f | Coop=%+.3f | Soc=%+.3f | Exp=%+.3f | Risk=%+.3f | Trust=%+.3f",
                popSummary.count(), popSummary.mean(), popSummary.median(), popSummary.standardDeviation(),
                popSummary.min(), popSummary.max(),
                latest.totalGroupsFormed(), latest.totalGroupsDissolved(), latest.averageGroupSize(),
                latest.averageGroupCohesion(), latest.socialNetworkDensity(),
                corr.sampleSize(), corr.aggression(), corr.cooperation(), corr.sociability(),
                corr.exploration(), corr.riskTolerance(), corr.trustPropensity()
        ));

        strategyTable.setItems(FXCollections.observableArrayList(stratEff.values()));
    }

    private void clearDisplay() {
        kpiPop.setText("0");
        kpiSurvival.setText("0.0%");
        kpiGrowth.setText("0.0%");
        kpiBirthDeath.setText("0 / 0");
        kpiCoop.setText("0.0%");
        kpiDiversity.setText("0.000");
        kpiMaxGen.setText("0");
        kpiGroupsSocial.setText("0 grp / 0.50 trust");
        popSeries.getData().clear();
        birthRateSeries.getData().clear();
        deathRateSeries.getData().clear();
        resAvailSeries.getData().clear();
        resConsumedSeries.getData().clear();
        avgEnergySeries.getData().clear();
        avgHealthSeries.getData().clear();
        coopSeries.getData().clear();
        defectSeries.getData().clear();
        diversitySeries.getData().clear();
        maxGenSeries.getData().clear();
        avgGenSeries.getData().clear();
        groupsSeries.getData().clear();
        avgTrustSeries.getData().clear();
        strategySeries.getData().clear();
        traitSeries.getData().clear();
        statisticalSummaryLabel.setText("No metrics recorded yet.");
        strategyTable.getItems().clear();
    }

    private static GridPane createTwoColumnGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        c1.setHgrow(Priority.ALWAYS);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        c2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(c1, c2);
        return grid;
    }

    private static LineChart<Number, Number> createLineChart(
            String title,
            String xLabel,
            String yLabel,
            List<XYChart.Series<Number, Number>> seriesList
    ) {
        NumberAxis xAxis = new NumberAxis();
        xAxis.setLabel(xLabel);
        xAxis.setForceZeroInRange(false);
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel(yLabel);

        LineChart<Number, Number> chart = new LineChart<>(xAxis, yAxis);
        chart.setTitle(title);
        chart.setAnimated(false);
        chart.setCreateSymbols(false);
        chart.setPrefHeight(225);
        chart.setMinHeight(200);
        chart.getData().addAll(seriesList);
        return chart;
    }

    private static BarChart<String, Number> createBarChart(
            String title,
            String xLabel,
            String yLabel,
            XYChart.Series<String, Number> series
    ) {
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel(xLabel);
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel(yLabel);

        BarChart<String, Number> chart = new BarChart<>(xAxis, yAxis);
        chart.setTitle(title);
        chart.setAnimated(false);
        chart.setLegendVisible(false);
        chart.setPrefHeight(225);
        chart.setMinHeight(200);
        chart.getData().add(series);
        return chart;
    }

    private static String shortStrategyName(StrategyType type) {
        return switch (type) {
            case ALWAYS_COOPERATE -> "AlwCoop";
            case ALWAYS_DEFECT -> "AlwDef";
            case TIT_FOR_TAT -> "Tit4Tat";
            case RANDOM -> "Random";
            case CONDITIONAL_COOPERATION -> "CondCoop";
            case RESOURCE_MAXIMIZER -> "ResMax";
        };
    }
}
