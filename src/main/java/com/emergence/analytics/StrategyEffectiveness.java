package com.emergence.analytics;

import com.emergence.game.StrategyType;

import java.util.Objects;

/**
 * Aggregated survival, longevity, energy, and reproductive performance for a game-theoretic strategy.
 */
public record StrategyEffectiveness(
        StrategyType strategyType,
        int agentCount,
        int survivingCount,
        double survivalRate,
        double meanAge,
        double meanEnergy,
        double meanOffspringCount
) {
    public StrategyEffectiveness {
        Objects.requireNonNull(strategyType, "strategyType must not be null");
    }
}
