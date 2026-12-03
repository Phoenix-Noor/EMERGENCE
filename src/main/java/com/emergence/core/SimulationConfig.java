package com.emergence.core;

import com.emergence.game.StrategyType;

/**
 * Explicit, validated configuration for a simulation run.
 * Defaults follow PRD Section 8.1 (100x100 world, 100 initial agents).
 */
public final class SimulationConfig {

    // Evolution parameters
    private boolean evolutionEnabled = true;
    private double mutationRate = 0.25; // probability per trait
    private double mutationStrength = 0.10; // max delta magnitude
    private boolean strategyInheritanceEnabled = true;


    private int worldWidth = 100;
    private int worldHeight = 100;
    private int initialPopulation = 100;
    private int maxPopulation = 400;
    private long randomSeed = 42L;
    private boolean wrapEdges = false;

    // Resource & terrain parameters
    private double initialFoodCellDensity = 0.18;
    private double maxCellResource = 25.0;
    private double resourceRegenerationRate = 0.35;
    private double waterFraction = 0.08;
    private double forestFraction = 0.18;
    private double hazardFraction = 0.03;

    // Agent & ecosystem parameters
    private double initialAgentEnergy = 60.0;
    private double maxAgentEnergy = 100.0;
    private double initialAgentHealth = 100.0;
    private double maxAgentHealth = 100.0;
    private double baseMetabolismCost = 0.6;
    private double movementEnergyCost = 0.5;
    private double foodConsumptionAmount = 12.0;
    private double hazardDamage = 10.0;
    private int defaultPerceptionRadius = 5;

    // Reproduction parameters
    private int reproductionMinAge = 15;
    private double reproductionMinEnergy = 75.0;
    private double reproductionMinHealth = 70.0;
    private double reproductionEnergyCost = 35.0;
    private int reproductionCooldownTicks = 12;

    // Simulation speed
    private int ticksPerSecond = 10;

    // Game theory parameters
    private boolean gameTheoryEnabled = true;
    private int interactionRadius = 2;

    // Swarm intelligence parameters
    private boolean swarmEnabled = true;
    private boolean swarmResourceSharingEnabled = true;
    private int separationRadius = 2;
    private int groupFormationRadius = 6;
    private double separationWeight = 1.4;
    private double alignmentWeight = 1.0;
    private double cohesionWeight = 1.1;

    // Analytics & experiment parameters
    private int analyticsSampleInterval = 1;
    private int analyticsMaxHistory = 2000;
    private StrategyType initialStrategyOverride = null;

    public SimulationConfig() {
    }

    public void validate() {
        if (worldWidth <= 0 || worldHeight <= 0) {
            throw new IllegalArgumentException("World dimensions must be positive");
        }
        if (initialPopulation < 0) {
            throw new IllegalArgumentException("Initial population cannot be negative");
        }
        if (maxPopulation < initialPopulation) {
            throw new IllegalArgumentException("Max population must be >= initial population");
        }
        if (maxCellResource <= 0) {
            throw new IllegalArgumentException("maxCellResource must be positive");
        }
        if (resourceRegenerationRate < 0) {
            throw new IllegalArgumentException("resourceRegenerationRate cannot be negative");
        }
        if (maxAgentEnergy <= 0 || maxAgentHealth <= 0) {
            throw new IllegalArgumentException("Max energy and health must be positive");
        }
        if (initialAgentEnergy < 0 || initialAgentHealth < 0) {
            throw new IllegalArgumentException("Initial energy and health cannot be negative");
        }
        if (initialFoodCellDensity < 0.0 || initialFoodCellDensity > 1.0) {
            throw new IllegalArgumentException("initialFoodCellDensity must be between 0.0 and 1.0");
        }
        if (waterFraction < 0.0 || forestFraction < 0.0 || hazardFraction < 0.0
                || (waterFraction + forestFraction + hazardFraction) > 1.0 + 1e-9) {
            throw new IllegalArgumentException("Terrain fractions must be non-negative and sum to <= 1.0");
        }
        if (mutationRate < 0.0 || mutationRate > 1.0) {
            throw new IllegalArgumentException("mutationRate must be between 0.0 and 1.0");
        }
        if (mutationStrength < 0.0) {
            throw new IllegalArgumentException("mutationStrength cannot be negative");
        }
        if (defaultPerceptionRadius < 0 || interactionRadius < 0) {
            throw new IllegalArgumentException("Radii cannot be negative");
        }
        if (ticksPerSecond <= 0) {
            throw new IllegalArgumentException("ticksPerSecond must be positive");
        }
        if (analyticsSampleInterval <= 0) {
            throw new IllegalArgumentException("analyticsSampleInterval must be positive");
        }
        if (analyticsMaxHistory <= 0) {
            throw new IllegalArgumentException("analyticsMaxHistory must be positive");
        }
    }

