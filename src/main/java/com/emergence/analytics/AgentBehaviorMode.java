package com.emergence.analytics;

import com.emergence.decision.AgentStrategy;
import com.emergence.decision.DecisionEngine;
import com.emergence.decision.LivingWorldStrategy;

import java.util.function.Supplier;

/**
 * Built-in agent decision strategy modes supported directly by headless experiments.
 */
public enum AgentBehaviorMode {
    DECISION_ENGINE("Utility Decision Engine", DecisionEngine::new),
    LIVING_WORLD("Living World Heuristic", LivingWorldStrategy::new);

    private final String displayName;
    private final Supplier<AgentStrategy> factory;

    AgentBehaviorMode(String displayName, Supplier<AgentStrategy> factory) {
        this.displayName = displayName;
        this.factory = factory;
    }

    public String getDisplayName() {
        return displayName;
    }

    public AgentStrategy createStrategy() {
        return factory.get();
    }
}
