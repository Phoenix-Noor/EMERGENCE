package com.emergence.decision;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Explainable record of why an agent selected a specific action at a given tick,
 * including optional additive utility component decomposition and counterfactual margin.
 */
public record DecisionRecord(
        long tick,
        long agentId,
        String selectedAction,
        double selectedUtility,
        Map<String, Double> candidateUtilities,
        String observationSummary,
        String reason,
        UtilityBreakdown utilityBreakdown
) {
    public DecisionRecord(
            long tick,
            long agentId,
            String selectedAction,
            double selectedUtility,
            Map<String, Double> candidateUtilities,
            String observationSummary,
            String reason
    ) {
        this(tick, agentId, selectedAction, selectedUtility, candidateUtilities, observationSummary, reason, null);
    }

    public DecisionRecord {
        Objects.requireNonNull(selectedAction, "selectedAction must not be null");
        candidateUtilities = Collections.unmodifiableMap(new LinkedHashMap<>(candidateUtilities));
        observationSummary = observationSummary != null ? observationSummary : "";
        reason = reason != null ? reason : "";
    }
}