    public int getWorldWidth() { return worldWidth; }
    public void setWorldWidth(int worldWidth) { this.worldWidth = worldWidth; }

    public int getWorldHeight() { return worldHeight; }
    public void setWorldHeight(int worldHeight) { this.worldHeight = worldHeight; }

    public int getInitialPopulation() { return initialPopulation; }
    public void setInitialPopulation(int initialPopulation) { this.initialPopulation = initialPopulation; }

    public int getMaxPopulation() { return maxPopulation; }
    public void setMaxPopulation(int maxPopulation) { this.maxPopulation = maxPopulation; }

    public long getRandomSeed() { return randomSeed; }
    public void setRandomSeed(long randomSeed) { this.randomSeed = randomSeed; }

    public boolean isWrapEdges() { return wrapEdges; }
    public void setWrapEdges(boolean wrapEdges) { this.wrapEdges = wrapEdges; }

    public double getInitialFoodCellDensity() { return initialFoodCellDensity; }
    public void setInitialFoodCellDensity(double initialFoodCellDensity) { this.initialFoodCellDensity = initialFoodCellDensity; }

    public double getMaxCellResource() { return maxCellResource; }
    public void setMaxCellResource(double maxCellResource) { this.maxCellResource = maxCellResource; }

    public double getResourceRegenerationRate() { return resourceRegenerationRate; }
    public void setResourceRegenerationRate(double resourceRegenerationRate) { this.resourceRegenerationRate = resourceRegenerationRate; }

    public double getWaterFraction() { return waterFraction; }
    public void setWaterFraction(double waterFraction) { this.waterFraction = waterFraction; }

    public double getForestFraction() { return forestFraction; }
    public void setForestFraction(double forestFraction) { this.forestFraction = forestFraction; }

    public double getHazardFraction() { return hazardFraction; }
    public void setHazardFraction(double hazardFraction) { this.hazardFraction = hazardFraction; }

    public double getInitialAgentEnergy() { return initialAgentEnergy; }
    public void setInitialAgentEnergy(double initialAgentEnergy) { this.initialAgentEnergy = initialAgentEnergy; }

    public double getMaxAgentEnergy() { return maxAgentEnergy; }
    public void setMaxAgentEnergy(double maxAgentEnergy) { this.maxAgentEnergy = maxAgentEnergy; }

    public double getInitialAgentHealth() { return initialAgentHealth; }
    public void setInitialAgentHealth(double initialAgentHealth) { this.initialAgentHealth = initialAgentHealth; }

    public double getMaxAgentHealth() { return maxAgentHealth; }
    public void setMaxAgentHealth(double maxAgentHealth) { this.maxAgentHealth = maxAgentHealth; }

    public double getBaseMetabolismCost() { return baseMetabolismCost; }
    public void setBaseMetabolismCost(double baseMetabolismCost) { this.baseMetabolismCost = baseMetabolismCost; }

    public double getMovementEnergyCost() { return movementEnergyCost; }
    public void setMovementEnergyCost(double movementEnergyCost) { this.movementEnergyCost = movementEnergyCost; }

