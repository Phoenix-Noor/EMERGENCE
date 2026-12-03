package com.emergence.analytics;

import com.emergence.agent.AgentSurvivalRecord;
import com.emergence.core.Simulation;
import com.emergence.core.SimulationConfig;
import com.emergence.decision.AgentStrategy;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Headless experiment execution engine supporting single runs, multi-seed sweeps,
 * parameter comparison batches, and full statistical summarization without JavaFX.
 */
public final class ExperimentRunner {

    public ExperimentRunResult runSingle(ExperimentConfig experimentConfig, long seed) {
        Objects.requireNonNull(experimentConfig, "experimentConfig must not be null");
        return runSingle(experimentConfig, seed, experimentConfig.getBehaviorMode()::createStrategy);
    }

    public ExperimentRunResult runSingle(
            ExperimentConfig experimentConfig,
            long seed,
            Supplier<AgentStrategy> strategySupplier
    ) {
        return runSingle(experimentConfig, seed, strategySupplier, () -> false);
    }

    public ExperimentRunResult runSingle(
            ExperimentConfig experimentConfig,
            long seed,
            Supplier<AgentStrategy> strategySupplier,
            BooleanSupplier isCancelled
    ) {
        Objects.requireNonNull(experimentConfig, "experimentConfig must not be null");
        Objects.requireNonNull(strategySupplier, "strategySupplier must not be null");
        Objects.requireNonNull(isCancelled, "isCancelled must not be null");
        experimentConfig.validate();

        if (isCancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Experiment run cancelled before start");
        }

        SimulationConfig runConfig = experimentConfig.createRunConfig(seed);
        AgentStrategy strategy = Objects.requireNonNull(strategySupplier.get(), "strategy must not be null");

        long startNanos = System.nanoTime();
        Simulation simulation = new Simulation(runConfig, strategy);
        for (int t = 0; t < experimentConfig.getDurationTicks(); t++) {
            if (isCancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Experiment run cancelled at tick " + t);
            }
            simulation.stepTick();
        }
        long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L;

        AnalyticsEngine analytics = simulation.getAnalyticsEngine();
        MetricsSnapshot finalSnapshot = analytics.sampleNow(simulation.getContext());
        List<MetricsSnapshot> history = analytics.getHistory();
        List<AgentSurvivalRecord> allRecords = simulation.getContext().getAllAgentSurvivalRecords();

        return new ExperimentRunResult(
                UUID.randomUUID().toString(),
                experimentConfig.getExperimentId(),
                experimentConfig.getName(),
                seed,
                experimentConfig.getDurationTicks(),
                elapsedMillis,
                runConfig,
                experimentConfig.getBehaviorMode(),
                finalSnapshot,
                analytics.getPopulationGrowthRate(),
                StatisticalAnalyzer.analyzeAgentTraitsFromRecords(allRecords),
                StatisticalAnalyzer.correlateTraitsWithSurvival(allRecords),
                StatisticalAnalyzer.analyzeStrategyEffectiveness(allRecords),
                StatisticalAnalyzer.analyzeEvolutionaryTrends(allRecords),
                history,
                allRecords
        );
    }

    public ExperimentSummary runExperiment(ExperimentConfig experimentConfig) {
        return runExperiment(experimentConfig, null);
    }

    public ExperimentSummary runExperiment(
            ExperimentConfig experimentConfig,
            BiConsumer<Integer, Integer> progressListener
    ) {
        return runExperiment(experimentConfig, progressListener, () -> false);
    }

    public ExperimentSummary runExperiment(
            ExperimentConfig experimentConfig,
            BiConsumer<Integer, Integer> progressListener,
            BooleanSupplier isCancelled
    ) {
        Objects.requireNonNull(experimentConfig, "experimentConfig must not be null");
        Objects.requireNonNull(isCancelled, "isCancelled must not be null");
        experimentConfig.validate();

        List<Long> seeds = experimentConfig.getSeeds();
        List<ExperimentRunResult> runs = new ArrayList<>(seeds.size());
        for (int i = 0; i < seeds.size(); i++) {
            if (isCancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Experiment cancelled");
            }
            runs.add(runSingle(experimentConfig, seeds.get(i), experimentConfig.getBehaviorMode()::createStrategy, isCancelled));
            if (progressListener != null) {
                progressListener.accept(i + 1, seeds.size());
            }
        }
        return summarizeRuns(experimentConfig, runs);
    }

    public ExperimentSummary runExperiment(SimulationExperiment experiment) {
        Objects.requireNonNull(experiment, "experiment must not be null");
        return runExperiment(experiment.getConfig());
    }

    public ExperimentComparison runBatch(List<ExperimentConfig> configs) {
        return runBatch(configs, null, () -> false);
    }

    public ExperimentComparison runBatch(
            List<ExperimentConfig> configs,
            BiConsumer<Integer, Integer> progressListener,
            BooleanSupplier isCancelled
    ) {
        Objects.requireNonNull(configs, "configs must not be null");
        Objects.requireNonNull(isCancelled, "isCancelled must not be null");
        int totalRuns = configs.stream().mapToInt(c -> c.getSeeds().size()).sum();
        int[] completedRuns = {0};
        List<ExperimentSummary> summaries = new ArrayList<>(configs.size());
        for (ExperimentConfig cfg : configs) {
            summaries.add(runExperiment(cfg, (done, total) -> {
                completedRuns[0]++;
                if (progressListener != null) {
                    progressListener.accept(completedRuns[0], Math.max(1, totalRuns));
                }
            }, isCancelled));
        }
        return new ExperimentComparison(summaries);
    }

    public ExperimentComparison compare(List<ExperimentSummary> summaries) {
        return new ExperimentComparison(summaries);
    }

    public static ExperimentSummary summarizeRuns(ExperimentConfig config, List<ExperimentRunResult> runs) {
        Objects.requireNonNull(config, "config must not be null");
        Objects.requireNonNull(runs, "runs must not be null");

        int n = runs.size();
        double[] pops = new double[n];
        double[] survival = new double[n];
        double[] coop = new double[n];
        double[] energy = new double[n];
        double[] maxGen = new double[n];
        double[] diversity = new double[n];
        double[] consumed = new double[n];
        double[] growth = new double[n];

        for (int i = 0; i < n; i++) {
            ExperimentRunResult r = runs.get(i);
            MetricsSnapshot s = r.finalSnapshot();
            pops[i] = s.totalPopulation();
            survival[i] = s.survivalRate();
            coop[i] = s.cooperationRate();
            energy[i] = s.averageEnergy();
            maxGen[i] = s.maxGeneration();
            diversity[i] = s.populationDiversity();
            consumed[i] = s.totalResourcesConsumed();
            growth[i] = r.populationGrowthRate();
        }

        return new ExperimentSummary(
                config.getExperimentId(),
                config.getName(),
                config.getDescription(),
                n,
                config.getDurationTicks(),
                config.copy(),
                StatisticalAnalyzer.summarize(pops),
                StatisticalAnalyzer.summarize(survival),
                StatisticalAnalyzer.summarize(coop),
                StatisticalAnalyzer.summarize(energy),
                StatisticalAnalyzer.summarize(maxGen),
                StatisticalAnalyzer.summarize(diversity),
                StatisticalAnalyzer.summarize(consumed),
                StatisticalAnalyzer.summarize(growth),
                runs
        );
    }
}
