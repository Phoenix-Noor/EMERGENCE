package com.emergence.analytics;

import com.emergence.core.SimulationConfig;
import com.emergence.game.StrategyType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable-style configuration for a reproducible multi-run simulation experiment.
 */
public final class ExperimentConfig {

    private String experimentId;
    private String name;
    private String description;
    private int durationTicks = 200;
    private List<Long> seeds = new ArrayList<>(List.of(42L));
    private SimulationConfig baseConfig = new SimulationConfig();
    private AgentBehaviorMode behaviorMode = AgentBehaviorMode.DECISION_ENGINE;

    public ExperimentConfig() {
        this.experimentId = UUID.randomUUID().toString();
        this.name = "Unnamed Experiment";
        this.description = "";
    }

    public ExperimentConfig(String name, String description, int durationTicks, SimulationConfig baseConfig) {
        this();
        setName(name);
        setDescription(description);
        setDurationTicks(durationTicks);
        setBaseConfig(baseConfig);
    }

    public String getExperimentId() { return experimentId; }
    public void setExperimentId(String experimentId) {
        this.experimentId = (experimentId == null || experimentId.isBlank())
                ? UUID.randomUUID().toString()
                : experimentId;
    }

    public String getName() { return name; }
    public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Experiment name must not be blank");
        }
        this.name = name;
    }

    public String getDescription() { return description; }
    public void setDescription(String description) {
        this.description = description != null ? description : "";
    }

    public int getDurationTicks() { return durationTicks; }
    public void setDurationTicks(int durationTicks) {
        if (durationTicks <= 0) {
            throw new IllegalArgumentException("durationTicks must be positive");
        }
        this.durationTicks = durationTicks;
    }

    public List<Long> getSeeds() {
        return Collections.unmodifiableList(seeds);
    }

    public void setSeeds(List<Long> seeds) {
        Objects.requireNonNull(seeds, "seeds must not be null");
        if (seeds.isEmpty()) {
            throw new IllegalArgumentException("At least one random seed is required");
        }
        this.seeds = new ArrayList<>(seeds);
    }

    public ExperimentConfig withSeedRange(long startSeed, int runCount) {
        if (runCount <= 0) {
            throw new IllegalArgumentException("runCount must be positive");
        }
        List<Long> range = new ArrayList<>(runCount);
        for (int i = 0; i < runCount; i++) {
            range.add(startSeed + i);
        }
        this.seeds = range;
        return this;
    }

    public SimulationConfig getBaseConfig() {
        return baseConfig;
    }

    public void setBaseConfig(SimulationConfig baseConfig) {
        Objects.requireNonNull(baseConfig, "baseConfig must not be null");
        this.baseConfig = baseConfig.copy();
    }

    public AgentBehaviorMode getBehaviorMode() { return behaviorMode; }
    public void setBehaviorMode(AgentBehaviorMode behaviorMode) {
        this.behaviorMode = Objects.requireNonNull(behaviorMode, "behaviorMode must not be null");
    }

    // Convenience configuration mutators for experiment parameters
    public ExperimentConfig withInitialPopulation(int initialPopulation) {
        this.baseConfig.setInitialPopulation(initialPopulation);
        if (this.baseConfig.getMaxPopulation() < initialPopulation) {
            this.baseConfig.setMaxPopulation(initialPopulation);
        }
        return this;
    }

    public ExperimentConfig withResourceAvailability(double initialFoodDensity, double regenerationRate, double maxCellResource) {
        this.baseConfig.setInitialFoodCellDensity(initialFoodDensity);
        this.baseConfig.setResourceRegenerationRate(regenerationRate);
        this.baseConfig.setMaxCellResource(maxCellResource);
        return this;
    }

    public ExperimentConfig withMutation(double mutationRate, double mutationStrength) {
        this.baseConfig.setMutationRate(mutationRate);
        this.baseConfig.setMutationStrength(mutationStrength);
        return this;
    }

    public ExperimentConfig withStrategyOverride(StrategyType strategyType) {
        this.baseConfig.setInitialStrategyOverride(strategyType);
        return this;
    }

    public ExperimentConfig withAnalyticsSampleInterval(int interval) {
        this.baseConfig.setAnalyticsSampleInterval(interval);
        return this;
    }

    public void validate() {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Experiment name must not be blank");
        }
        if (durationTicks <= 0) {
            throw new IllegalArgumentException("durationTicks must be positive");
        }
        if (seeds == null || seeds.isEmpty()) {
            throw new IllegalArgumentException("Experiment must define at least one seed");
        }
        baseConfig.validate();
    }

    public SimulationConfig createRunConfig(long seed) {
        SimulationConfig copy = baseConfig.copy();
        copy.setRandomSeed(seed);
        copy.validate();
        return copy;
    }

    public ExperimentConfig copy() {
        ExperimentConfig copy = new ExperimentConfig();
        copy.experimentId = this.experimentId;
        copy.name = this.name;
        copy.description = this.description;
        copy.durationTicks = this.durationTicks;
        copy.seeds = new ArrayList<>(this.seeds);
        copy.baseConfig = this.baseConfig.copy();
        copy.behaviorMode = this.behaviorMode;
        return copy;
    }
}
