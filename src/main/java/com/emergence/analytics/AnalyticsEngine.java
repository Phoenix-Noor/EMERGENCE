package com.emergence.analytics;

import com.emergence.agent.Agent;
import com.emergence.agent.AgentTraits;
import com.emergence.core.SimulationContext;
import com.emergence.core.SimulationModule;
import com.emergence.ecosystem.EvolutionEngine;
import com.emergence.game.GameTheoryEngine;
import com.emergence.game.StrategyType;
import com.emergence.social.SocialNetwork;
import com.emergence.swarm.GroupManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Collects simulation-wide historical metrics at configurable tick intervals.
 * Independent of JavaFX and suitable for both UI dashboards and headless experiments.
 */
public final class AnalyticsEngine implements SimulationModule {

    private final GameTheoryEngine gameTheoryEngine;
    private final GroupManager groupManager;
    private final SocialNetwork socialNetwork;
    private final EvolutionEngine evolutionEngine;

    private final List<MetricsSnapshot> history = new ArrayList<>();
    private MetricsSnapshot latestSnapshot;

    private int initialPopulation;
    private long lastSampleTick;
    private long lastTotalBirths;
    private long lastTotalDeaths;
    private double lastTotalResourcesConsumed;

    public AnalyticsEngine() {
        this(null, null, null, null);
    }

    public AnalyticsEngine(
            GameTheoryEngine gameTheoryEngine,
            GroupManager groupManager,
            SocialNetwork socialNetwork,
            EvolutionEngine evolutionEngine
    ) {
        this.gameTheoryEngine = gameTheoryEngine;
        this.groupManager = groupManager;
        this.socialNetwork = socialNetwork;
        this.evolutionEngine = evolutionEngine;
    }

    @Override
    public void initialize(SimulationContext context) {
        history.clear();
        latestSnapshot = null;
        initialPopulation = context.getLivingPopulationCount();
        lastSampleTick = context.getClock().getCurrentTick();
        lastTotalBirths = context.getTotalBirths();
        lastTotalDeaths = context.getTotalDeaths();
        lastTotalResourcesConsumed = context.getTotalResourcesConsumed();

        MetricsSnapshot baseline = captureSnapshot(context, 0L);
        recordSnapshot(baseline, context.getConfig().getAnalyticsMaxHistory());
    }

    @Override
    public void update(SimulationContext context) {
        long tick = context.getClock().getCurrentTick();
        int interval = Math.max(1, context.getConfig().getAnalyticsSampleInterval());
        if (tick % interval != 0) {
            return;
        }
        long elapsedTicks = Math.max(1L, tick - lastSampleTick);
        MetricsSnapshot snapshot = captureSnapshot(context, elapsedTicks);
        recordSnapshot(snapshot, context.getConfig().getAnalyticsMaxHistory());

        lastSampleTick = tick;
        lastTotalBirths = snapshot.totalBirths();
        lastTotalDeaths = snapshot.totalDeaths();
        lastTotalResourcesConsumed = snapshot.totalResourcesConsumed();
    }

    /**
     * Captures an immediate snapshot without mutating interval baselines or history.
     */
    public MetricsSnapshot sampleNow(SimulationContext context) {
        long elapsedTicks = Math.max(0L, context.getClock().getCurrentTick() - lastSampleTick);
        return captureSnapshot(context, elapsedTicks);
    }

    private void recordSnapshot(MetricsSnapshot snapshot, int maxHistory) {
        latestSnapshot = snapshot;
        history.add(snapshot);
        int limit = Math.max(1, maxHistory);
        while (history.size() > limit) {
            history.remove(0);
        }
    }

