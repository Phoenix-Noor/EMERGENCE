# EMERGENCE — Project Evaluation Guide, Parameters Reference & Viva Q&A

> **Note:** All architectural details, class/method names, formulas, defaults, and test counts in this document are verified directly against the current codebase (with the `com.emergence.xai` Explainable AI layer removed).

---

## Table of Contents
1. [Project Overview & Architecture](#1-project-overview--architecture)
2. [Java, Maven & Runtime Parameters](#2-java-maven--runtime-parameters)
3. [Individual Project Parameters (Food, Resources, Terrain, Agents, Subsystems)](#3-individual-project-parameters-food-resources-terrain-agents-subsystems)
4. [Evaluation & Viva Questions and Answers](#4-evaluation--viva-questions-and-answers)
   - [A. Architecture, Determinism & Concurrency](#a-architecture-determinism--concurrency)
   - [B. World, Food, Resources & Terrain](#b-world-food-resources--terrain)
   - [C. Agent Architecture & Decision-Making](#c-agent-architecture--decision-making)
   - [D. Game Theory & Repeated Interactions](#d-game-theory--repeated-interactions)
   - [E. Swarm Intelligence & Collective Navigation](#e-swarm-intelligence--collective-navigation)
   - [F. Social Networks, Diffusion & Social Learning](#f-social-networks-diffusion--social-learning)
   - [G. Evolution, Genetics & Natural Selection](#g-evolution-genetics--natural-selection)
   - [H. Analytics, Statistics & Headless Experiments](#h-analytics-statistics--headless-experiments)
   - [I. Persistence (SQLite & JSON) and Desktop UI](#i-persistence-sqlite--json-and-desktop-ui)
   - [J. Testing, Edge Cases & Scientific Limitations](#j-testing-edge-cases--scientific-limitations)

---

## 1. Project Overview & Architecture

**EMERGENCE** (*"Simple Rules. Complex Worlds."*) is a deterministic, discrete-tick, multi-agent artificial-life simulation platform and scientific laboratory written in **Java 21 LTS** and **JavaFX 21**.

### Core Packages
| Package | Responsibility |
|---|---|
| `com.emergence.core` | Simulation coordinator (`Simulation`), `SimulationContext`, `SimulationConfig`, `SimulationClock`, `DeterministicRandom`, `EventBus`, `SimulationModule`, `SimulationState` |
| `com.emergence.world` | 2D `World` grid, `Cell`, `Terrain`, `Position`, spatial neighborhood queries, linear resource regeneration |
| `com.emergence.agent` | `Agent`, `AgentTraits`, `AgentMemory`, `Perception`, `AgentState`, `AgentSurvivalRecord` |
| `com.emergence.decision` | `DecisionEngine`, `UtilityEvaluator`, `UtilityWeights`, `UtilityBreakdown`, `DecisionRecord`, `LivingWorldStrategy`, concrete `Action` classes (`MoveAction`, `ConsumeResourceAction`, `ReproduceAction`, `RestAction`) |
| `com.emergence.game` | Repeated Prisoner's Dilemma (`PayoffMatrix`, `RepeatedGame`, `GameTheoryEngine`, `InteractionOutcome`, `GameMove`, `StrategyType`, `GameStrategies`) |
| `com.emergence.swarm` | Reynolds flocking (`FlockingEngine`), leaderless dynamic grouping (`GroupManager`, `AgentGroup`), collective resource sharing (`NavigationEngine`) |
| `com.emergence.social` | Directed trust graph (`SocialNetwork`, `Relationship`), TTL-bounded hop-by-hop `InformationDiffusion`, `InformationMessage`, strategy imitation & contagion (`SocialLearningEngine`) |
| `com.emergence.ecosystem` | `ReproductionEngine` (trait inheritance, mutation, strategy inheritance) and `EvolutionEngine` (population trait stats, diversity, generational tracking) |
| `com.emergence.analytics` | `AnalyticsEngine`, `MetricsSnapshot`, `StatisticalAnalyzer`, `ExperimentRunner`, `ExperimentConfig`, `ExperimentPresets`, `ExperimentComparison`, `CsvExporter` |
| `com.emergence.persistence` | `DatabaseManager` (SQLite JDBC), `EmergenceRepository`, `ConfigManager` (Jackson JSON), `DatabaseCsvExporter`, `PersistenceException` |
| `com.emergence.ui` | `EmergenceApp`, `Launcher`, `WorldRenderer`, `AnalyticsDashboardPane`, `ExperimentLabPane`, `DatabaseHistoryPane`, `UiHelpers` |

### Tick Execution Order (`Simulation.stepTick()`)
1. Advance `SimulationClock` tick counter.
2. Regenerate world food resources (`World.regenerateResources()`).
3. Snapshot all living agents sorted deterministically by `Agent.id`.
4. Build bounded `Perception` for each living agent against the consistent snapshot and select a planned `Action` via `AgentStrategy`.
5. Validate (`isValid`) and execute (`execute`) planned actions in deterministic `Agent.id` order.
6. Increment age, decrement reproduction cooldown, deduct `baseMetabolismCost`, and apply `hazardDamage` (plus hazard memory recording) if standing on `Terrain.HAZARD`.
7. Commit pending offspring (`commitPendingOffspring()`) and archive/remove dead agents (`removeDeadAgents()` -> `AgentSurvivalRecord`).
8. Update registered `SimulationModule` instances in deterministic order:
   1. `GameTheoryEngine`
   2. `GroupManager`
   3. `NavigationEngine`
   4. `SocialNetwork`
   5. `InformationDiffusion`
   6. `SocialLearningEngine`
   7. `EvolutionEngine`
   8. `AnalyticsEngine`

---

## 2. Java, Maven & Runtime Parameters

### 2.1 Maven Build Properties (`pom.xml`)
| Property / Setting | Value | Purpose |
|---|---|---|
| `groupId` / `artifactId` | `com.emergence` : `emergence` | Maven coordinates |
| `version` | `0.1.0-SNAPSHOT` | Project artifact version |
| `packaging` | `jar` | Standard JAR packaging |
| `project.build.sourceEncoding` | `UTF-8` | Source and resource character encoding |
| `maven.compiler.source` | `21` | Java 21 source compatibility |
| `maven.compiler.target` | `21` | Java 21 bytecode target |
| `maven.compiler.release` | `21` | Enforces Java 21 standard API + language features (`record`, switch expressions, pattern matching, text blocks) |
| `javafx.version` | `21.0.5` | `javafx-controls` & `javafx-fxml` desktop UI framework |
| `junit.version` | `5.11.3` | JUnit Jupiter (`test` scope) for all 12 test suites |
| `slf4j.version` | `2.0.16` | Logging facade (`slf4j-api`) |
| `logback.version` | `1.5.12` | Concrete logging backend (`logback-classic`, configured via `src/main/resources/logback.xml`) |
| `sqlite.version` | `3.47.0.0` | `sqlite-jdbc` driver for `emergence-lab.db` and `:memory:` test DBs |
| `jackson.version` | `2.18.1` | `jackson-databind` for strict JSON config serialization/validation |

### 2.2 Maven Plugins (`pom.xml`)
| Plugin | Version | Configuration & Role |
|---|---|---|
| `maven-compiler-plugin` | `3.13.0` | Compiles Java 21 sources using `<release>21</release>` |
| `maven-surefire-plugin` | `3.5.2` | Runs JUnit 5 test suites (`mvn test`) |
| `javafx-maven-plugin` | `0.0.8` | Launches desktop GUI via `mvn javafx:run` with `<mainClass>com.emergence.ui.EmergenceApp</mainClass>` |

### 2.3 Entry Points, JVM Flags & Concurrency Constructs
- **`EmergenceApp.java`**: Main `javafx.application.Application` subclass. Also has `EmergenceApp(DatabaseManager customDatabaseManager)` constructor for injecting an in-memory SQLite DB during automated JavaFX tests (`Phase7UiAndLabTest`).
- **`Launcher.java`**: Non-`Application` wrapper (`Application.launch(EmergenceApp.class, args)`) allowing execution in unnamed module environments where direct `Application` main execution is restricted by the JavaFX launcher check.
- **CLI / Maven Execution Parameters**:
  - `mvn test`: Compiles and executes all 51 unit/integration tests.
  - `mvn javafx:run`: Launches the 4-tab JavaFX Scientific Laboratory window.
  - `-o` (offline) and `-Daether.syncContext.named.factory=noop`: Useful in offline/restricted environments to skip Maven Central checks and file-lock creation inside `.m2/repository/.locks`.
  - `--enable-native-access=ALL-UNNAMED`: Optional JDK 21+ JVM flag to suppress native-access warnings from `sqlite-jdbc`'s `SQLiteJDBCLoader`.
- **Java Threading & Synchronization Parameters**:
  - `simLock` (`private final Object simLock = new Object()`): Monitor lock in `EmergenceApp` synchronizing simulation stepping/mutation (`emergence-sim-thread`) with UI reads and DB saves.
  - `executor` (`Executors.newSingleThreadScheduledExecutor`, daemon thread `"emergence-sim-thread"`): Fires `stepTick()` at fixed intervals of `Math.max(10L, 1000L / ticksPerSecond)` ms.
  - `experimentExecutor` (`Executors.newSingleThreadExecutor`, daemon thread `"emergence-experiment-worker"`): Executes headless `ExperimentRunner` tasks via `javafx.concurrent.Task<ExperimentComparison>`.
  - `activeCancelFlag` (`AtomicBoolean`): Cooperative cancellation flag checked between ticks/runs inside `ExperimentRunner`.
  - `Platform.runLater(...)`: Marshals all JavaFX scene graph updates back onto the JavaFX Application Thread.

### 2.4 Notable Java Language & API Parameter Patterns Used
- **Java `record` Types**: Immutable value carriers with compact validation constructors — e.g., `AgentTraits`, `Position`, `UtilityWeights`, `UtilityBreakdown`, `DecisionRecord`, `InteractionOutcome`, `InformationMessage`, `MetricsSnapshot`, `StatisticalSummary`, `TraitCorrelationReport`, `ExperimentSummary`, `ExperimentComparison`, `AgentSurvivalRecord`, and all `Persisted*Record` types.
- **Functional Parameters**:
  - `BooleanSupplier isCancelled` in `ExperimentRunner` for cooperative cancellation.
  - `ProgressListener` (`onProgress(int completedRuns, int totalRuns, String message)`) for background UI progress updates.
  - `Supplier<Simulation> simulationSupplier` and `Runnable onDatabaseUpdated` passed into `DatabaseHistoryPane` and `ExperimentLabPane` to decouple UI panes from `EmergenceApp`.
- **SQLite Connection Parameters**:
  - `jdbc:sqlite:<absPath>` (defaults to `emergence-lab.db` in working directory) or `jdbc:sqlite::memory:`.
  - `PRAGMA foreign_keys = ON;` enforced on every connection in `DatabaseManager.initialize()`.

---

## 3. Individual Project Parameters (Food, Resources, Terrain, Agents, Subsystems)

All primary configuration parameters reside in `com.emergence.core.SimulationConfig` and are validated by `SimulationConfig.validate()`.

### 3.1 World & Spatial Grid Parameters
| Java Parameter (`SimulationConfig`) | Type | Default | Valid Constraint | Behavioral Role |
|---|---|---|---|---|
| `worldWidth` | `int` | `100` | `> 0` | Number of grid columns (`x ∈ [0, worldWidth - 1]`). |
| `worldHeight` | `int` | `100` | `> 0` | Number of grid rows (`y ∈ [0, worldHeight - 1]`). |
| `wrapEdges` | `boolean` | `false` | `true` / `false` | When `true`, grid wraps toroidally (`((x % width) + width) % width`); when `false`, coordinates clamp to grid bounds and out-of-bounds moves are impassable. |
| `randomSeed` | `long` | `42L` | Any `long` | Seed for `DeterministicRandom` (wrapping `java.util.Random(seed)`), guaranteeing exact bit-reproducible runs. |
| `ticksPerSecond` | `int` | `10` | `> 0` | Target UI playback speed (`Speed (TPS)` slider, range `1–60` in UI; delay = `max(10, 1000 / tps)` ms). |

### 3.2 Food & Resource Parameters
| Java Parameter / Constant | Location | Default | Valid Constraint | Behavioral Role |
|---|---|---|---|---|
| `initialFoodCellDensity` | `SimulationConfig` | `0.18` | `[0.0, 1.0]` | Probability that a passable `GRASSLAND` or `FOREST` cell starts with food at tick 0. |
| `maxCellResource` | `SimulationConfig` | `25.0` | `> 0` | Maximum food units ($R_{\max}$) a single `Cell` can hold. Invariant: `0.0 <= resourceAmount <= maxResource`. |
| `resourceRegenerationRate` | `SimulationConfig` | `0.35` | `>= 0` | Food units added per tick ($G$) on fertile food cells during `World.regenerateResources()`. |
| `foodConsumptionAmount` | `SimulationConfig` | `12.0` | `double` | Maximum food units an agent attempts to eat in a single `ConsumeResourceAction`. |

#### How Food & Resources Work Mechanically:
1. **Initialization (`World.initializeGrid`)**:
   - Only `GRASSLAND` and `FOREST` cells can hold or regenerate food (`WATER` and `HAZARD` always have `0` regeneration).
   - With probability `initialFoodCellDensity`, a fertile cell starts with `maxCellResource * (0.4 + 0.6 * random.nextDouble())` (i.e., **40%–100%** of `maxCellResource`) and full `resourceRegenerationRate`.
   - Otherwise, with a **25%** probability (`0.25`), the empty cell becomes a slow-regenerating patch with `0.5 * resourceRegenerationRate` and `0.0` initial food. The remaining cells are barren (`0.0` initial food, `0.0` regeneration).
2. **Regeneration (`Cell.regenerate`)**:
   - Executed at stage 1 of every tick on passable non-hazard cells:
     $$R(t+1) = \min(R_{\max},\; R(t) + \text{regenerationRate})$$
3. **Consumption (`ConsumeResourceAction`)**:
   - Valid only if `cell.getResourceAmount() > 0.0` and `agent.getEnergy() < agent.getMaxEnergy()`.
   - Requested amount = `min(foodConsumptionAmount, maxEnergy - energy)`.
   - Deducts `consumed = min(cell.resourceAmount, requested)` from the cell, records `context.recordResourceConsumed(consumed)`, adds `+consumed` to agent energy, and restores `+0.25 * consumed` to agent health.
   - Updates `AgentMemory`: remembers the cell if food remains (`> 0.0`), or forgets it if depleted (`<= 0.0`).

### 3.3 Terrain Parameters
| Java Parameter / Enum | Location | Default | Constraint | Properties & Behavioral Effect |
|---|---|---|---|---|
| `waterFraction` | `SimulationConfig` | `0.08` | `>= 0.0` | Probability of a cell being `WATER`. Sum of all three fractions must be `<= 1.0`. |
| `forestFraction` | `SimulationConfig` | `0.18` | `>= 0.0` | Probability of a cell being `FOREST`. |
| `hazardFraction` | `SimulationConfig` | `0.03` | `>= 0.0` | Probability of a cell being `HAZARD`. Remainder (`~0.71` by default) becomes `GRASSLAND`. |
| `hazardDamage` | `SimulationConfig` | `10.0` | `double` | Health deducted each tick an agent ends its turn on a `HAZARD` cell. |

#### `Terrain` Enum Intrinsic Constants (`com.emergence.world.Terrain`):
| Terrain | `passableByDefault` | `movementCostMultiplier` | `hazardSeverity` | Notes |
|---|---|---|---|---|
| `GRASSLAND` | `true` | `1.0` | `0.0` | Standard fertile terrain; baseline movement cost. |
| `FOREST` | `true` | `1.4` | `0.0` | Fertile terrain; **40% higher** movement energy cost. |
| `WATER` | `false` | `2.0` | `0.0` | Impassable barrier; holds no food; agents cannot spawn or step onto it. |
| `HAZARD` | `true` | `1.2` | `1.0` | Passable trap; inflicts `hazardDamage` health loss per tick and gets stored in `AgentMemory.knownHazards`. |

### 3.4 Agent Vitals, Metabolism & Memory Parameters
| Java Parameter / Constant | Location | Default | Constraint | Behavioral Role |
|---|---|---|---|---|
| `initialPopulation` | `SimulationConfig` | `100` | `>= 0` | Number of generation-1 agents spawned on random passable non-hazard cells at tick 0. |
| `maxPopulation` | `SimulationConfig` | `400` | `>= initialPopulation` | Carrying capacity cap; `spawnAgent` and `queueOffspring` return `null` when `agents.size() + pendingOffspring.size() >= maxPopulation`. |
| `initialAgentEnergy` | `SimulationConfig` | `60.0` | `>= 0` | Starting energy for initial population. (Offspring start with `0.9 * reproductionEnergyCost`.) |
| `maxAgentEnergy` | `SimulationConfig` | `100.0` | `> 0` | Upper bound on energy. Energy reaching `<= 0.0` sets `AgentState.DEAD`. |
| `initialAgentHealth` | `SimulationConfig` | `100.0` | `>= 0` | Starting health for all agents. |
| `maxAgentHealth` | `SimulationConfig` | `100.0` | `> 0` | Upper bound on health. Health reaching `<= 0.0` sets `AgentState.DEAD`. |
| `baseMetabolismCost` | `SimulationConfig` | `0.6` | `double` | Energy subtracted from every living agent every tick regardless of action. |
| `movementEnergyCost` | `SimulationConfig` | `0.5` | `double` | Base energy cost of `MoveAction`, multiplied by destination `Terrain.movementCostMultiplier`. Agent must have `energy > cost` to move. |
| `defaultPerceptionRadius` | `SimulationConfig` | `5` | `>= 0` | Grid radius (`(2r+1) × (2r+1)` square for `visibleCells`, Manhattan distance `<= r` for `nearbyAgents`). |
| `RestAction` health recovery | `RestAction` | `+0.5` | Fixed constant | Health restored per tick when an agent executes `REST`. |
| `AgentMemory.DEFAULT_CAPACITY` | `AgentMemory` | `20` | `> 0` | LRU-style bounded `Deque` capacity for each of: `knownResourceLocations`, `knownHazards`, `recentEvents`, and `interactionHistory`. |

### 3.5 Reproduction & Life-Cycle Parameters
| Java Parameter | Location | Default | Behavioral Role |
|---|---|---|---|
| `reproductionMinAge` | `SimulationConfig` | `15` | Minimum agent age (ticks) required to reproduce. |
| `reproductionMinEnergy` | `SimulationConfig` | `75.0` | Minimum parent energy required before `ReproduceAction.isValid` returns `true`. |
| `reproductionMinHealth` | `SimulationConfig` | `70.0` | Minimum parent health required to reproduce. |
| `reproductionEnergyCost` | `SimulationConfig` | `35.0` | Energy deducted from parent upon reproduction; offspring receives `0.9 * reproductionEnergyCost` (`31.5` by default). |
| `reproductionCooldownTicks` | `SimulationConfig` | `12` | Ticks parent must wait after reproducing before reproducing again. |

### 3.6 Evolution & Genetic Trait Parameters
| Java Parameter / Constant | Location | Default | Constraint | Behavioral Role |
|---|---|---|---|---|
| `evolutionEnabled` | `SimulationConfig` | `true` | `boolean` | Enables/disables trait mutation and strategy mutation during reproduction. |
| `mutationRate` | `SimulationConfig` | `0.25` | `[0.0, 1.0]` | Independent per-trait probability of mutating each of the 6 traits on reproduction. |
| `mutationStrength` | `SimulationConfig` | `0.10` | `>= 0.0` | Maximum uniform delta (`delta ∈ [-strength, +strength]`) applied to a mutated trait before clamping to `[0.0, 1.0]`. |
| `strategyInheritanceEnabled` | `SimulationConfig` | `true` | `boolean` | If `true`, offspring inherits parent's `StrategyType` (with `8%` mutation chance if evolution is enabled); if `false`, offspring's strategy is derived from its `childTraits`. |
| `STRATEGY_MUTATION_PROBABILITY` | `ReproductionEngine` | `0.08` | Fixed constant | 8% chance per birth (when both `evolutionEnabled` and `strategyInheritanceEnabled` are `true`) to pick a random `StrategyType`. |
| `EvolutionEngine.MAX_HISTORY` | `EvolutionEngine` | `300` | Fixed constant | Maximum `TraitDistributionSnapshot` records retained in memory. |

#### Heritable `AgentTraits` (`[0.0, 1.0]` each):
1. `aggression`: Influences initial strategy assignment (`>= 0.78 && coop < 0.35` -> `ALWAYS_DEFECT`; `>= 0.55` -> `RESOURCE_MAXIMIZER`).
2. `cooperation`: Influences strategy assignment (`>= 0.78 && aggr < 0.35` -> `ALWAYS_COOPERATE`), `ReproduceAction` social utility (`0.9 * (0.5 + cooperation)`), and non-group resource sharing (`cooperation >= 0.4`).
3. `sociability`: Scales utility `wSocial = socialWeight * (0.5 + sociability)` and Reynolds cohesion (`cohesionWeight * (0.4 + sociability)`).
4. `exploration`: Boosts `MoveAction` resource score (`+0.1 * exploration`) when no visible food is present.
5. `riskTolerance`: Reduces risk sensitivity in `UtilityEvaluator`: `wRisk = riskWeight * (1.5 - riskTolerance)`.
6. `trustPropensity`: Sets initial trust baseline (`trustPropensity + delta`) on new `SocialNetwork` edges, influences `TIT_FOR_TAT` (`>= 0.5`) and `CONDITIONAL_COOPERATION` first-move trust (`>= 0.45`).

### 3.7 Decision Engine & Utility Parameters
| Parameter / Formula | Location | Value / Definition |
|---|---|---|
| `UtilityWeights.DEFAULT` | `UtilityWeights` | `survivalWeight = 1.5`, `resourceWeight = 1.2`, `socialWeight = 0.8`, `riskWeight = 1.3` |
| **Utility Equation** | `UtilityEvaluator` | $U(a) = w_{\text{surv}} \cdot \text{survival}(a) + w_{\text{res}} \cdot \text{resources}(a) + w_{\text{soc}} \cdot \text{social}(a) - w_{\text{risk}} \cdot \text{risk}(a)$ |
| **Dynamic Weight Modulation** | `UtilityEvaluator` | `wSurvival = base * (1 + (1 - energyRatio))`; `wResource = base * (1 + 0.5*(1 - energyRatio))`; `wSocial = base * (0.5 + sociability)`; `wRisk = base * (1.5 - riskTolerance)` |
| `AgentBehaviorMode` | `AgentBehaviorMode` | `DECISION_ENGINE` (`UtilityDecisionEngine`) vs `LIVING_WORLD` (`LivingWorldStrategy` 5-rule priority heuristic) |

### 3.8 Game Theory Parameters
| Java Parameter / Constant | Location | Default | Behavioral Role |
|---|---|---|---|
| `gameTheoryEnabled` | `SimulationConfig` | `true` | Toggles repeated Prisoner's Dilemma pairing each tick. |
| `interactionRadius` | `SimulationConfig` | `2` | Maximum Manhattan distance to pair an agent with its nearest eligible partner (at most 1 interaction per agent per tick). |
| `initialStrategyOverride` | `SimulationConfig` | `null` | Forces all spawned initial agents to a specific `StrategyType`; `null` assigns strategy from traits (`Trait-Assigned`). |
| `PayoffMatrix` defaults | `PayoffMatrix` | `R=3.0, S=0.0, T=5.0, P=1.0` | Satisfies $T > R > P > S$ ($5 > 3 > 1 > 0$) and $2R > T + S$ ($6 > 5$). |
| `PAYOFF_BASELINE_NEUTRAL` | `GameTheoryEngine` | `1.5` | Baseline subtracted from payoff before scaling to energy: `deltaEnergy = (payoff - 1.5) * 0.75`. |
| `ENERGY_SCALE` | `GameTheoryEngine` | `0.75` | Converts payoff surplus/deficit to agent energy (`C-C`: `+1.125`, `D-C`: `+2.625`, `D-D`: `-0.375`, `C-D`: `-1.125`). |

### 3.9 Swarm Intelligence & Grouping Parameters
| Java Parameter / Constant | Location | Default | Behavioral Role |
|---|---|---|---|
| `swarmEnabled` | `SimulationConfig` | `true` | Enables Reynolds flocking candidate moves, dynamic grouping, and collective navigation. |
| `swarmResourceSharingEnabled` | `SimulationConfig` | `true` | Enables `NavigationEngine` sharing of cells with `resourceAmount > 1.0` and shared-memory navigation steps in `DecisionEngine`. |
| `separationRadius` | `SimulationConfig` | `2` | Euclidean distance threshold for separation repulsion vector. |
| `groupFormationRadius` | `SimulationConfig` | `6` | Manhattan radius for joining/forming `AgentGroup`s and sharing resources in `NavigationEngine`. |
| `separationWeight` | `SimulationConfig` | `1.4` | Weight of separation vector in `FlockingEngine`. |
| `alignmentWeight` | `SimulationConfig` | `1.0` | Weight of neighbor velocity alignment vector. |
| `cohesionWeight` | `SimulationConfig` | `1.1` | Base weight of cohesion vector (further scaled by `0.4 + agent.traits.sociability()`). |
| Flocking deadzone | `FlockingEngine` | `0.15` | Combined vector magnitude `< 0.15` yields no flocking step (`null`). |
| Group dispersal / merge | `GroupManager` | `> 2 * groupFormationRadius` / `<= max(1, radius / 2)` | Members farther than `2 * groupFormationRadius` leave; groups with `< 2` members dissolve; groups whose centroids are within `max(1, radius / 2)` merge. |

### 3.10 Social Network, Diffusion & Learning Parameters
| Parameter / Constant | Location | Value | Behavioral Role |
|---|---|---|---|
| `STRENGTH_DECAY_PER_TICK` | `SocialNetwork` | `0.002` | Edge strength decay per tick after `15` ticks of inactivity (`currentTick - lastInteractionTick > 15`). |
| `PRUNE_STRENGTH_THRESHOLD` | `SocialNetwork` | `0.02` | Edges decaying below `0.02` (or touching dead agents) are pruned. |
| Trust / Strength updates | `SocialNetwork` | `+0.08` (C) / `-0.15` (D); `+0.10` str; `0.25` init str | Updates directed trust and relationship strength upon each Prisoner's Dilemma interaction. |
| `MIN_TRUST_TO_SHARE` | `InformationDiffusion` | `0.35` | Minimum outgoing edge trust required to transmit/forward messages. |
| `DEFAULT_TTL_TICKS` | `InformationDiffusion` | `15` | Message time-to-live in ticks (`expirationTick = tick + 15`). |
| Origin / Relay thresholds | `InformationDiffusion` | `0.8 * foodConsumptionAmount` (rich food); `0.75` confidence decay; `>= 0.55` relay cutoff | Controls when agents originate `RESOURCE_LOCATION` (`conf=0.9`) or `HAZARD_LOCATION` (`conf=0.95`) messages and how far they hop. |
| `SocialLearningEngine.mode` | `SocialLearningEngine` | `TRUST_WEIGHTED` | Modes: `NONE`, `RANDOM_IMITATION`, `SUCCESS_BASED`, `TRUST_WEIGHTED`. |
| Learning & Contagion rates | `SocialLearningEngine` | `< 65%` energy; `0.20` adopt prob; `>= 0.50` mentor trust; `>= 0.60` contagion trust; `trust * 0.35` contagion prob | Controls when struggling agents imitate higher-energy mentors and how `signalActive` spreads. |

### 3.11 Analytics, Experiments & Presets Parameters
| Parameter | Location | Default | Constraint / Role |
|---|---|---|---|
| `analyticsSampleInterval` | `SimulationConfig` | `1` | `> 0`; ticks between `MetricsSnapshot` captures (`tick % interval == 0`). |
| `analyticsMaxHistory` | `SimulationConfig` | `2000` | `> 0`; rolling cap on retained `MetricsSnapshot` history. |
| `durationTicks` | `ExperimentConfig` | `200` | `> 0`; number of ticks per seeded run in `ExperimentRunner`. |
| `seeds` | `ExperimentConfig` | `[42L]` | Non-empty list of seeds (`withSeedRange(startSeed, runCount)`). |
| `behaviorMode` | `ExperimentConfig` | `DECISION_ENGINE` | `DECISION_ENGINE` or `LIVING_WORLD`. |

#### Built-in `ExperimentPresets` Profiles:
| Preset ID | Grid | Init/Max Pop | Ticks | Food Density / Regen / Max | Mutation Rate / Strength | Special Overrides |
|---|---|---|---|---|---|---|
| `BALANCED` | `60×60` | `50 / 200` | `80` | `0.18 / 0.35 / 25.0` | `0.25 / 0.10` | Mixed trait-assigned (`interval=2`, seeds `42..44`) |
| `SCARCITY` | `50×50` | `45 / 150` | `80` | `0.08 / 0.12 / 18.0` | `0.25 / 0.10` | Low food & slow regen (`seeds 100..102`) |
| `HIGH_MUTATION` | `50×50` | `40 / 180` | `100` | `0.28 / 0.50 / 25.0` | `0.55 / 0.22` | `reproMinAge=8`, `reproMinEnergy=60`, `reproCost=25` |
| `COOPERATIVE_SWARM` | `50×50` | `45 / 180` | `80` | `0.25 / 0.45 / 25.0` | `0.25 / 0.10` | `ALWAYS_COOPERATE`, swarm + sharing ON |
| `COMPETITIVE_DEFECTION` | `50×50` | `45 / 180` | `80` | `0.14 / 0.25 / 22.0` | `0.25 / 0.10` | `ALWAYS_DEFECT` |

---

## 4. Evaluation & Viva Questions and Answers

### A. Architecture, Determinism & Concurrency

**Q1. What is the primary scientific goal of EMERGENCE?**
> EMERGENCE is a deterministic artificial-life laboratory designed to demonstrate how simple local agent rules (bounded spatial perception, utility evaluation, pairwise Prisoner's Dilemma games, Reynolds flocking, directed social trust, and asexual genetic mutation) give rise to complex emergent macro-phenomena—such as cooperation/defection equilibria, spatial swarming, information cascades, trait selection, and carrying-capacity oscillations—without central control.

**Q2. How does EMERGENCE guarantee 100% reproducible simulations?**
> Every stochastic choice flows through a single `DeterministicRandom` instance seeded from `SimulationConfig.randomSeed` at world initialization. Furthermore, `Simulation.stepTick()` and `GameTheoryEngine.update()` sort living agents deterministically by `Agent.id` before perception, action execution, and game pairing, eliminating `HashSet`/`HashMap` iteration-order nondeterminism. Given identical `SimulationConfig` and `randomSeed`, two runs produce bit-identical populations, metrics, and game outcomes (verified by `DecisionAndGameTheoryTest.phase2SimulationIsReproducibleWithFixedSeed`).

**Q3. Why is the core simulation decoupled from JavaFX?**
> Packages `core`, `world`, `agent`, `decision`, `game`, `swarm`, `social`, `ecosystem`, `analytics`, and `persistence` have zero imports from `javafx.*`. This allows `ExperimentRunner` to run multi-seed batch experiments headlessly at maximum CPU speed, enables pure-Java unit testing without initializing a GUI toolkit, and enforces clean separation of concerns between scientific model, persistence, and presentation.

**Q4. Why does `Simulation.stepTick()` use a two-phase snapshot-then-execute cycle?**
> If agents perceived and executed immediately in a loop, agent #1 would observe and mutate the grid before agent #100 even perceived it, creating a systematic lower-ID turn-order bias. By computing all `Perception` and `Action` selections first against a consistent world snapshot (stages 2–3) and only then validating and executing actions (stages 4–5), all agents decide simultaneously, and `Action.isValid(context)` prevents race conditions (e.g., two agents consuming food that was already depleted).

**Q5. How is thread safety maintained between the simulation loop, background experiments, and the JavaFX UI?**
> Three separate execution contexts are isolated:
> 1. **Live Simulation Thread (`emergence-sim-thread`)**: Single-threaded `ScheduledExecutorService` acquiring `synchronized (simLock)` during `stepTick()`.
> 2. **JavaFX Application Thread**: Handles user controls, canvas rendering, and chart refreshes via `Platform.runLater(...)`, also synchronizing on `simLock` when reading `SimulationContext` or saving sessions.
> 3. **Experiment Worker (`emergence-experiment-worker`)**: Runs `ExperimentRunner` inside a `javafx.concurrent.Task` on a dedicated daemon executor with cooperative `AtomicBoolean` cancellation and marshals completion/progress callbacks via `Platform.runLater`.

---

### B. World, Food, Resources & Terrain

**Q6. How is food distributed and regenerated across the 2D grid?**
> During `World.initializeGrid()`, only `GRASSLAND` and `FOREST` cells are fertile (`WATER` and `HAZARD` never spawn or regenerate food). With probability `initialFoodCellDensity` (default `0.18`), a fertile cell receives `40%–100%` of `maxCellResource` (`25.0`) and full `resourceRegenerationRate` (`0.35`/tick). Otherwise, `25%` of remaining fertile cells become slow-regenerating patches (`0.5 * resourceRegenerationRate` starting at `0.0`). Every tick, `Cell.regenerate()` applies linear bounded growth: $R(t+1) = \min(R_{\max}, R(t) + G)$.

**Q7. Why use linear capped regeneration instead of exponential/logistic growth?**
> Linear regeneration capped at `maxCellResource` is transparent, deterministic, $O(1)$ per cell, avoids floating-point oscillation near equilibrium, and provides a clear carrying-capacity signal when comparing scarcity vs abundance regimes in `ExperimentPresets`.

**Q8. How do the four `Terrain` types differ mathematically and behaviorally?**
> - `GRASSLAND`: Passable (`true`), movement cost multiplier `1.0x`, hazard severity `0.0`, fertile.
> - `FOREST`: Passable (`true`), movement cost multiplier `1.4x` (40% more energy to enter), hazard severity `0.0`, fertile.
> - `WATER`: Impassable (`false`), cost multiplier `2.0x` (never entered), holds no food, acts as spatial obstacle splitting swarms/paths.
> - `HAZARD`: Passable (`true`), cost multiplier `1.2x`, hazard severity `1.0`—inflicts `hazardDamage` (`10.0`) health loss each tick an agent stands on it, holds no regenerating food, and is memorized in `AgentMemory.knownHazards`.

**Q9. What happens when an agent reaches the boundary of the world?**
> Controlled by `SimulationConfig.wrapEdges`: if `false` (default), `World.isPassable` returns `false` for out-of-bounds coordinates and `normalizePosition` clamps to `[0, width-1] × [0, height-1]`. If `true`, coordinates wrap toroidally using modular arithmetic `((x % width) + width) % width`, eliminating edge boundary effects.

---

### C. Agent Architecture & Decision-Making

**Q10. How is `DecisionEngine` different from `LivingWorldStrategy`?**
> - `LivingWorldStrategy` (Phase 1 baseline) uses a strict 5-rule priority cascade: (1) Reproduce if valid, (2) Consume if `food > 0.5` and `energy < 92%`, (3) Move toward best visible `food / distance` cell, (4) Random safe adjacent exploration, (5) Rest.
> - `DecisionEngine` (Phase 2+) is a hybrid rule-constrained utility engine: it generates only valid candidate actions (`ReproduceAction`, `ConsumeResourceAction`, step toward best visible food, Reynolds `FlockingEngine` step, shared-memory `NavigationEngine` food step, random exploration step, and `RestAction`) and evaluates each with `UtilityEvaluator`, choosing the argmax utility while recording a full `DecisionRecord` and `UtilityBreakdown`.

**Q11. Write and explain the agent utility function.**
> $$U(a) = w_{\text{surv}} \cdot \text{survival}(a) + w_{\text{res}} \cdot \text{resources}(a) + w_{\text{soc}} \cdot \text{social}(a) - w_{\text{risk}} \cdot \text{risk}(a)$$
> Base weights (`UtilityWeights.DEFAULT`: $1.5, 1.2, 0.8, 1.3$) are dynamically modulated by internal state and `AgentTraits`:
> - Low energy amplifies $w_{\text{surv}}$ (up to $2\times$) and $w_{\text{res}}$ (up to $1.5\times$).
> - High `sociability` scales $w_{\text{soc}}$ by $(0.5 + \text{sociability})$.
> - High `riskTolerance` dampens $w_{\text{risk}}$ by $(1.5 - \text{riskTolerance})$.
> Thus, hungry agents prioritize foraging/survival, while well-fed sociable agents favor reproduction and social proximity.

**Q12. How does `AgentMemory` enforce bounded rationality?**
> Each `AgentMemory` maintains fixed-capacity FIFO/LRU `Deque` structures (`DEFAULT_CAPACITY = 20`) for `knownResourceLocations`, `knownHazards`, `recentEvents`, and `interactionHistory`. Agents cannot remember the entire world indefinitely; old locations or older game outcomes drop out once capacity `20` is exceeded, and depleted cells are explicitly forgotten (`forgetResource`) upon exhaustion.

**Q13. What causes an agent to die, and how is its data preserved?**
> An agent transitions permanently to `AgentState.DEAD` when `energy <= 0.0` (starvation from metabolism, movement, or defection losses) or `health <= 0.0` (cumulative `HAZARD` damage). Before removal at stage 7 of `stepTick()`, `SimulationContext.removeDeadAgents()` snapshots an immutable `AgentSurvivalRecord` containing `agentId`, `generation`, `age`, `offspringCount`, `alive=false`, `strategyType`, and `AgentTraits`, ensuring survival/longevity/reproduction correlation analyses include both living and deceased agents without survivorship bias.

---

### D. Game Theory & Repeated Interactions

**Q14. How is the Prisoner's Dilemma modeled and verified?**
> `PayoffMatrix` implements a symmetric $2\times 2$ game with defaults $T = 5.0$ (Temptation: Defect vs Cooperate), $R = 3.0$ (Reward: Mutual Cooperate), $P = 1.0$ (Punishment: Mutual Defect), and $S = 0.0$ (Sucker: Cooperate vs Defect). `PayoffMatrix.isValidPrisonersDilemma()` programmatically asserts both defining inequalities:
> $$T > R > P > S \quad \text{and} \quad 2R > T + S \quad (6.0 > 5.0)$$
> The second inequality guarantees mutual cooperation outperforms alternating exploitation.

**Q15. How do Prisoner's Dilemma payoffs affect agent survival?**
> In `GameTheoryEngine.update()`, payoffs are converted to energy via:
> $$\Delta E = (\text{payoff} - 1.5) \times 0.75$$
> - Mutual cooperation ($R = 3.0$): $+1.125$ energy each.
> - Exploiting a cooperator ($T = 5.0$): $+2.625$ energy; Sucker ($S = 0.0$): $-1.125$ energy.
> - Mutual defection ($P = 1.0$): $-0.375$ energy each.
> Thus, cooperative clusters earn net positive energy while mutual defectors bleed energy over repeated rounds.

**Q16. Explain all 6 built-in game-theoretic strategies and how they are assigned.**
> 1. `ALWAYS_COOPERATE`: Always plays `COOPERATE`.
> 2. `ALWAYS_DEFECT`: Always plays `DEFECT`.
> 3. `TIT_FOR_TAT`: Cooperates on first encounter (`history.isEmpty()`), then mirrors the partner's last move (`partnerMove`).
> 4. `RANDOM`: Deterministic 50/50 coin flip via `DeterministicRandom`.
> 5. `CONDITIONAL_COOPERATION`: First move cooperates iff `trustPropensity >= 0.45`; thereafter cooperates iff partner's historical cooperation rate $\ge 50\%$.
> 6. `RESOURCE_MAXIMIZER`: Estimates partner's cooperation probability $p_{\text{coop}}$ from history ($0.5$ if empty) and plays whichever move maximizes immediate expected payoff $E[\text{Coop}]$ vs $E[\text{Defect}]$ (note: for standard PD where $T>R$ and $P>S$, myopic expected payoff always selects `DEFECT`).
>
> If `initialStrategyOverride == null`, `GameStrategies.assignFromTraits()` maps `cooperation`, `aggression`, and `trustPropensity` into strategies (e.g., `coop >= 0.78 && aggr < 0.35` $\rightarrow$ `ALWAYS_COOPERATE`).

---

### E. Swarm Intelligence & Collective Navigation

**Q17. How are Reynolds' three flocking rules implemented on a discrete grid?**
> `FlockingEngine.computeFlockingStep()` computes three normalized `Vector2D` forces over `nearbyAgents`:
> 1. **Separation**: Repulsion away from neighbors within `separationRadius` (`2`), weighted inversely by Euclidean distance (`dx / dist`, with deterministic ID-based tie-breaker if on the exact same cell), scaled by `separationWeight` (`1.4`).
> 2. **Alignment**: Mean normalized previous velocity `(lastMoveDx, lastMoveDy)` of neighbors, scaled by `alignmentWeight` (`1.0`).
> 3. **Cohesion**: Normalized vector toward the neighbors' centroid, scaled by `cohesionWeight * (0.4 + sociability)` (`1.1 * [0.4..1.4]`).
> If the combined vector's magnitude is $\ge 0.15$, components are clamped to $[-1, 1]$ and rounded to an adjacent grid step `(dx, dy)` offered as a candidate `MoveAction` to `DecisionEngine`.

**Q18. How do leaderless groups form, merge, and dissolve without a central leader?**
> `GroupManager` manages `AgentGroup`s dynamically every tick:
> - **Dispersal & Dissolution**: Members farther than `2 * groupFormationRadius` from the group centroid are removed (`groupId = 0`); groups shrinking below `2` members dissolve.
> - **Joining & Formation**: Ungrouped agents join the nearest existing group centroid within `groupFormationRadius` (`6`), or pair with the nearest ungrouped agent within `groupFormationRadius` to create a new group.
> - **Merging**: Two groups whose centroids come within `max(1, groupFormationRadius / 2)` merge into one.
> - **Cohesion Metric**: $\text{cohesion} = \frac{1}{1 + \bar{d}}$, where $\bar{d}$ is mean Euclidean distance of members to the group centroid (range $(0, 1]$).

**Q19. How does `NavigationEngine` enable collective foraging?**
> When `swarmEnabled` and `swarmResourceSharingEnabled` are both `true`, any living agent standing on a cell with `resourceAmount > 1.0` shares that coordinate with nearby agents within `groupFormationRadius` if they belong to the same group (`sameGroup`) OR if the partner has `cooperation >= 0.4`. `DecisionEngine` then includes a `MoveAction` candidate stepping toward the closest remembered valid food coordinate, allowing agents to exploit food beyond their own `perceptionRadius`.

---

### F. Social Networks, Diffusion & Social Learning

**Q20. How is the social network structured and updated?**
> `SocialNetwork` maintains a directed weighted graph (`Map<Long, Map<Long, Relationship>>`) where each edge stores `trust ∈ [0.0, 1.0]` and `strength ∈ [0.0, 1.0]`. After each Prisoner's Dilemma interaction, `recordGameInteraction` strengthens the edge (`+0.10`) and shifts trust by `+0.08` if the partner cooperated or `-0.15` if the partner defected (asymmetric negativity bias). Inactive edges older than `15` ticks decay in strength by `0.002`/tick and are pruned below `0.02`.

**Q21. How are reputation, density, and clustering coefficient computed?**
> - **Reputation**: Mean incoming trust across all agents holding an edge targeting `targetId` (defaults to `0.5` if no incoming edges).
> - **Network Density**: $\frac{|E|}{N(N-1)}$ for $N \ge 2$ living agents.
> - **Clustering Coefficient**: Computed over the symmetrized undirected projection of living agents as the average local clustering coefficient $\frac{2 L_i}{k_i (k_i - 1)}$ for nodes with degree $k_i \ge 2$.

**Q22. How does `InformationDiffusion` prevent infinite message loops?**
> Every `InformationMessage` carries a unique `id`, a bounded expiration (`tick + 15` via `DEFAULT_TTL_TICKS`), and `confidence` (originated at `0.9` for rich food $\ge 0.8 \times \text{foodConsumptionAmount}$, `0.95` for hazards). Three mechanisms prevent broadcast storms:
> 1. **Deduplication**: `seenMessagesByAgent` ensures each agent receives/forwards a given `id` at most once.
> 2. **Trust Gating**: Messages only traverse outgoing edges with `trust >= 0.35`.
> 3. **Confidence Decay & TTL**: Each relay multiplies confidence by `0.75`, stops relaying when `confidence < 0.55`, and discards messages once `tick > expirationTick`.

**Q23. How does `SocialLearningEngine` model strategy imitation and contagion?**
> When `mode != NONE` (default `TRUST_WEIGHTED`), agents whose energy drops below `65%` of `maxEnergy` look for a higher-energy outgoing neighbor (`mentor`) with `trust >= 0.50` (maximizing `trust * candidate.energy`). If the mentor uses a different `StrategyType`, the learner adopts it with `20%` probability per tick. Separately, if `signalActive` is true on an agent, it can transmit across high-trust edges (`trust >= 0.60`) with probability `trust * 0.35`.

---

### G. Evolution, Genetics & Natural Selection

**Q24. How do traits and strategies evolve across generations?**
> Reproduction occurs via `ReproduceAction` when an agent satisfies `age >= 15`, `energy >= 75.0`, `health >= 70.0`, `reproductionCooldown == 0`, and population `< maxPopulation`. `ReproductionEngine` copies the parent's 6 `AgentTraits` and, if `evolutionEnabled`, mutates each trait independently with probability `mutationRate` (`0.25`) by adding uniform noise in `[-mutationStrength, +mutationStrength]` (`±0.10`), clamped to `[0.0, 1.0]`. If `strategyInheritanceEnabled` is `true`, the child inherits the parent's `StrategyType` with an `8%` (`0.08`) mutation probability to a random strategy. Natural selection emerges because fitter trait/strategy combinations survive longer and cross the reproduction thresholds more often.

**Q25. How is population genetic diversity measured?**
> `EvolutionEngine` computes `traitDiversity` as the mean of the population standard deviations across all 6 normalized traits:
> $$\text{Diversity} = \frac{1}{6} \sum_{k=1}^{6} \sigma(\text{trait}_k)$$
> A value near `0.289` reflects a uniform `[0, 1]` random initial population ($\sigma = 1/\sqrt{12} \approx 0.2887$), while decreasing diversity signals directional or stabilizing selection.

---

### H. Analytics, Statistics & Headless Experiments

**Q26. How does `StatisticalAnalyzer` handle edge cases like extinction or zero variance?**
> Every method in `StatisticalAnalyzer` is null-safe, filters non-finite `Double` values, and guards against empty collections and zero-variance denominators (`EPSILON = 1e-12`). On empty inputs or zero variance, `summarize()` returns `StatisticalSummary.EMPTY`, `pearsonCorrelation()` returns `0.0`, `correlateTraitsWithSurvival()` returns `TraitCorrelationReport.EMPTY`, and `analyzeEvolutionaryTrends()` returns `EvolutionaryTrend.EMPTY`.

**Q27. What statistical methods are provided in `StatisticalAnalyzer`?**
> - **Descriptive Summary (`StatisticalSummary`)**: `count`, `mean`, `median`, population `standardDeviation` ($\sqrt{\frac{1}{n}\sum (x_i - \bar{x})^2}$), `min`, `max`.
> - **Population Growth Rate**: $\frac{P_{\text{final}} - P_{\text{initial}}}{P_{\text{initial}}}$ (or `0.0` if $P_{\text{initial}} \le 0$).
> - **Pearson Linear Correlations**: Correlates all 6 traits against survival (`1.0` alive / `0.0` dead), longevity (`age`), and reproductive output (`offspringCount`) across all `AgentSurvivalRecord`s.
> - **Strategy Effectiveness (`StrategyEffectiveness`)**: Groups all living + deceased records by `StrategyType` to compute `totalAgents`, `livingAgents`, `survivalRate`, `meanAge`, `meanOffspring`, `meanEnergy`.
> - **Generational Regression (`EvolutionaryTrend`)**: Ordinary Least Squares (OLS) linear slope across generations for `cooperation`, `aggression`, and `riskTolerance` to detect directional evolutionary drift.

**Q28. How does `ExperimentRunner` execute batch comparisons reproducibly?**
> `ExperimentRunner.runBatch()` executes each `ExperimentConfig` across every seed in `config.getSeeds()` (calling `config.createRunConfig(seed)` for isolated copies), collects final `MetricsSnapshot`, `TraitCorrelationReport`, `StrategyEffectiveness`, and `EvolutionaryTrend` per run (`ExperimentRunResult`), aggregates multi-seed distributions into `ExperimentSummary`, and packages them into `ExperimentComparison` for tabular/CSV/SQLite output. Cooperative cancellation via `BooleanSupplier` checks before every tick and every run, throwing `CancellationException` cleanly if cancelled.

---

### I. Persistence (SQLite & JSON) and Desktop UI

**Q29. Describe the SQLite database schema and foreign-key integrity.**
> `DatabaseManager` enforces `PRAGMA foreign_keys = ON;` across 6 normalized tables in `emergence-lab.db`:
> 1. `simulation_configs` (`config_id` PK + indexed config fields + full `config_json`)
> 2. `simulation_sessions` (`session_id` PK, `config_id` FK -> `simulation_configs` `ON DELETE RESTRICT`, summary counts & timestamps)
> 3. `analytics_metrics` (`session_id` FK `ON DELETE CASCADE`, indexed on `(session_id, tick)`, stores full `MetricsSnapshot` columns)
> 4. `population_statistics` (`session_id` FK `ON DELETE CASCADE`, mean traits + JSON trait/strategy/correlation payloads)
> 5. `experiment_configs` (`experiment_id` PK, `base_config_id` FK, `seeds_json`, `behavior_mode`)
> 6. `experiment_results` (`result_id` PK, `experiment_id` FK, `session_id` FK, seed & run outcome metrics)
>
> All persistence writes run inside explicit JDBC transactions (`setAutoCommit(false)` with rollback on error) and the UI strictly appends/reads without deleting historical records.

**Q30. How does `ConfigManager` validate JSON configuration imports?**
> `ConfigManager` configures Jackson `ObjectMapper` with `DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES = true` and `SerializationFeature.INDENT_OUTPUT = true`, rejecting unknown/typo fields, and immediately invokes `config.validate()` after parsing—wrapping any syntax, type, or domain validation errors into `PersistenceException`.

**Q31. What are the 4 main workspace tabs in `EmergenceApp`?**
> 1. **Simulation World**: Interactive pan/zoom `Canvas` (`WorldRenderer`, zoom `0.4x–8.0x`) with 6 layer toggles (Terrain, Resources, Groups, Social, Agents, Strategy Colors), live Agent Inspector (`Inspector & Events` tab showing lineage, traits, social metrics, decision & utility breakdown), and live `Parameters & Presets` editor with JSON export/import.
> 2. **Live Analytics Dashboard (`AnalyticsDashboardPane`)**: 8 KPI summary cards, 8 time-series `LineChart`s, 2 distribution `BarChart`s (Strategy & Genetic Traits), trait-survival correlation summary, and `StrategyEffectiveness` table.
> 3. **Experiment Lab (`ExperimentLabPane`)**: Parameter form, preset loader, batch queue, background worker with progress bar & Cancel button, side-by-side comparison bar chart/table, statistical report, CSV export, and SQLite persistence.
> 4. **Database & History (`DatabaseHistoryPane`)**: Persistent session browser with stored metrics table/chart & population stats JSON viewer, saved experiment comparison browser, and stored CSV export (`DatabaseCsvExporter`).

---

### J. Testing, Edge Cases & Scientific Limitations

**Q32. How is the codebase verified?**
> Using JUnit Jupiter (`mvn test`), **12 automated test suites comprising 51 tests** verify every layer (with **0 failures, 0 errors, 0 skipped**):
> - `LivingWorldTest` (5): World initialization, determinism, metabolism/starvation, foraging, reproduction.
> - `DecisionAndGameTheoryTest` (5): PD payoff invariants, all 6 strategies, constraint checks, energy effects, 200-tick reproducibility.
> - `SwarmIntelligenceTest` (4): Flocking vectors, dynamic group formation/dissolution/merge, collective resource sharing.
> - `SocialDynamicsTest` (4): Trust evolution, edge decay/pruning, TTL/hop diffusion, strategy imitation & contagion.
> - `EvolutionTest` (11): Trait clamping, mutation bounds, strategy inheritance/mutation, diversity, generational trends.
> - `AnalyticsAndStatisticsTest` (5): Snapshot interval sampling, descriptive stats, Pearson correlations, strategy effectiveness.
> - `ExperimentRunnerAndCsvTest` (3): Multi-seed reproducibility, cancellation, RFC 4180 CSV export.
> - `ConfigManagementTest` (5): JSON round-trips, validation error rejection, default restoration.
> - `SqlitePersistenceTest` (4): Foreign-key schema, transactional session & experiment round-trips, stored CSV export.
> - `Phase1UiVerificationTest` (1), `Phase6IntegrationTest` (2), `Phase7UiAndLabTest` (2): End-to-end zero-population safety, full JavaFX 4-tab UI lifecycle, live chart population, background experiment execution/cancellation, and SQLite saving.

**Q33. What are the core scientific assumptions and limitations of EMERGENCE?**
> As documented in `docs/SCIENTIFIC_ASSUMPTIONS.md`:
> 1. **Bounded Perception**: Agents only observe within `perceptionRadius` plus bounded `AgentMemory` (`20` items) and shared coordinates.
> 2. **Simplified Traits**: The 6 normalized `[0, 1]` traits are behavioral parameters, not biological DNA or human psychology.
> 3. **Asexual Reproduction**: Single-parent cloning + uniform perturbation; no sexual crossover/recombination.
> 4. **Pairwise Game Pairing**: Each agent plays at most one Prisoner's Dilemma round per tick with its nearest eligible neighbor.
> 5. **Correlational vs Causal Statistics**: Observed Pearson correlations and OLS slopes describe emergent dynamics under specific parameters—they do not establish general real-world causal laws or predictive models for human ecosystems/economies.

**Q34. What happens if initial population is `0` or the entire population goes extinct?**
> The simulation continues running without exceptions. `World.regenerateResources()` still runs, `AnalyticsEngine` safely records `totalPopulation = 0`, `survivalRate = 0.0`, `averageEnergy = 0.0`, `traitDiversity = 0.0`, and `StatisticalAnalyzer.populationGrowthRate` returns `-1.0` if initial population was positive (or `0.0` if initial population was `0`). Verified explicitly in `Phase6IntegrationTest.handlesZeroPopulationExtinctionSafelyInAnalyticsAndStats` and `Phase7UiAndLabTest.jsonConfigImportAppliedToAppAndDashboardHandlesZeroPopulation`.
