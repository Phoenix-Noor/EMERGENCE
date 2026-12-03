# EMERGENCE — Architecture

## Architectural Principles
1. **UI Independence:** `com.emergence.core`, `world`, `agent`, `decision`, `game`, `swarm`, `social`, `ecosystem`, `analytics`, and `persistence` have zero dependency on JavaFX. All simulation logic, statistical computations, batch experiments, CSV exports, and SQLite persistence operate headlessly.
2. **Deterministic Execution:** All randomness flows through `DeterministicRandom` seeded from `SimulationConfig.randomSeed`, guaranteeing bit-reproducible runs for identical configurations and seeds.
3. **Consistent Snapshot Decisions:** Agents perceive the world state and choose actions against a consistent snapshot before actions are resolved in deterministic `Agent.id` order, preventing iteration-order bias.
4. **Thread-Safe Simulation & UI Separation:** Simulation ticks mutate world state on a single synchronized thread (`emergence-sim-thread` or test caller), background experiments execute on a dedicated `emergence-experiment-worker` daemon executor (`javafx.concurrent.Task` with cooperative cancellation), and JavaFX UI updates run exclusively on the JavaFX Application Thread via `Platform.runLater`.

## Package Architecture
- `com.emergence.core` — Simulation coordinator (`Simulation`), `SimulationContext`, `SimulationConfig`, `SimulationClock`, `DeterministicRandom`, `EventBus`, `SimulationModule`, `SimulationState`
- `com.emergence.world` — 2D `World` grid, `Cell`, `Terrain` (`GRASSLAND`, `FOREST`, `WATER`, `HAZARD`), `Position`, spatial queries, and linear resource regeneration
- `com.emergence.agent` — `Agent`, `AgentTraits`, `AgentMemory`, `Perception`, `AgentState`, `AgentSurvivalRecord`
- `com.emergence.decision` — Rule-constrained + utility-based `DecisionEngine`, `UtilityEvaluator`, `UtilityWeights`, `DecisionRecord`, `LivingWorldStrategy`, and concrete `Action`s (`MoveAction`, `ConsumeResourceAction`, `ReproduceAction`, `RestAction`)
- `com.emergence.game` — Repeated Prisoner's Dilemma (`PayoffMatrix`, `RepeatedGame`, `GameTheoryEngine`, `InteractionOutcome`, `GameMove`) and 6 strategies (`ALWAYS_COOPERATE`, `ALWAYS_DEFECT`, `TIT_FOR_TAT`, `RANDOM`, `CONDITIONAL_COOPERATION`, `RESOURCE_MAXIMIZER`)
- `com.emergence.swarm` — Reynolds flocking (`FlockingEngine`), leaderless dynamic `GroupManager` & `AgentGroup`, collective resource sharing (`NavigationEngine`)
- `com.emergence.social` — Directed relationship graph (`SocialNetwork`, `Relationship`), trust & reputation evolution, TTL-bounded `InformationDiffusion`, `SocialLearningEngine`
- `com.emergence.ecosystem` — `ReproductionEngine` (trait inheritance, bounded mutation, strategy inheritance/mutation) and `EvolutionEngine` (generational snapshots & diversity)
- `com.emergence.analytics` — `AnalyticsEngine`, `MetricsSnapshot`, `StatisticalAnalyzer`, `ExperimentRunner`, `ExperimentConfig`, `ExperimentPresets`, `ExperimentComparison`, `CsvExporter`
- `com.emergence.persistence` — `DatabaseManager` (SQLite JDBC), `EmergenceRepository`, `ConfigManager` (Jackson JSON), `DatabaseCsvExporter`, `PersistenceException`
- `com.emergence.ui` — `EmergenceApp`, `WorldRenderer`, `AnalyticsDashboardPane`, `ExperimentLabPane`, `DatabaseHistoryPane`, `UiHelpers`, `Launcher`, dark theme stylesheet (`styles/emergence-dark.css`)

## Tick Execution Order
1. Advance `SimulationClock` tick counter.
2. Regenerate world resources (`World.regenerateResources()`).
3. Collect living agents sorted deterministically by `Agent.id`.
4. Generate `Perception` and select `Action` for each agent against a consistent snapshot.
5. Validate and execute planned actions in deterministic `Agent.id` order.
6. Apply base metabolism, age increment, and environmental hazard damage.
7. Commit pending offspring and record deceased agents (`AgentSurvivalRecord`) before removal.
8. Update registered `SimulationModule` instances in deterministic order:
   1. `GameTheoryEngine`
   2. `GroupManager`
   3. `NavigationEngine`
   4. `SocialNetwork`
   5. `InformationDiffusion`
   6. `SocialLearningEngine`
   7. `EvolutionEngine`
   8. `AnalyticsEngine` (captures end-of-tick state at configured `analyticsSampleInterval`)

## SQLite Persistence Schema
`DatabaseManager` enables `PRAGMA foreign_keys = ON` and initializes six relational tables:
- `simulation_configs` — Indexed simulation parameters + full JSON payload
- `simulation_sessions` — Session metadata, status, tick counts, and population summary
- `analytics_metrics` — Tick-level time-series metrics indexed by `(session_id, tick)`
- `population_statistics` — Mean traits, JSON trait distribution, JSON strategy distribution, and trait-survival correlations
- `experiment_configs` — Experiment definitions, seed lists, and base configurations
- `experiment_results` — Individual seeded run summaries linked to both `experiment_configs` and `simulation_sessions`
