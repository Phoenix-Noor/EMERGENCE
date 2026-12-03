package com.emergence.agent;

import com.emergence.game.StrategyType;

import java.util.Objects;

/**
 * Lightweight immutable summary of an agent's traits, strategy, and life-history outcome,
 * used for survival correlation and strategy effectiveness analysis.
 */
public record AgentSurvivalRecord(
        long agentId,
        int generation,
        long parentId,
        int age,
        int offspringCount,
        double energy,
        double health,
        boolean alive,
        AgentTraits traits,
        StrategyType strategyType
) {
    public AgentSurvivalRecord {
        Objects.requireNonNull(traits, "traits must not be null");
        Objects.requireNonNull(strategyType, "strategyType must not be null");
    }

    public static AgentSurvivalRecord fromAgent(Agent agent) {
        Objects.requireNonNull(agent, "agent must not be null");
        return new AgentSurvivalRecord(
                agent.getId(),
                agent.getGeneration(),
                agent.getParentId(),
                agent.getAge(),
                agent.getOffspringCount(),
                agent.getEnergy(),
                agent.getHealth(),
                agent.isAlive(),
                agent.getTraits(),
                agent.getStrategyType()
        );
    }
}