    public double getFoodConsumptionAmount() { return foodConsumptionAmount; }
    public void setFoodConsumptionAmount(double foodConsumptionAmount) { this.foodConsumptionAmount = foodConsumptionAmount; }

    public double getHazardDamage() { return hazardDamage; }
    public void setHazardDamage(double hazardDamage) { this.hazardDamage = hazardDamage; }

    public int getDefaultPerceptionRadius() { return defaultPerceptionRadius; }
    public void setDefaultPerceptionRadius(int defaultPerceptionRadius) { this.defaultPerceptionRadius = defaultPerceptionRadius; }

    public int getReproductionMinAge() { return reproductionMinAge; }
    public void setReproductionMinAge(int reproductionMinAge) { this.reproductionMinAge = reproductionMinAge; }

    public double getReproductionMinEnergy() { return reproductionMinEnergy; }
    public void setReproductionMinEnergy(double reproductionMinEnergy) { this.reproductionMinEnergy = reproductionMinEnergy; }

    public double getReproductionMinHealth() { return reproductionMinHealth; }
    public void setReproductionMinHealth(double reproductionMinHealth) { this.reproductionMinHealth = reproductionMinHealth; }

    public double getReproductionEnergyCost() { return reproductionEnergyCost; }
    public void setReproductionEnergyCost(double reproductionEnergyCost) { this.reproductionEnergyCost = reproductionEnergyCost; }

    public int getReproductionCooldownTicks() { return reproductionCooldownTicks; }
    public void setReproductionCooldownTicks(int reproductionCooldownTicks) { this.reproductionCooldownTicks = reproductionCooldownTicks; }

    public int getTicksPerSecond() { return ticksPerSecond; }
    public void setTicksPerSecond(int ticksPerSecond) { this.ticksPerSecond = ticksPerSecond; }

    public boolean isGameTheoryEnabled() { return gameTheoryEnabled; }
    public void setGameTheoryEnabled(boolean gameTheoryEnabled) { this.gameTheoryEnabled = gameTheoryEnabled; }

    public int getInteractionRadius() { return interactionRadius; }
    public void setInteractionRadius(int interactionRadius) { this.interactionRadius = interactionRadius; }

    public boolean isSwarmEnabled() { return swarmEnabled; }
    public void setSwarmEnabled(boolean swarmEnabled) { this.swarmEnabled = swarmEnabled; }

    public boolean isSwarmResourceSharingEnabled() { return swarmResourceSharingEnabled; }
    public void setSwarmResourceSharingEnabled(boolean swarmResourceSharingEnabled) { this.swarmResourceSharingEnabled = swarmResourceSharingEnabled; }

    public int getSeparationRadius() { return separationRadius; }
    public void setSeparationRadius(int separationRadius) { this.separationRadius = separationRadius; }

    public int getGroupFormationRadius() { return groupFormationRadius; }
    public void setGroupFormationRadius(int groupFormationRadius) { this.groupFormationRadius = groupFormationRadius; }

    public double getSeparationWeight() { return separationWeight; }
    public void setSeparationWeight(double separationWeight) { this.separationWeight = separationWeight; }

    public double getAlignmentWeight() { return alignmentWeight; }
    public void setAlignmentWeight(double alignmentWeight) { this.alignmentWeight = alignmentWeight; }

    public double getCohesionWeight() { return cohesionWeight; }
    public void setCohesionWeight(double cohesionWeight) { this.cohesionWeight = cohesionWeight; }

    // Evolution getters/setters
    public boolean isEvolutionEnabled() { return evolutionEnabled; }
    public void setEvolutionEnabled(boolean evolutionEnabled) { this.evolutionEnabled = evolutionEnabled; }
    public double getMutationRate() { return mutationRate; }
    public void setMutationRate(double mutationRate) { this.mutationRate = mutationRate; }
    public double getMutationStrength() { return mutationStrength; }
    public void setMutationStrength(double mutationStrength) { this.mutationStrength = mutationStrength; }
    public boolean isStrategyInheritanceEnabled() { return strategyInheritanceEnabled; }
    public void setStrategyInheritanceEnabled(boolean strategyInheritanceEnabled) { this.strategyInheritanceEnabled = strategyInheritanceEnabled; }

