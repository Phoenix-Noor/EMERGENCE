package com.emergence.analytics;

import java.util.Objects;

/**
 * Concrete {@link Experiment} implementation wrapping an {@link ExperimentConfig}.
 */
public final class SimulationExperiment implements Experiment {

    private final ExperimentConfig config;

    public SimulationExperiment(ExperimentConfig config) {
        this.config = Objects.requireNonNull(config, "config must not be null").copy();
        this.config.validate();
    }

    @Override
    public String getName() {
        return config.getName();
    }

    @Override
    public String getDescription() {
        return config.getDescription();
    }

    public ExperimentConfig getConfig() {
        return config.copy();
    }
}