    private MetricsSnapshot captureSnapshot(SimulationContext context, long elapsedTicks) {
        long tick = context.getClock().getCurrentTick();
        List<Agent> agents = context.getAgents();

        int livingCount = 0;
        double sumEnergy = 0.0;
        double sumHealth = 0.0;
        double sumAge = 0.0;
        double sumGen = 0.0;
        int maxGen = 0;

        double sAgg = 0.0, sCoop = 0.0, sSoc = 0.0, sExp = 0.0, sRisk = 0.0, sTrust = 0.0;
        Map<StrategyType, Long> strategyDist = new EnumMap<>(StrategyType.class);
        for (StrategyType type : StrategyType.values()) {
            strategyDist.put(type, 0L);
        }

        for (Agent agent : agents) {
            if (!agent.isAlive()) {
                continue;
            }
            livingCount++;
            sumEnergy += agent.getEnergy();
            sumHealth += agent.getHealth();
            sumAge += agent.getAge();
            sumGen += agent.getGeneration();
            if (agent.getGeneration() > maxGen) {
                maxGen = agent.getGeneration();
            }
            strategyDist.merge(agent.getStrategyType(), 1L, Long::sum);

            AgentTraits t = agent.getTraits();
            sAgg += t.aggression();
            sCoop += t.cooperation();
            sSoc += t.sociability();
            sExp += t.exploration();
            sRisk += t.riskTolerance();
            sTrust += t.trustPropensity();
        }

        double avgEnergy = livingCount == 0 ? 0.0 : sumEnergy / livingCount;
        double avgHealth = livingCount == 0 ? 0.0 : sumHealth / livingCount;
        double avgAge = livingCount == 0 ? 0.0 : sumAge / livingCount;
        double avgGen = livingCount == 0 ? 0.0 : sumGen / livingCount;

        AgentTraits meanTraits;
        double diversity;
        if (evolutionEngine != null && livingCount > 0) {
            meanTraits = evolutionEngine.getMeanTraits();
            diversity = evolutionEngine.getTraitDiversity();
            maxGen = Math.max(maxGen, evolutionEngine.getMaxGeneration());
            avgGen = evolutionEngine.getAverageGeneration();
        } else if (livingCount > 0) {
            meanTraits = new AgentTraits(
                    sAgg / livingCount, sCoop / livingCount, sSoc / livingCount,
                    sExp / livingCount, sRisk / livingCount, sTrust / livingCount
            );
            diversity = computeTraitDiversity(agents, meanTraits, livingCount);
        } else {
            meanTraits = new AgentTraits(0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
            diversity = 0.0;
        }

        long totalBirths = context.getTotalBirths();
        long totalDeaths = context.getTotalDeaths();
        long intervalBirths = Math.max(0L, totalBirths - lastTotalBirths);
        long intervalDeaths = Math.max(0L, totalDeaths - lastTotalDeaths);

        double denomPop = Math.max(1, livingCount);
        double birthRate = elapsedTicks > 0 ? (double) intervalBirths / (elapsedTicks * denomPop) : 0.0;
        double deathRate = elapsedTicks > 0 ? (double) intervalDeaths / (elapsedTicks * denomPop) : 0.0;

        long totalEver = livingCount + totalDeaths;
        double survivalRate = totalEver == 0 ? 0.0 : (double) livingCount / totalEver;

        double totalResourcesAvailable = context.getWorld().getTotalResources();
        double totalResourcesConsumed = context.getTotalResourcesConsumed();
        double intervalResourcesConsumed = Math.max(0.0, totalResourcesConsumed - lastTotalResourcesConsumed);

        double cooperationRate = gameTheoryEngine != null ? gameTheoryEngine.getCooperationFrequency() : 0.0;
        double defectionRate = gameTheoryEngine != null ? gameTheoryEngine.getDefectionFrequency() : 0.0;
        double averagePayoff = gameTheoryEngine != null ? gameTheoryEngine.getAveragePayoff() : 0.0;

        int activeGroups = groupManager != null ? groupManager.getGroupCount() : 0;
        long groupsFormed = groupManager != null ? groupManager.getTotalGroupsFormed() : 0L;
        long groupsDissolved = groupManager != null ? groupManager.getTotalGroupsDissolved() : 0L;
        double avgGroupSize = groupManager != null ? groupManager.getAverageGroupSize() : 0.0;
        double avgGroupCohesion = groupManager != null ? groupManager.getAverageCohesion() : 0.0;

        double networkDensity = socialNetwork != null ? socialNetwork.getNetworkDensity(livingCount) : 0.0;
        double avgTrust = socialNetwork != null ? socialNetwork.getAverageTrust() : 0.5;

        return new MetricsSnapshot(
                tick,
                livingCount,
                totalBirths,
                totalDeaths,
                intervalBirths,
                intervalDeaths,
                birthRate,
                deathRate,
                survivalRate,
                avgEnergy,
                avgHealth,
                avgAge,
                totalResourcesAvailable,
                totalResourcesConsumed,
                intervalResourcesConsumed,
                cooperationRate,
                defectionRate,
                averagePayoff,
                activeGroups,
                groupsFormed,
                groupsDissolved,
                avgGroupSize,
                avgGroupCohesion,
                networkDensity,
                avgTrust,
                maxGen,
                avgGen,
                diversity,
                meanTraits,
                strategyDist
        );
    }

    private static double computeTraitDiversity(List<Agent> agents, AgentTraits mean, int livingCount) {
        if (livingCount <= 0) {
            return 0.0;
        }
        double vAgg = 0, vCoop = 0, vSoc = 0, vExp = 0, vRisk = 0, vTrust = 0;
        for (Agent a : agents) {
            if (!a.isAlive()) continue;
            AgentTraits t = a.getTraits();
            vAgg += sq(t.aggression() - mean.aggression());
            vCoop += sq(t.cooperation() - mean.cooperation());
            vSoc += sq(t.sociability() - mean.sociability());
            vExp += sq(t.exploration() - mean.exploration());
            vRisk += sq(t.riskTolerance() - mean.riskTolerance());
            vTrust += sq(t.trustPropensity() - mean.trustPropensity());
        }
        return (Math.sqrt(vAgg / livingCount)
                + Math.sqrt(vCoop / livingCount)
                + Math.sqrt(vSoc / livingCount)
                + Math.sqrt(vExp / livingCount)
                + Math.sqrt(vRisk / livingCount)
                + Math.sqrt(vTrust / livingCount)) / 6.0;
    }

    private static double sq(double d) {
        return d * d;
    }

    public List<MetricsSnapshot> getHistory() {
        return Collections.unmodifiableList(history);
    }

    public MetricsSnapshot getLatestSnapshot() {
        return latestSnapshot;
    }

    public int getInitialPopulation() {
        return initialPopulation;
    }

    public List<Long> getTickTimeSeries() {
        List<Long> ticks = new ArrayList<>(history.size());
        for (MetricsSnapshot snapshot : history) {
            ticks.add(snapshot.tick());
        }
        return ticks;
    }

    public List<Integer> getPopulationTimeSeries() {
        List<Integer> pops = new ArrayList<>(history.size());
        for (MetricsSnapshot snapshot : history) {
            pops.add(snapshot.totalPopulation());
        }
        return pops;
    }

    public double getOverallSurvivalRate() {
        return latestSnapshot != null ? latestSnapshot.survivalRate() : 0.0;
    }

    public double getPopulationGrowthRate() {
        if (history.size() < 2) {
            return 0.0;
        }
        int startPop = history.get(0).totalPopulation();
        int endPop = history.get(history.size() - 1).totalPopulation();
        if (startPop <= 0) {
            return 0.0;
        }
        return (double) (endPop - startPop) / startPop;
    }

    public void clear() {
        history.clear();
        latestSnapshot = null;
    }
}
