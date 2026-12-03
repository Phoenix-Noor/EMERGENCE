package com.emergence.analytics;

import com.emergence.core.SimulationConfig;
import com.emergence.game.StrategyType;

import java.util.List;
import java.util.Objects;

/**
 * Reusable scientific presets for live simulation exploration and batch experimentation.
 */
public final class ExperimentPresets {

    public record Preset(String id, String name, String description, ExperimentConfig config) {
        public Preset {
            Objects.requireNonNull(id, "id must not be null");
            Objects.requireNonNull(name, "name must not be null");
            Objects.requireNonNull(description, "description must not be null");
            Objects.requireNonNull(config, "config must not be null");
        }

        public ExperimentConfig copyConfig() {
            return config.copy();
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private static final List<Preset> PRESETS = List.of(
            buildBalancedPreset(),
            buildScarcityPreset(),
            buildHighMutationPreset(),
            buildCooperativeSwarmPreset(),
            buildCompetitiveDefectionPreset()
    );

    private ExperimentPresets() {
    }

    public static List<Preset> all() {
        return PRESETS;
    }

    public static Preset getDefault() {
        return PRESETS.get(0);
    }

    public static Preset findByName(String name) {
        if (name == null) {
            return null;
        }
        for (Preset preset : PRESETS) {
            if (preset.name().equalsIgnoreCase(name) || preset.id().equalsIgnoreCase(name)) {
                return preset;
            }
        }
        return null;
    }

    private static Preset buildBalancedPreset() {
        SimulationConfig sim = new SimulationConfig();
        sim.setWorldWidth(60);
        sim.setWorldHeight(60);
        sim.setInitialPopulation(50);
        sim.setMaxPopulation(200);
        sim.setAnalyticsSampleInterval(2);

        ExperimentConfig exp = new ExperimentConfig(
                "Balanced Ecosystem",
                "Standard mixed-strategy ecosystem with moderate regeneration and mutation.",
                80,
                sim
        ).withSeedRange(42L, 3);
        return new Preset("BALANCED", exp.getName(), exp.getDescription(), exp);
    }

    private static Preset buildScarcityPreset() {
        SimulationConfig sim = new SimulationConfig();
        sim.setWorldWidth(50);
        sim.setWorldHeight(50);
        sim.setInitialPopulation(45);
        sim.setMaxPopulation(150);
        sim.setAnalyticsSampleInterval(2);

        ExperimentConfig exp = new ExperimentConfig(
                "Resource Scarcity Stress",
                "Low initial food density and slow regeneration testing survival pressure.",
                80,
                sim
        ).withResourceAvailability(0.08, 0.12, 18.0)
                .withSeedRange(100L, 3);
        return new Preset("SCARCITY", exp.getName(), exp.getDescription(), exp);
    }

    private static Preset buildHighMutationPreset() {
        SimulationConfig sim = new SimulationConfig();
        sim.setWorldWidth(50);
        sim.setWorldHeight(50);
        sim.setInitialPopulation(40);
        sim.setMaxPopulation(180);
        sim.setReproductionMinAge(8);
        sim.setReproductionMinEnergy(60.0);
        sim.setReproductionEnergyCost(25.0);
        sim.setAnalyticsSampleInterval(2);

        ExperimentConfig exp = new ExperimentConfig(
                "High Mutation Evolution",
                "Accelerated reproduction and high mutation exploring genetic divergence.",
                100,
                sim
        ).withResourceAvailability(0.28, 0.50, 25.0)
                .withMutation(0.55, 0.22)
                .withSeedRange(200L, 3);
        return new Preset("HIGH_MUTATION", exp.getName(), exp.getDescription(), exp);
    }

    private static Preset buildCooperativeSwarmPreset() {
        SimulationConfig sim = new SimulationConfig();
        sim.setWorldWidth(50);
        sim.setWorldHeight(50);
        sim.setInitialPopulation(45);
        sim.setMaxPopulation(180);
        sim.setSwarmEnabled(true);
        sim.setSwarmResourceSharingEnabled(true);
        sim.setAnalyticsSampleInterval(2);

        ExperimentConfig exp = new ExperimentConfig(
                "Cooperative Swarm",
                "Always-Cooperate cohort with active flocking and resource-sharing enabled.",
                80,
                sim
        ).withResourceAvailability(0.25, 0.45, 25.0)
                .withStrategyOverride(StrategyType.ALWAYS_COOPERATE)
                .withSeedRange(300L, 3);
        return new Preset("COOPERATIVE_SWARM", exp.getName(), exp.getDescription(), exp);
    }

    private static Preset buildCompetitiveDefectionPreset() {
        SimulationConfig sim = new SimulationConfig();
        sim.setWorldWidth(50);
        sim.setWorldHeight(50);
        sim.setInitialPopulation(45);
        sim.setMaxPopulation(180);
        sim.setAnalyticsSampleInterval(2);

        ExperimentConfig exp = new ExperimentConfig(
                "Competitive Defection",
                "Resource-scarce competitive environment initialized with Always-Defect agents.",
                80,
                sim
        ).withResourceAvailability(0.14, 0.25, 22.0)
                .withStrategyOverride(StrategyType.ALWAYS_DEFECT)
                .withSeedRange(400L, 3);
        return new Preset("COMPETITIVE_DEFECTION", exp.getName(), exp.getDescription(), exp);
    }
}
