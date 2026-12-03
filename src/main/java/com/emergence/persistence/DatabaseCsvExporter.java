package com.emergence.persistence;

import com.emergence.analytics.CsvExporter;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Exports SQLite-persisted historical metrics and experiment results to CSV files.
 */
public final class DatabaseCsvExporter {

    private DatabaseCsvExporter() {
    }

    public static void exportStoredMetrics(List<PersistedMetricRecord> records, Path outputPath) throws IOException {
        Objects.requireNonNull(records, "records must not be null");
        Objects.requireNonNull(outputPath, "outputPath must not be null");
        prepareParent(outputPath);

        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            writer.write("id,sessionId,tick,totalPopulation,totalBirths,totalDeaths,"
                    + "birthRate,deathRate,survivalRate,averageEnergy,averageHealth,averageAge,"
                    + "resourcesAvailable,resourcesConsumed,cooperationRate,defectionRate,averagePayoff,"
                    + "activeGroups,groupsFormed,groupsDissolved,networkDensity,averageTrust,"
                    + "maxGeneration,averageGeneration,populationDiversity");
            writer.newLine();

            for (PersistedMetricRecord r : records) {
                writer.write(String.format(Locale.US,
                        "%d,%s,%d,%d,%d,%d,%.6f,%.6f,%.6f,%.4f,%.4f,%.4f,%.4f,%.4f,%.6f,%.6f,%.4f,%d,%d,%d,%.6f,%.6f,%d,%.4f,%.6f",
                        r.id(),
                        CsvExporter.escapeCsv(r.sessionId()),
                        r.tick(),
                        r.totalPopulation(),
                        r.totalBirths(),
                        r.totalDeaths(),
                        r.birthRate(),
                        r.deathRate(),
                        r.survivalRate(),
                        r.averageEnergy(),
                        r.averageHealth(),
                        r.averageAge(),
                        r.resourcesAvailable(),
                        r.resourcesConsumed(),
                        r.cooperationRate(),
                        r.defectionRate(),
                        r.averagePayoff(),
                        r.activeGroups(),
                        r.groupsFormed(),
                        r.groupsDissolved(),
                        r.networkDensity(),
                        r.averageTrust(),
                        r.maxGeneration(),
                        r.averageGeneration(),
                        r.populationDiversity()));
                writer.newLine();
            }
        }
    }

    public static void exportStoredExperimentResults(List<PersistedExperimentResultRecord> records, Path outputPath)
            throws IOException {
        Objects.requireNonNull(records, "records must not be null");
        Objects.requireNonNull(outputPath, "outputPath must not be null");
        prepareParent(outputPath);

        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            writer.write("runId,experimentId,sessionId,seed,durationTicks,executionTimeMs,"
                    + "finalPopulation,survivalRate,populationGrowthRate,cooperationRate,"
                    + "averageEnergy,maxGeneration,populationDiversity,totalResourcesConsumed,recordedAt");
            writer.newLine();

            for (PersistedExperimentResultRecord r : records) {
                writer.write(String.format(Locale.US,
                        "%s,%s,%s,%d,%d,%d,%d,%.6f,%.6f,%.6f,%.4f,%d,%.6f,%.4f,%s",
                        CsvExporter.escapeCsv(r.runId()),
                        CsvExporter.escapeCsv(r.experimentId()),
                        CsvExporter.escapeCsv(r.sessionId()),
                        r.seed(),
                        r.durationTicks(),
                        r.executionTimeMs(),
                        r.finalPopulation(),
                        r.survivalRate(),
                        r.populationGrowthRate(),
                        r.cooperationRate(),
                        r.averageEnergy(),
                        r.maxGeneration(),
                        r.populationDiversity(),
                        r.totalResourcesConsumed(),
                        CsvExporter.escapeCsv(r.recordedAt())));
                writer.newLine();
            }
        }
    }

    private static void prepareParent(Path outputPath) throws IOException {
        Path parent = outputPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }
}
