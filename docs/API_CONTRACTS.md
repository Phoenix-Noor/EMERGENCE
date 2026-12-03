# EMERGENCE — API Contracts

## Core Interfaces

- `SimulationModule`: `initialize(SimulationContext)`, `update(SimulationContext)`, `shutdown()`.
- `Action`: `getName()`, `isValid(SimulationContext)`, `execute(SimulationContext)`.
- `AgentStrategy`: `getStrategyName()`, `chooseAction(Agent, Perception, SimulationContext)`.
- `GameStrategy`: `getType()`, `chooseMove(Agent, Agent, List<InteractionOutcome>, PayoffMatrix, DeterministicRandom)`.
- `Experiment`: `getName()`, `getDescription()`.

## Subsystems & Public Entry Points

- **Simulation Lifecycle (`com.emergence.core.Simulation`)**:
  - `stepTick()`, `start()`, `pause()`, `resume()`, `stop()`, `reset()`, `initializeWorld()`
  - Module accessors: `getGameTheoryEngine()`, `getGroupManager()`, `getNavigationEngine()`, `getSocialNetwork()`, `getInformationDiffusion()`, `getSocialLearningEngine()`, `getEvolutionEngine()`, `getAnalyticsEngine()`.
- **Analytics & Statistics (`com.emergence.analytics`)**:
  - `AnalyticsEngine`: `getHistory()`, `getLatestSnapshot()`, `sampleNow(SimulationContext)`, `getPopulationTimeSeries()`, `getTickTimeSeries()`, `getOverallSurvivalRate()`, `getPopulationGrowthRate()`.
  - `StatisticalAnalyzer`: `summarize(...)`, `pearsonCorrelation(...)`, `populationGrowthRate(...)`, `analyzeTraitDistribution(...)`, `correlateTraitsWithSurvival(...)`, `correlateTraitsWithLongevity(...)`, `correlateTraitsWithReproduction(...)`, `analyzeStrategyEffectiveness(...)`, `analyzeEvolutionaryTrends(...)`.
- **Experiments & CSV (`com.emergence.analytics`)**:
  - `ExperimentRunner`: `runSingle(...)`, `runExperiment(...)`, `runBatch(...)`, `compare(...)` with optional progress listener and cooperative `BooleanSupplier` cancellation hook.
  - `CsvExporter`: `exportRunHistory(...)`, `exportMetricsHistory(...)`, `exportExperimentRuns(...)`, `exportComparison(...)`.
- **Persistence & Configuration (`com.emergence.persistence`)**:
  - `ConfigManager`: `exportSimulationConfig(...)`, `importSimulationConfig(...)`, `exportExperimentConfig(...)`, `importExperimentConfig(...)`, `createDefaultSimulationConfig()`, `createDefaultExperimentConfig()`.
  - `EmergenceRepository`: `saveSimulationConfig(...)`, `loadSimulationConfig(...)`, `saveSimulationSession(...)`, `saveExperimentConfig(...)`, `saveExperimentRunResult(...)`, `saveExperimentSummary(...)`, `findSession(...)`, `listSessions()`, `loadSessionMetrics(...)`, `loadPopulationStatistics(...)`, `findExperimentConfig(...)`, `listExperimentConfigs()`, `loadExperimentResults(...)`.
  - `DatabaseCsvExporter`: `exportStoredMetrics(...)`, `exportStoredExperimentResults(...)`.

## Shared Data Invariants
- `Agent.id` is strictly positive and unique per simulation run.
- `AgentTraits` components (`aggression`, `cooperation`, `sociability`, `exploration`, `riskTolerance`, `trustPropensity`) are always clamped to `[0.0, 1.0]`.
- `Cell.resourceAmount` is always in `[0.0, maxResource]`.
- `Agent.energy` is in `[0.0, maxEnergy]` and `Agent.health` is in `[0.0, maxHealth]`.
- Dead agents (`!agent.isAlive()`) are archived as immutable `AgentSurvivalRecord` snapshots and removed at the end of each tick; dead agents never execute actions.
- `SimulationConfig.validate()` enforces positive dimensions/energies/intervals, `maxPopulation >= initialPopulation`, densities/rates in `[0.0, 1.0]`, and `waterFraction + forestFraction + hazardFraction <= 1.0`.
- `StatisticalAnalyzer` methods never throw on empty/null datasets or zero-variance inputs and return `StatisticalSummary.EMPTY`, `TraitCorrelationReport.EMPTY`, `EvolutionaryTrend.EMPTY`, or `0.0` safely.
