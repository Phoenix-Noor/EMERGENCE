# EMERGENCE

**Simple Rules. Complex Worlds.**

EMERGENCE is a deterministic, game-theoretic, multi-agent artificial-life simulation platform and scientific laboratory built in **Java 21 LTS** and **JavaFX 21**. It models autonomous agents interacting across a resource-regenerating 2D environment with repeated game theory, Reynolds swarm flocking, directed social trust networks, bounded genetic evolution, live analytics charts, headless multi-run experimentation, CSV export, and SQLite persistence.

---

## Complete Feature List

- **Living 2D World (`com.emergence.world`, `com.emergence.core`)**:
  - Configurable grid world (`GRASSLAND`, `FOREST`, `WATER`, `HAZARD`) with linear resource regeneration and deterministic RNG (`DeterministicRandom`).
  - Autonomous agents (`Agent`) with energy, health, age, bounded spatial perception, local memory, and rule-constrained utility decision-making (`DecisionEngine`, `UtilityEvaluator`) producing explainable `DecisionRecord`s.
- **Game Theory (`com.emergence.game`)**:
  - Repeated Prisoner's Dilemma interactions (`PayoffMatrix`, `RepeatedGame`, `GameTheoryEngine`) affecting agent energy.
  - Six built-in strategies: `Always Cooperate`, `Always Defect`, `Tit-for-Tat`, `Random`, `Conditional Cooperation`, and `Resource Maximizer`.
- **Swarm Intelligence (`com.emergence.swarm`)**:
  - Reynolds separation, alignment, and cohesion (`FlockingEngine`), leaderless dynamic group formation/merging/dissolution (`GroupManager`), and collective resource location sharing (`NavigationEngine`).
- **Social Dynamics (`com.emergence.social`)**:
  - Directed relationship graph (`SocialNetwork`) with interaction-driven trust and strength evolution, agent reputation, TTL-bounded hop-by-hop information diffusion (`InformationDiffusion`), social strategy imitation, and signal contagion (`SocialLearningEngine`).
- **Evolution & Natural Selection (`com.emergence.ecosystem`)**:
  - Heritable traits (`aggression`, `cooperation`, `sociability`, `exploration`, `riskTolerance`, `trustPropensity`) bounded in `[0.0, 1.0]`, configurable mutation rate/strength (`ReproductionEngine`), parent-child lineage tracking, generation counting, and population trait diversity metrics (`EvolutionEngine`).
- **Analytics, Statistics & Headless Experimentation (`com.emergence.analytics`)**:
  - Configurable-interval time-series collection (`AnalyticsEngine`, `MetricsSnapshot`), descriptive statistics (mean, median, std dev, min/max), population growth rate, trait-survival/longevity/reproduction Pearson correlations, strategy effectiveness, and generational regression trends (`StatisticalAnalyzer`).
  - Headless single and batch experiment execution (`ExperimentRunner`), reusable `ExperimentPresets`, cross-experiment comparisons (`ExperimentComparison`), cooperative cancellation, and RFC 4180 CSV exports (`CsvExporter`).
- **Persistence & Configuration Management (`com.emergence.persistence`)**:
  - SQLite repository (`DatabaseManager`, `EmergenceRepository`) storing simulation configurations, sessions, tick-level analytics metrics, population statistics, experiment configurations, and experiment results.
  - Strict JSON configuration export/import, default restoration, and schema validation (`ConfigManager`) powered by Jackson, plus SQLite-to-CSV export (`DatabaseCsvExporter`).
- **Scientific Laboratory Desktop UI (`com.emergence.ui`)**:
  - Dark-themed 4-tab JavaFX workspace (`EmergenceApp`, `styles/emergence-dark.css`):
    1. **Simulation World**: Interactive pan/zoom canvas (`WorldRenderer`) with strategy-colored agents, resource/group/social layer toggles, agent inspector, event log, and live parameters & presets editor.
    2. **Live Analytics Dashboard**: 10 real-time charts (`AnalyticsDashboardPane`), KPI summary cards, trait-survival correlations, and strategy effectiveness table.
    3. **Experiment Lab**: Parameterized single/batch experiment runner (`ExperimentLabPane`) with background execution, progress bar, cancellation, comparison chart/table, CSV export, and SQLite save.
    4. **Database & History**: Persistent session browser (`DatabaseHistoryPane`), stored historical metrics charts, experiment comparison viewer, and stored CSV export.

---

## Installation Requirements

- **JDK:** Eclipse Temurin JDK **21** (verified with `21.0.13.1`)
- **Build Tool:** Apache Maven **3.9+** (verified with `3.9.16`)
- **Runtime Dependencies:** Managed automatically by Maven (`pom.xml`): JavaFX 21.0.5, `sqlite-jdbc` 3.47.0.0, Jackson Databind 2.18.1, SLF4J 2.0.16, Logback 1.5.12, JUnit Jupiter 5.11.3.

