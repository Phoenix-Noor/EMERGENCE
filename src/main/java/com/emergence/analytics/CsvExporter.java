package com.emergence.analytics;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Exports analytics time-series, experiment run results, and experiment comparisons to RFC 4180 CSV files.
 */
public final class CsvExporter {

    private CsvExporter() {
    }

    public static void exportRunHistory(ExperimentRunResult result, Path outputPath) throws IOException {
        Objects.requireNonNull(result, "result must not be null");
        exportMetricsHistory(result.history(), outputPath);
    }

    public static void exportMetricsHistory(List<MetricsSnapshot> history, Path outputPath) throws IOException {
        Objects.requireNonNull(history, "history must not be null");
        Objects.requireNonNull(outputPath, "outputPath must not be null");
        prepareParentDir(outputPath);

        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            writer.write("tick,totalPopulation,totalBirths,totalDeaths,intervalBirths,intervalDeaths,"
                    + "birthRate,deathRate,survivalRate,averageEnergy,averageHealth,averageAge,"
                    + "totalResourcesAvailable,totalResourcesConsumed,intervalResourcesConsumed,"
                    + "cooperationRate,defectionRate,averagePayoff,activeGroupCount,"
                    + "totalGroupsFormed,totalGroupsDissolved,averageGroupSize,averageGroupCohesion,"
                    + "socialNetworkDensity,averageTrust,maxGeneration,averageGeneration,populationDiversity,"
                    + "meanAggression,meanCooperation,meanSociability,meanExploration,meanRiskTolerance,meanTrustPropensity");
            writer.newLine();

            for (MetricsSnapshot s : history) {
                writer.write(String.format(Locale.US,
                        "%d,%d,%d,%d,%d,%d,%.6f,%.6f,%.6f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,"
                                + "%.6f,%.6f,%.4f,%d,%d,%d,%.4f,%.4f,%.6f,%.6f,%d,%.4f,%.6f,"
                                + "%.6f,%.6f,%.6f,%.6f,%.6f,%.6f",
                        s.tick(),
                        s.totalPopulation(),
                        s.totalBirths(),
                        s.totalDeaths(),
                        s.intervalBirths(),
                        s.intervalDeaths(),
                        s.birthRate(),
                        s.deathRate(),
                        s.survivalRate(),
                        s.averageEnergy(),
                        s.averageHealth(),
                        s.averageAge(),
                        s.totalResourcesAvailable(),
                        s.totalResourcesConsumed(),
                        s.intervalResourcesConsumed(),
                        s.cooperationRate(),
                        s.defectionRate(),
                        s.averagePayoff(),
                        s.activeGroupCount(),
                        s.totalGroupsFormed(),
                        s.totalGroupsDissolved(),
                        s.averageGroupSize(),
                        s.averageGroupCohesion(),
                        s.socialNetworkDensity(),
                        s.averageTrust(),
                        s.maxGeneration(),
                        s.averageGeneration(),
                        s.populationDiversity(),
                        s.meanTraits().aggression(),
                        s.meanTraits().cooperation(),
                        s.meanTraits().sociability(),
                        s.meanTraits().exploration(),
                        s.meanTraits().riskTolerance(),
                        s.meanTraits().trustPropensity()));
                writer.newLine();
            }
        }
    }

    public static void exportExperimentRuns(ExperimentSummary summary, Path outputPath) throws IOException {
        Objects.requireNonNull(summary, "summary must not be null");
        Objects.requireNonNull(outputPath, "outputPath must not be null");
        prepareParentDir(outputPath);

        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            writer.write("experimentId,experimentName,runId,seed,durationTicks,executionTimeMs,"
                    + "behaviorMode,initialPopulation,mutationRate,resourceDensity,finalPopulation,"
                    + "totalBirths,totalDeaths,survivalRate,populationGrowthRate,averageEnergy,"
                    + "totalResourcesConsumed,cooperationRate,defectionRate,activeGroups,maxGeneration,populationDiversity");
            writer.newLine();

            for (ExperimentRunResult run : summary.runs()) {
                MetricsSnapshot s = run.finalSnapshot();
                writer.write(String.format(Locale.US,
                        "%s,%s,%s,%d,%d,%d,%s,%d,%.4f,%.4f,%d,%d,%d,%.6f,%.6f,%.4f,%.4f,%.6f,%.6f,%d,%d,%.6f",
                        escapeCsv(run.experimentId()),
                        escapeCsv(run.experimentName()),
                        escapeCsv(run.runId()),
                        run.seed(),
                        run.durationTicks(),
                        run.executionTimeMillis(),
                        escapeCsv(run.behaviorMode().name()),
                        run.config().getInitialPopulation(),
                        run.config().getMutationRate(),
                        run.config().getInitialFoodCellDensity(),
                        s.totalPopulation(),
                        s.totalBirths(),
                        s.totalDeaths(),
                        s.survivalRate(),
                        run.populationGrowthRate(),
                        s.averageEnergy(),
                        s.totalResourcesConsumed(),
                        s.cooperationRate(),
                        s.defectionRate(),
                        s.activeGroupCount(),
                        s.maxGeneration(),
                        s.populationDiversity()));
                writer.newLine();
            }
        }
    }

    public static void exportComparison(ExperimentComparison comparison, Path outputPath) throws IOException {
        Objects.requireNonNull(comparison, "comparison must not be null");
        Objects.requireNonNull(outputPath, "outputPath must not be null");
        prepareParentDir(outputPath);

        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            writer.write("experimentId,name,runCount,durationTicks,"
                    + "meanFinalPop,stdFinalPop,meanSurvivalRate,stdSurvivalRate,"
                    + "meanCooperationRate,meanAverageEnergy,meanMaxGeneration,meanDiversity,meanResourcesConsumed");
            writer.newLine();

            for (ExperimentSummary exp : comparison.experiments()) {
                writer.write(String.format(Locale.US,
                        "%s,%s,%d,%d,%.4f,%.4f,%.6f,%.6f,%.6f,%.4f,%.4f,%.6f,%.4f",
                        escapeCsv(exp.experimentId()),
                        escapeCsv(exp.name()),
                        exp.runCount(),
                        exp.durationTicks(),
                        exp.finalPopulationStats().mean(),
                        exp.finalPopulationStats().standardDeviation(),
                        exp.survivalRateStats().mean(),
                        exp.survivalRateStats().standardDeviation(),
                        exp.cooperationRateStats().mean(),
                        exp.averageEnergyStats().mean(),
                        exp.maxGenerationStats().mean(),
                        exp.diversityStats().mean(),
                        exp.resourcesConsumedStats().mean()));
                writer.newLine();
            }
        }
    }

    private static void prepareParentDir(Path outputPath) throws IOException {
        Path parent = outputPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }

    public static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"")
                || value.contains("\n") || value.contains("\r");
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