    // Analytics & experiment getters/setters
    public int getAnalyticsSampleInterval() { return analyticsSampleInterval; }
    public void setAnalyticsSampleInterval(int analyticsSampleInterval) { this.analyticsSampleInterval = analyticsSampleInterval; }

    public int getAnalyticsMaxHistory() { return analyticsMaxHistory; }
    public void setAnalyticsMaxHistory(int analyticsMaxHistory) { this.analyticsMaxHistory = analyticsMaxHistory; }

    public StrategyType getInitialStrategyOverride() { return initialStrategyOverride; }
    public void setInitialStrategyOverride(StrategyType initialStrategyOverride) { this.initialStrategyOverride = initialStrategyOverride; }

    /**
     * Creates an independent deep copy of this configuration.
     */
    public SimulationConfig copy() {
        SimulationConfig copy = new SimulationConfig();
        copy.evolutionEnabled = this.evolutionEnabled;
        copy.mutationRate = this.mutationRate;
        copy.mutationStrength = this.mutationStrength;
        copy.strategyInheritanceEnabled = this.strategyInheritanceEnabled;
        copy.worldWidth = this.worldWidth;
        copy.worldHeight = this.worldHeight;
        copy.initialPopulation = this.initialPopulation;
        copy.maxPopulation = this.maxPopulation;
        copy.randomSeed = this.randomSeed;
        copy.wrapEdges = this.wrapEdges;
        copy.initialFoodCellDensity = this.initialFoodCellDensity;
        copy.maxCellResource = this.maxCellResource;
        copy.resourceRegenerationRate = this.resourceRegenerationRate;
        copy.waterFraction = this.waterFraction;
        copy.forestFraction = this.forestFraction;
        copy.hazardFraction = this.hazardFraction;
        copy.initialAgentEnergy = this.initialAgentEnergy;
        copy.maxAgentEnergy = this.maxAgentEnergy;
        copy.initialAgentHealth = this.initialAgentHealth;
        copy.maxAgentHealth = this.maxAgentHealth;
        copy.baseMetabolismCost = this.baseMetabolismCost;
        copy.movementEnergyCost = this.movementEnergyCost;
        copy.foodConsumptionAmount = this.foodConsumptionAmount;
        copy.hazardDamage = this.hazardDamage;
        copy.defaultPerceptionRadius = this.defaultPerceptionRadius;
        copy.reproductionMinAge = this.reproductionMinAge;
        copy.reproductionMinEnergy = this.reproductionMinEnergy;
        copy.reproductionMinHealth = this.reproductionMinHealth;
        copy.reproductionEnergyCost = this.reproductionEnergyCost;
        copy.reproductionCooldownTicks = this.reproductionCooldownTicks;
        copy.ticksPerSecond = this.ticksPerSecond;
        copy.gameTheoryEnabled = this.gameTheoryEnabled;
        copy.interactionRadius = this.interactionRadius;
        copy.swarmEnabled = this.swarmEnabled;
        copy.swarmResourceSharingEnabled = this.swarmResourceSharingEnabled;
        copy.separationRadius = this.separationRadius;
        copy.groupFormationRadius = this.groupFormationRadius;
        copy.separationWeight = this.separationWeight;
        copy.alignmentWeight = this.alignmentWeight;
        copy.cohesionWeight = this.cohesionWeight;
        copy.analyticsSampleInterval = this.analyticsSampleInterval;
        copy.analyticsMaxHistory = this.analyticsMaxHistory;
        copy.initialStrategyOverride = this.initialStrategyOverride;
        return copy;
    }

}