---

## Build, Test, and Launch Commands

```powershell
# Compile and run the full automated test suite
mvn test

# Launch the EMERGENCE JavaFX desktop laboratory
mvn javafx:run
```

If using a direct Maven binary path on Windows:

```powershell
& "C:\Users\10noo\AppData\Local\Programs\Apache\apache-maven-3.9.16\bin\mvn.cmd" test
& "C:\Users\10noo\AppData\Local\Programs\Apache\apache-maven-3.9.16\bin\mvn.cmd" javafx:run
```

---

## User Guide

### Simulation Controls & World View
- **Playback:** Use **Start**, **Pause**, **Resume**, **Step** (single tick), and **Reset** in the Simulation World toolbar. Adjust ticks-per-second via the **Speed (TPS)** slider.
- **Reproducibility:** Enter an integer in **Seed** and click **Apply** to reset the world with an exact deterministic seed.
- **Canvas Navigation & Inspection:** Scroll to zoom, drag to pan, click **Reset Zoom** to recenter, toggle **Terrain / Resources / Groups / Social / Agents / Strategy Colors** layers, and click any agent to inspect its lineage, traits, social links, and explainable decision utility breakdown.
- **Parameters & JSON Configuration:** Open the right-hand **Parameters & Presets** sub-tab to adjust world size, population bounds, food density/regeneration, mutation rate/strength, subsystem toggles, or load an `ExperimentPresets` profile, then click **Apply & Reset World**. Use **Export JSON**, **Import JSON**, and **Restore Defaults** to share or validate JSON config files.

### Live Analytics Dashboard
- Switch to the **Live Analytics Dashboard** tab at any time to monitor KPI cards, 8 time-series charts (Population, Birth/Death Rates, Resources, Energy & Health, Cooperation vs Defection, Population Diversity, Generation Progression, Group & Social Trust), 2 distribution bar charts (Strategy Distribution, Genetic Traits), trait-survival correlation statistics, and the Strategy Effectiveness table.

### Experiment Laboratory
- Switch to the **Experiment Lab** tab to configure world size, initial/max population, tick duration, resource availability, mutation parameters, behavior mode (`DECISION_ENGINE` or `LIVING_WORLD`), optional Prisoner's Dilemma strategy override, starting seed, and number of runs.
- Click **Run Single** to execute immediately in the background, or click **Add to Batch** across multiple configurations and run **Run Batch** for side-by-side comparison. Use **Cancel** to interrupt a long-running experiment cleanly.
- Export results using **Export Comparison CSV** or **Export Selected Runs CSV**, or persist all runs to SQLite with **Save Results to SQLite**.

### Database & History Interface
- Click **Save Session** in the toolbar (or **Save Current Session** in the **Database & History** tab) to store the current simulation configuration, session summary, tick-level metrics, and population statistics in `emergence-lab.db`.
- Browse **Simulation Sessions & Historical Metrics** and **Saved Experiments & Result Comparison**, inspect stored time-series charts and JSON trait statistics, and export stored records via **Export Session Metrics CSV** or **Export Stored Results CSV**. Existing database records are preserved and never deleted by the UI.

---

## Architecture & Scientific Documentation

- Architecture & tick lifecycle: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- Interfaces & invariants: [docs/API_CONTRACTS.md](docs/API_CONTRACTS.md)
- Scientific assumptions & limitations: [docs/SCIENTIFIC_ASSUMPTIONS.md](docs/SCIENTIFIC_ASSUMPTIONS.md)
- Milestone log: [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md)

---

## Verified Automated Test Results

Latest `mvn test` run across all 12 test suites:

- **Total Tests:** **51 passed, 0 failed, 0 errors, 0 skipped** (`BUILD SUCCESS`)
  - `AnalyticsAndStatisticsTest`: 5/5 passed
  - `ConfigManagementTest`: 5/5 passed
  - `DecisionAndGameTheoryTest`: 5/5 passed
  - `EvolutionTest`: 11/11 passed
  - `ExperimentRunnerAndCsvTest`: 3/3 passed
  - `LivingWorldTest`: 5/5 passed
  - `Phase1UiVerificationTest`: 1/1 passed
  - `Phase6IntegrationTest`: 2/2 passed
  - `Phase7UiAndLabTest`: 2/2 passed
  - `SocialDynamicsTest`: 4/4 passed
  - `SqlitePersistenceTest`: 4/4 passed
  - `SwarmIntelligenceTest`: 4/4 passed
