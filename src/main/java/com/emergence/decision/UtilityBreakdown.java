package com.emergence.decision;

/**
 * Exact additive utility decomposition and counterfactual runner-up margin for an agent decision:
 * U(a) = wSurvival * survival + wResource * resources + wSocial * social - wRisk * risk
 */
public record UtilityBreakdown(
        double survivalScore,
        double resourcesScore,
        double socialScore,
        double riskScore,
        double survivalWeight,
        double resourceWeight,
        double socialWeight,
        double riskWeight,
        String runnerUpAction,
        double runnerUpUtility,
        double decisionMargin
) {
    public UtilityBreakdown {
        runnerUpAction = runnerUpAction != null ? runnerUpAction : "NONE";
    }

    public double survivalContribution() {
        return survivalWeight * survivalScore;
    }

    public double resourcesContribution() {
        return resourceWeight * resourcesScore;
    }

    public double socialContribution() {
        return socialWeight * socialScore;
    }

    /**
     * Signed risk contribution (negative when risk > 0 because risk subtracts from total utility).
     */
    public double riskContribution() {
        return -(riskWeight * riskScore);
    }

    public double reconstructedTotalUtility() {
        return survivalContribution() + resourcesContribution() + socialContribution() + riskContribution();
    }
}
