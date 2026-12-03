package com.emergence.analytics;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Cross-experiment comparison report ranking and summarizing outcomes across experiments.
 */
public record ExperimentComparison(List<ExperimentSummary> experiments) {

    public ExperimentComparison {
        experiments = experiments == null
                ? List.of()
                : Collections.unmodifiableList(List.copyOf(experiments));
    }

    public ExperimentSummary highestSurvivalExperiment() {
        return experiments.stream()
                .max(Comparator.comparingDouble(e -> e.survivalRateStats().mean()))
                .orElse(null);
    }

    public ExperimentSummary highestPopulationExperiment() {
        return experiments.stream()
                .max(Comparator.comparingDouble(e -> e.finalPopulationStats().mean()))
                .orElse(null);
    }

    public ExperimentSummary highestCooperationExperiment() {
        return experiments.stream()
                .max(Comparator.comparingDouble(e -> e.cooperationRateStats().mean()))
                .orElse(null);
    }

    public ExperimentSummary highestDiversityExperiment() {
        return experiments.stream()
                .max(Comparator.comparingDouble(e -> e.diversityStats().mean()))
                .orElse(null);
    }

    public String formatComparisonTable() {
        if (experiments.isEmpty()) {
            return "No experiments to compare.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US,
                "%-28s | %4s | %9s | %9s | %8s | %8s | %7s%n",
                "Experiment", "Runs", "MeanPop", "Survival%", "Coop%", "AvgEnergy", "MaxGen"));
        sb.append("-".repeat(90)).append(System.lineSeparator());
        for (ExperimentSummary exp : experiments) {
            sb.append(String.format(Locale.US,
                    "%-28s | %4d | %9.2f | %8.2f%% | %7.2f%% | %9.2f | %7.2f%n",
                    truncate(exp.name(), 28),
                    exp.runCount(),
                    exp.finalPopulationStats().mean(),
                    exp.survivalRateStats().mean() * 100.0,
                    exp.cooperationRateStats().mean() * 100.0,
                    exp.averageEnergyStats().mean(),
                    exp.maxGenerationStats().mean()));
        }
        return sb.toString();
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() <= maxLen ? s : s.substring(0, maxLen - 3) + "...";
    }
}
