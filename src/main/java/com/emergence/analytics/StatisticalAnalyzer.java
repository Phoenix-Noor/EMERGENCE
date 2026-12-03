package com.emergence.analytics;

import com.emergence.agent.Agent;
import com.emergence.agent.AgentSurvivalRecord;
import com.emergence.agent.AgentTraits;
import com.emergence.game.StrategyType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Stateless statistical analysis utilities for simulation metrics, trait distributions,
 * trait-survival correlations, strategy effectiveness, and evolutionary trends.
 * Safely handles null/empty datasets, zero populations, and zero-variance divisions.
 */
public final class StatisticalAnalyzer {

    private static final double EPSILON = 1e-12;

    private StatisticalAnalyzer() {
    }

    public static StatisticalSummary summarize(Collection<? extends Number> values) {
        if (values == null || values.isEmpty()) {
            return StatisticalSummary.EMPTY;
        }
        double[] raw = new double[values.size()];
        int count = 0;
        for (Number n : values) {
            if (n != null) {
                double v = n.doubleValue();
                if (Double.isFinite(v)) {
                    raw[count++] = v;
                }
            }
        }
        if (count == 0) {
            return StatisticalSummary.EMPTY;
        }
        return summarize(Arrays.copyOf(raw, count));
    }

    public static StatisticalSummary summarize(double[] values) {
        if (values == null || values.length == 0) {
            return StatisticalSummary.EMPTY;
        }
        double[] clean = new double[values.length];
        int n = 0;
        for (double v : values) {
            if (Double.isFinite(v)) {
                clean[n++] = v;
            }
        }
        if (n == 0) {
            return StatisticalSummary.EMPTY;
        }
        double[] sorted = Arrays.copyOf(clean, n);
        Arrays.sort(sorted);

        double sum = 0.0;
        for (double v : sorted) {
            sum += v;
        }
        double mean = sum / n;
        double median = (n % 2 == 1)
                ? sorted[n / 2]
                : (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0;

        double sqDiffSum = 0.0;
        for (double v : sorted) {
            double d = v - mean;
            sqDiffSum += d * d;
        }
        double stdDev = Math.sqrt(sqDiffSum / n);
        return new StatisticalSummary(n, mean, median, stdDev, sorted[0], sorted[n - 1]);
    }

    public static double mean(Collection<? extends Number> values) {
        return summarize(values).mean();
    }

    public static double median(Collection<? extends Number> values) {
        return summarize(values).median();
    }

    public static double standardDeviation(Collection<? extends Number> values) {
        return summarize(values).standardDeviation();
    }

    public static double min(Collection<? extends Number> values) {
        return summarize(values).min();
    }

    public static double max(Collection<? extends Number> values) {
        return summarize(values).max();
    }

    public static double populationGrowthRate(int initialPopulation, int finalPopulation) {
        if (initialPopulation <= 0) {
            return 0.0;
        }
        return (double) (finalPopulation - initialPopulation) / initialPopulation;
    }

    public static double populationGrowthRate(List<MetricsSnapshot> history) {
        if (history == null || history.size() < 2) {
            return 0.0;
        }
        return populationGrowthRate(
                history.get(0).totalPopulation(),
                history.get(history.size() - 1).totalPopulation()
        );
    }

    public static double pearsonCorrelation(double[] xs, double[] ys) {
        if (xs == null || ys == null || xs.length != ys.length || xs.length < 2) {
            return 0.0;
        }
        int n = xs.length;
        double sumX = 0.0;
        double sumY = 0.0;
        int valid = 0;
        for (int i = 0; i < n; i++) {
            if (Double.isFinite(xs[i]) && Double.isFinite(ys[i])) {
                sumX += xs[i];
                sumY += ys[i];
                valid++;
            }
        }
        if (valid < 2) {
            return 0.0;
        }
        double meanX = sumX / valid;
        double meanY = sumY / valid;

        double cov = 0.0;
        double varX = 0.0;
        double varY = 0.0;
        for (int i = 0; i < n; i++) {
            if (!Double.isFinite(xs[i]) || !Double.isFinite(ys[i])) {
                continue;
            }
            double dx = xs[i] - meanX;
            double dy = ys[i] - meanY;
            cov += dx * dy;
            varX += dx * dx;
            varY += dy * dy;
        }
        double denom = Math.sqrt(varX * varY);
        if (denom <= EPSILON) {
            return 0.0;
        }
        double r = cov / denom;
        return Math.max(-1.0, Math.min(1.0, r));
    }

    public static TraitDistribution analyzeTraitDistribution(Collection<AgentTraits> traitsList) {
        if (traitsList == null || traitsList.isEmpty()) {
            return TraitDistribution.EMPTY;
        }
        int n = traitsList.size();
        double[] agg = new double[n];
        double[] coop = new double[n];
        double[] soc = new double[n];
        double[] exp = new double[n];
        double[] risk = new double[n];
        double[] trust = new double[n];

        int i = 0;
        for (AgentTraits t : traitsList) {
            if (t == null) continue;
            agg[i] = t.aggression();
            coop[i] = t.cooperation();
            soc[i] = t.sociability();
            exp[i] = t.exploration();
            risk[i] = t.riskTolerance();
            trust[i] = t.trustPropensity();
            i++;
        }
        if (i == 0) {
            return TraitDistribution.EMPTY;
        }
        return new TraitDistribution(
                summarize(Arrays.copyOf(agg, i)),
                summarize(Arrays.copyOf(coop, i)),
                summarize(Arrays.copyOf(soc, i)),
                summarize(Arrays.copyOf(exp, i)),
                summarize(Arrays.copyOf(risk, i)),
                summarize(Arrays.copyOf(trust, i))
        );
    }

    public static TraitDistribution analyzeAgentTraitsFromAgents(Collection<Agent> agents) {
        if (agents == null || agents.isEmpty()) {
            return TraitDistribution.EMPTY;
        }
        List<AgentTraits> list = new ArrayList<>(agents.size());
        for (Agent a : agents) {
            if (a != null && a.isAlive()) {
                list.add(a.getTraits());
            }
        }
        return analyzeTraitDistribution(list);
    }

    public static TraitDistribution analyzeAgentTraitsFromRecords(Collection<AgentSurvivalRecord> records) {
        if (records == null || records.isEmpty()) {
            return TraitDistribution.EMPTY;
        }
        List<AgentTraits> list = new ArrayList<>(records.size());
        for (AgentSurvivalRecord r : records) {
            if (r != null) {
                list.add(r.traits());
            }
        }
        return analyzeTraitDistribution(list);
    }

    /**
     * Computes Pearson correlation between each trait and binary survival status (1.0 alive, 0.0 deceased).
     */
    public static TraitCorrelationReport correlateTraitsWithSurvival(List<AgentSurvivalRecord> records) {
        return correlateTraitsWithOutcome(records, r -> r.alive() ? 1.0 : 0.0);
    }

    /**
     * Computes Pearson correlation between each trait and agent longevity (age in ticks).
     */
    public static TraitCorrelationReport correlateTraitsWithLongevity(List<AgentSurvivalRecord> records) {
        return correlateTraitsWithOutcome(records, r -> (double) r.age());
    }

    /**
     * Computes Pearson correlation between each trait and reproductive success (offspring count).
     */
    public static TraitCorrelationReport correlateTraitsWithReproduction(List<AgentSurvivalRecord> records) {
        return correlateTraitsWithOutcome(records, r -> (double) r.offspringCount());
    }

    @FunctionalInterface
    private interface RecordMetricExtractor {
        double extract(AgentSurvivalRecord record);
    }

    private static TraitCorrelationReport correlateTraitsWithOutcome(
            List<AgentSurvivalRecord> records,
            RecordMetricExtractor extractor
    ) {
        if (records == null || records.size() < 2) {
            return TraitCorrelationReport.EMPTY;
        }
        int n = records.size();
        double[] agg = new double[n];
        double[] coop = new double[n];
        double[] soc = new double[n];
        double[] exp = new double[n];
        double[] risk = new double[n];
        double[] trust = new double[n];
        double[] target = new double[n];

        for (int i = 0; i < n; i++) {
            AgentSurvivalRecord r = records.get(i);
            AgentTraits t = r.traits();
            agg[i] = t.aggression();
            coop[i] = t.cooperation();
            soc[i] = t.sociability();
            exp[i] = t.exploration();
            risk[i] = t.riskTolerance();
            trust[i] = t.trustPropensity();
            target[i] = extractor.extract(r);
        }

        return new TraitCorrelationReport(
                n,
                pearsonCorrelation(agg, target),
                pearsonCorrelation(coop, target),
                pearsonCorrelation(soc, target),
                pearsonCorrelation(exp, target),
                pearsonCorrelation(risk, target),
                pearsonCorrelation(trust, target)
        );
    }

    public static Map<StrategyType, StrategyEffectiveness> analyzeStrategyEffectiveness(List<AgentSurvivalRecord> records) {
        Map<StrategyType, List<AgentSurvivalRecord>> grouped = new EnumMap<>(StrategyType.class);
        for (StrategyType type : StrategyType.values()) {
            grouped.put(type, new ArrayList<>());
        }
        if (records != null) {
            for (AgentSurvivalRecord record : records) {
                if (record != null) {
                    grouped.get(record.strategyType()).add(record);
                }
            }
        }

        Map<StrategyType, StrategyEffectiveness> result = new EnumMap<>(StrategyType.class);
        for (StrategyType type : StrategyType.values()) {
            List<AgentSurvivalRecord> cohort = grouped.get(type);
            if (cohort.isEmpty()) {
                result.put(type, new StrategyEffectiveness(type, 0, 0, 0.0, 0.0, 0.0, 0.0));
                continue;
            }
            int total = cohort.size();
            int surviving = 0;
            double sumAge = 0.0;
            double sumEnergy = 0.0;
            double sumOffspring = 0.0;
            for (AgentSurvivalRecord r : cohort) {
                if (r.alive()) surviving++;
                sumAge += r.age();
                sumEnergy += r.energy();
                sumOffspring += r.offspringCount();
            }
            result.put(type, new StrategyEffectiveness(
                    type,
                    total,
                    surviving,
                    (double) surviving / total,
                    sumAge / total,
                    sumEnergy / total,
                    sumOffspring / total
            ));
        }
        return result;
    }

    public static EvolutionaryTrend analyzeEvolutionaryTrends(List<AgentSurvivalRecord> records) {
        if (records == null || records.isEmpty()) {
            return EvolutionaryTrend.EMPTY;
        }
        Map<Integer, List<AgentSurvivalRecord>> byGen = new TreeMap<>();
        for (AgentSurvivalRecord r : records) {
            if (r != null) {
                byGen.computeIfAbsent(r.generation(), k -> new ArrayList<>()).add(r);
            }
        }
        if (byGen.isEmpty()) {
            return EvolutionaryTrend.EMPTY;
        }

        List<EvolutionaryTrend.GenerationSummary> summaries = new ArrayList<>(byGen.size());
        for (Map.Entry<Integer, List<AgentSurvivalRecord>> entry : byGen.entrySet()) {
            int gen = entry.getKey();
            List<AgentSurvivalRecord> cohort = entry.getValue();
            int count = cohort.size();
            int surviving = 0;
            double sumAge = 0.0;
            double sumOffspring = 0.0;
            List<AgentTraits> traitsList = new ArrayList<>(count);
            for (AgentSurvivalRecord r : cohort) {
                if (r.alive()) surviving++;
                sumAge += r.age();
                sumOffspring += r.offspringCount();
                traitsList.add(r.traits());
            }
            TraitDistribution dist = analyzeTraitDistribution(traitsList);
            AgentTraits meanTraits = new AgentTraits(
                    dist.aggression().mean(),
                    dist.cooperation().mean(),
                    dist.sociability().mean(),
                    dist.exploration().mean(),
                    dist.riskTolerance().mean(),
                    dist.trustPropensity().mean()
            );
            double diversity = (dist.aggression().standardDeviation()
                    + dist.cooperation().standardDeviation()
                    + dist.sociability().standardDeviation()
                    + dist.exploration().standardDeviation()
                    + dist.riskTolerance().standardDeviation()
                    + dist.trustPropensity().standardDeviation()) / 6.0;

            summaries.add(new EvolutionaryTrend.GenerationSummary(
                    gen,
                    count,
                    surviving,
                    (double) surviving / count,
                    sumAge / count,
                    sumOffspring / count,
                    meanTraits,
                    diversity
            ));
        }

        summaries.sort(Comparator.comparingInt(EvolutionaryTrend.GenerationSummary::generation));
        int m = summaries.size();
        double[] gens = new double[m];
        double[] agg = new double[m];
        double[] coop = new double[m];
        double[] soc = new double[m];
        double[] exp = new double[m];
        double[] risk = new double[m];
        double[] trust = new double[m];

        for (int i = 0; i < m; i++) {
            EvolutionaryTrend.GenerationSummary gs = summaries.get(i);
            gens[i] = gs.generation();
            agg[i] = gs.meanTraits().aggression();
            coop[i] = gs.meanTraits().cooperation();
            soc[i] = gs.meanTraits().sociability();
            exp[i] = gs.meanTraits().exploration();
            risk[i] = gs.meanTraits().riskTolerance();
            trust[i] = gs.meanTraits().trustPropensity();
        }

        double diversityChange = m >= 2
                ? summaries.get(m - 1).traitDiversity() - summaries.get(0).traitDiversity()
                : 0.0;

        return new EvolutionaryTrend(
                summaries,
                linearSlope(gens, agg),
                linearSlope(gens, coop),
                linearSlope(gens, soc),
                linearSlope(gens, exp),
                linearSlope(gens, risk),
                linearSlope(gens, trust),
                diversityChange
        );
    }

    public static double linearSlope(double[] xs, double[] ys) {
        if (xs == null || ys == null || xs.length != ys.length || xs.length < 2) {
            return 0.0;
        }
        int n = xs.length;
        double sumX = 0.0;
        double sumY = 0.0;
        for (int i = 0; i < n; i++) {
            sumX += xs[i];
            sumY += ys[i];
        }
        double meanX = sumX / n;
        double meanY = sumY / n;

        double num = 0.0;
        double den = 0.0;
        for (int i = 0; i < n; i++) {
            double dx = xs[i] - meanX;
            num += dx * (ys[i] - meanY);
            den += dx * dx;
        }
        if (Math.abs(den) <= EPSILON) {
            return 0.0;
        }
        return num / den;
    }
}
