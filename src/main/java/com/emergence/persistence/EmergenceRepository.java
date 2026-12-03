package com.emergence.persistence;

import com.emergence.agent.AgentSurvivalRecord;
import com.emergence.analytics.AgentBehaviorMode;
import com.emergence.analytics.AnalyticsEngine;
import com.emergence.analytics.ExperimentConfig;
import com.emergence.analytics.ExperimentRunResult;
import com.emergence.analytics.ExperimentSummary;
import com.emergence.analytics.MetricsSnapshot;
import com.emergence.analytics.StatisticalAnalyzer;
import com.emergence.analytics.TraitCorrelationReport;
import com.emergence.analytics.TraitDistribution;
import com.emergence.core.Simulation;
import com.emergence.core.SimulationConfig;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * SQLite + JSON repository for persisting and querying simulation sessions,
 * configurations, historical analytics metrics, population statistics,
 * experiment configurations, and experiment run results.
 */
public final class EmergenceRepository {

    private final DatabaseManager db;
    private final ObjectMapper mapper;

    public EmergenceRepository(DatabaseManager db) {
        this.db = Objects.requireNonNull(db, "db must not be null");
        this.mapper = new ObjectMapper();
        this.mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    public String saveSimulationConfig(String configId, SimulationConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        String id = (configId == null || configId.isBlank()) ? UUID.randomUUID().toString() : configId;
        synchronized (db) {
            try {
                insertSimulationConfig(db.getConnection(), id, config);
                return id;
            } catch (SQLException e) {
                throw new PersistenceException("Failed to save simulation config " + id, e);
            }
        }
    }

    public Optional<SimulationConfig> loadSimulationConfig(String configId) {
        Objects.requireNonNull(configId, "configId must not be null");
        String sql = "SELECT config_json FROM simulation_configs WHERE config_id = ?";
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setString(1, configId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    SimulationConfig cfg = mapper.readValue(rs.getString("config_json"), SimulationConfig.class);
                    return Optional.of(cfg);
                }
            } catch (SQLException | JsonProcessingException e) {
                throw new PersistenceException("Failed to load simulation config " + configId, e);
            }
        }
    }

    public String saveSimulationSession(Simulation simulation, String sessionName, AgentBehaviorMode behaviorMode) {
        Objects.requireNonNull(simulation, "simulation must not be null");
        Objects.requireNonNull(behaviorMode, "behaviorMode must not be null");
        String name = (sessionName == null || sessionName.isBlank()) ? "Simulation Session" : sessionName;
        String sessionId = UUID.randomUUID().toString();
        String configId = UUID.randomUUID().toString();

        var ctx = simulation.getContext();
        AnalyticsEngine analytics = simulation.getAnalyticsEngine();
        List<MetricsSnapshot> history = analytics.getHistory();
        MetricsSnapshot latest = analytics.getLatestSnapshot();
        if (latest == null) {
            latest = analytics.sampleNow(ctx);
            history = List.of(latest);
        }

        List<AgentSurvivalRecord> allRecords = ctx.getAllAgentSurvivalRecords();
        TraitDistribution traitDist = StatisticalAnalyzer.analyzeAgentTraitsFromRecords(allRecords);
        TraitCorrelationReport correlation = StatisticalAnalyzer.correlateTraitsWithSurvival(allRecords);

        synchronized (db) {
            Connection conn = db.getConnection();
            boolean prevAutoCommit = true;
            try {
                prevAutoCommit = conn.getAutoCommit();
                conn.setAutoCommit(false);

                insertSimulationConfig(conn, configId, simulation.getConfig());
                insertSimulationSession(
                        conn,
                        sessionId,
                        configId,
                        name,
                        behaviorMode.name(),
                        ctx.getClock().getCurrentTick(),
                        ctx.getLivingPopulationCount(),
                        ctx.getTotalBirths(),
                        ctx.getTotalDeaths(),
                        simulation.getState().name()
                );
                insertAnalyticsMetrics(conn, sessionId, history);
                insertPopulationStatistics(conn, sessionId, latest, traitDist, correlation);

                conn.commit();
                return sessionId;
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw new PersistenceException("Failed to persist simulation session " + sessionId, e);
            } finally {
                restoreAutoCommit(conn, prevAutoCommit);
            }
        }
    }

    public void saveExperimentConfig(ExperimentConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        config.validate();
        synchronized (db) {
            try {
                upsertExperimentConfig(db.getConnection(), config);
            } catch (SQLException e) {
                throw new PersistenceException("Failed to save experiment config " + config.getExperimentId(), e);
            }
        }
    }

    public String saveExperimentRunResult(ExperimentRunResult result) {
        Objects.requireNonNull(result, "result must not be null");
        ExperimentConfig minimalCfg = new ExperimentConfig(
                result.experimentName(),
                "",
                result.durationTicks(),
                result.config()
        );
        minimalCfg.setExperimentId(result.experimentId());
        minimalCfg.setBehaviorMode(result.behaviorMode());
        minimalCfg.setSeeds(List.of(result.seed()));

        synchronized (db) {
            Connection conn = db.getConnection();
            boolean prevAutoCommit = true;
            try {
                prevAutoCommit = conn.getAutoCommit();
                conn.setAutoCommit(false);

                upsertExperimentConfigIfMissing(conn, minimalCfg);
                String sessionId = persistRunInternal(conn, result);

                conn.commit();
                return sessionId;
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw new PersistenceException("Failed to persist experiment run " + result.runId(), e);
            } finally {
                restoreAutoCommit(conn, prevAutoCommit);
            }
        }
    }

    public void saveExperimentSummary(ExperimentSummary summary) {
        Objects.requireNonNull(summary, "summary must not be null");
        synchronized (db) {
            Connection conn = db.getConnection();
            boolean prevAutoCommit = true;
            try {
                prevAutoCommit = conn.getAutoCommit();
                conn.setAutoCommit(false);

                upsertExperimentConfig(conn, summary.experimentConfig());
                for (ExperimentRunResult run : summary.runs()) {
                    persistRunInternal(conn, run);
                }

                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw new PersistenceException("Failed to persist experiment summary " + summary.experimentId(), e);
            } finally {
                restoreAutoCommit(conn, prevAutoCommit);
            }
        }
    }

    private String persistRunInternal(Connection conn, ExperimentRunResult run) throws SQLException {
        String configId = UUID.randomUUID().toString();
        String sessionId = UUID.randomUUID().toString();
        MetricsSnapshot finalSnap = run.finalSnapshot();

        insertSimulationConfig(conn, configId, run.config());
        insertSimulationSession(
                conn,
                sessionId,
                configId,
                run.experimentName() + " [seed=" + run.seed() + "]",
                run.behaviorMode().name(),
                finalSnap.tick(),
                finalSnap.totalPopulation(),
                finalSnap.totalBirths(),
                finalSnap.totalDeaths(),
                "COMPLETED"
        );
        insertAnalyticsMetrics(conn, sessionId, run.history());
        insertPopulationStatistics(conn, sessionId, finalSnap, run.traitDistribution(), run.survivalCorrelations());
        insertExperimentResult(conn, run, sessionId);
        return sessionId;
    }

    public Optional<PersistedSessionRecord> findSession(String sessionId) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        String sql = """
                SELECT session_id, config_id, name, behavior_mode, started_at, ended_at,
                       total_ticks, final_population, total_births, total_deaths, status
                FROM simulation_sessions WHERE session_id = ?
                """;
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setString(1, sessionId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(mapSession(rs)) : Optional.empty();
                }
            } catch (SQLException e) {
                throw new PersistenceException("Failed to query simulation session " + sessionId, e);
            }
        }
    }

    public List<PersistedSessionRecord> listSessions() {
        String sql = """
                SELECT session_id, config_id, name, behavior_mode, started_at, ended_at,
                       total_ticks, final_population, total_births, total_deaths, status
                FROM simulation_sessions ORDER BY started_at DESC
                """;
        synchronized (db) {
            List<PersistedSessionRecord> list = new ArrayList<>();
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapSession(rs));
                }
                return list;
            } catch (SQLException e) {
                throw new PersistenceException("Failed to list simulation sessions", e);
            }
        }
    }

    public List<PersistedMetricRecord> loadSessionMetrics(String sessionId) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        String sql = """
                SELECT id, session_id, tick, total_population, total_births, total_deaths,
                       birth_rate, death_rate, survival_rate, average_energy, average_health, average_age,
                       resources_available, resources_consumed, cooperation_rate, defection_rate, average_payoff,
                       active_groups, groups_formed, groups_dissolved, network_density, average_trust,
                       max_generation, average_generation, population_diversity
                FROM analytics_metrics WHERE session_id = ? ORDER BY tick ASC
                """;
        synchronized (db) {
            List<PersistedMetricRecord> list = new ArrayList<>();
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setString(1, sessionId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(new PersistedMetricRecord(
                                rs.getLong("id"),
                                rs.getString("session_id"),
                                rs.getLong("tick"),
                                rs.getInt("total_population"),
                                rs.getLong("total_births"),
                                rs.getLong("total_deaths"),
                                rs.getDouble("birth_rate"),
                                rs.getDouble("death_rate"),
                                rs.getDouble("survival_rate"),
                                rs.getDouble("average_energy"),
                                rs.getDouble("average_health"),
                                rs.getDouble("average_age"),
                                rs.getDouble("resources_available"),
                                rs.getDouble("resources_consumed"),
                                rs.getDouble("cooperation_rate"),
                                rs.getDouble("defection_rate"),
                                rs.getDouble("average_payoff"),
                                rs.getInt("active_groups"),
                                rs.getLong("groups_formed"),
                                rs.getLong("groups_dissolved"),
                                rs.getDouble("network_density"),
                                rs.getDouble("average_trust"),
                                rs.getInt("max_generation"),
                                rs.getDouble("average_generation"),
                                rs.getDouble("population_diversity")
                        ));
                    }
                }
                return list;
            } catch (SQLException e) {
                throw new PersistenceException("Failed to load analytics metrics for session " + sessionId, e);
            }
        }
    }

    public List<PersistedPopulationStatRecord> loadPopulationStatistics(String sessionId) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        String sql = """
                SELECT id, session_id, tick, mean_aggression, mean_cooperation, mean_sociability,
                       mean_exploration, mean_risk_tolerance, mean_trust_propensity,
                       trait_distribution_json, strategy_distribution_json, trait_survival_correlation_json
                FROM population_statistics WHERE session_id = ? ORDER BY tick ASC
                """;
        synchronized (db) {
            List<PersistedPopulationStatRecord> list = new ArrayList<>();
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setString(1, sessionId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(new PersistedPopulationStatRecord(
                                rs.getLong("id"),
                                rs.getString("session_id"),
                                rs.getLong("tick"),
                                rs.getDouble("mean_aggression"),
                                rs.getDouble("mean_cooperation"),
                                rs.getDouble("mean_sociability"),
                                rs.getDouble("mean_exploration"),
                                rs.getDouble("mean_risk_tolerance"),
                                rs.getDouble("mean_trust_propensity"),
                                rs.getString("trait_distribution_json"),
                                rs.getString("strategy_distribution_json"),
                                rs.getString("trait_survival_correlation_json")
                        ));
                    }
                }
                return list;
            } catch (SQLException e) {
                throw new PersistenceException("Failed to load population statistics for session " + sessionId, e);
            }
        }
    }

    public Optional<PersistedExperimentConfigRecord> findExperimentConfig(String experimentId) {
        Objects.requireNonNull(experimentId, "experimentId must not be null");
        String sql = """
                SELECT experiment_id, name, description, duration_ticks, behavior_mode,
                       seeds_json, base_config_json, created_at
                FROM experiment_configs WHERE experiment_id = ?
                """;
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setString(1, experimentId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(mapExperimentConfig(rs)) : Optional.empty();
                }
            } catch (SQLException | JsonProcessingException e) {
                throw new PersistenceException("Failed to load experiment config " + experimentId, e);
            }
        }
    }

    public List<PersistedExperimentConfigRecord> listExperimentConfigs() {
        String sql = """
                SELECT experiment_id, name, description, duration_ticks, behavior_mode,
                       seeds_json, base_config_json, created_at
                FROM experiment_configs ORDER BY created_at DESC
                """;
        synchronized (db) {
            List<PersistedExperimentConfigRecord> list = new ArrayList<>();
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapExperimentConfig(rs));
                }
                return list;
            } catch (SQLException | JsonProcessingException e) {
                throw new PersistenceException("Failed to list experiment configs", e);
            }
        }
    }

    public List<PersistedExperimentResultRecord> loadExperimentResults(String experimentId) {
        Objects.requireNonNull(experimentId, "experimentId must not be null");
        String sql = """
                SELECT run_id, experiment_id, session_id, seed, duration_ticks, execution_time_ms,
                       final_population, survival_rate, population_growth_rate, cooperation_rate,
                       average_energy, max_generation, population_diversity, total_resources_consumed,
                       strategy_effectiveness_json, evolutionary_trend_json, recorded_at
                FROM experiment_results WHERE experiment_id = ? ORDER BY seed ASC
                """;
        synchronized (db) {
            List<PersistedExperimentResultRecord> list = new ArrayList<>();
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setString(1, experimentId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(new PersistedExperimentResultRecord(
                                rs.getString("run_id"),
                                rs.getString("experiment_id"),
                                rs.getString("session_id"),
                                rs.getLong("seed"),
                                rs.getInt("duration_ticks"),
                                rs.getLong("execution_time_ms"),
                                rs.getInt("final_population"),
                                rs.getDouble("survival_rate"),
                                rs.getDouble("population_growth_rate"),
                                rs.getDouble("cooperation_rate"),
                                rs.getDouble("average_energy"),
                                rs.getInt("max_generation"),
                                rs.getDouble("population_diversity"),
                                rs.getDouble("total_resources_consumed"),
                                rs.getString("strategy_effectiveness_json"),
                                rs.getString("evolutionary_trend_json"),
                                rs.getString("recorded_at")
                        ));
                    }
                }
                return list;
            } catch (SQLException e) {
                throw new PersistenceException("Failed to load experiment results for " + experimentId, e);
            }
        }
    }

    private void insertSimulationConfig(Connection conn, String configId, SimulationConfig config) throws SQLException {
        String sql = """
                INSERT OR REPLACE INTO simulation_configs
                (config_id, created_at, world_width, world_height, initial_population, max_population,
                 random_seed, mutation_rate, mutation_strength, config_json)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, configId);
            ps.setString(2, Instant.now().toString());
            ps.setInt(3, config.getWorldWidth());
            ps.setInt(4, config.getWorldHeight());
            ps.setInt(5, config.getInitialPopulation());
            ps.setInt(6, config.getMaxPopulation());
            ps.setLong(7, config.getRandomSeed());
            ps.setDouble(8, config.getMutationRate());
            ps.setDouble(9, config.getMutationStrength());
            ps.setString(10, toJson(config));
            ps.executeUpdate();
        }
    }

    private void insertSimulationSession(
            Connection conn,
            String sessionId,
            String configId,
            String name,
            String behaviorMode,
            long totalTicks,
            int finalPopulation,
            long totalBirths,
            long totalDeaths,
            String status
    ) throws SQLException {
        String sql = """
                INSERT INTO simulation_sessions
                (session_id, config_id, name, behavior_mode, started_at, ended_at,
                 total_ticks, final_population, total_births, total_deaths, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        String now = Instant.now().toString();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sessionId);
            ps.setString(2, configId);
            ps.setString(3, name);
            ps.setString(4, behaviorMode);
            ps.setString(5, now);
            ps.setString(6, now);
            ps.setLong(7, totalTicks);
            ps.setInt(8, finalPopulation);
            ps.setLong(9, totalBirths);
            ps.setLong(10, totalDeaths);
            ps.setString(11, status);
            ps.executeUpdate();
        }
    }

    private void insertAnalyticsMetrics(Connection conn, String sessionId, List<MetricsSnapshot> history)
            throws SQLException {
        if (history == null || history.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO analytics_metrics
                (session_id, tick, total_population, total_births, total_deaths,
                 birth_rate, death_rate, survival_rate, average_energy, average_health, average_age,
                 resources_available, resources_consumed, cooperation_rate, defection_rate, average_payoff,
                 active_groups, groups_formed, groups_dissolved, network_density, average_trust,
                 max_generation, average_generation, population_diversity)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (MetricsSnapshot s : history) {
                ps.setString(1, sessionId);
                ps.setLong(2, s.tick());
                ps.setInt(3, s.totalPopulation());
                ps.setLong(4, s.totalBirths());
                ps.setLong(5, s.totalDeaths());
                ps.setDouble(6, s.birthRate());
                ps.setDouble(7, s.deathRate());
                ps.setDouble(8, s.survivalRate());
                ps.setDouble(9, s.averageEnergy());
                ps.setDouble(10, s.averageHealth());
                ps.setDouble(11, s.averageAge());
                ps.setDouble(12, s.totalResourcesAvailable());
                ps.setDouble(13, s.totalResourcesConsumed());
                ps.setDouble(14, s.cooperationRate());
                ps.setDouble(15, s.defectionRate());
                ps.setDouble(16, s.averagePayoff());
                ps.setInt(17, s.activeGroupCount());
                ps.setLong(18, s.totalGroupsFormed());
                ps.setLong(19, s.totalGroupsDissolved());
                ps.setDouble(20, s.socialNetworkDensity());
                ps.setDouble(21, s.averageTrust());
                ps.setInt(22, s.maxGeneration());
                ps.setDouble(23, s.averageGeneration());
                ps.setDouble(24, s.populationDiversity());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void insertPopulationStatistics(
            Connection conn,
            String sessionId,
            MetricsSnapshot snapshot,
            TraitDistribution traitDist,
            TraitCorrelationReport correlation
    ) throws SQLException {
        String sql = """
                INSERT INTO population_statistics
                (session_id, tick, mean_aggression, mean_cooperation, mean_sociability,
                 mean_exploration, mean_risk_tolerance, mean_trust_propensity,
                 trait_distribution_json, strategy_distribution_json, trait_survival_correlation_json)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sessionId);
            ps.setLong(2, snapshot.tick());
            ps.setDouble(3, snapshot.meanTraits().aggression());
            ps.setDouble(4, snapshot.meanTraits().cooperation());
            ps.setDouble(5, snapshot.meanTraits().sociability());
            ps.setDouble(6, snapshot.meanTraits().exploration());
            ps.setDouble(7, snapshot.meanTraits().riskTolerance());
            ps.setDouble(8, snapshot.meanTraits().trustPropensity());
            ps.setString(9, toJson(traitDist));
            ps.setString(10, toJson(snapshot.strategyDistribution()));
            ps.setString(11, toJson(correlation));
            ps.executeUpdate();
        }
    }

    private void upsertExperimentConfig(Connection conn, ExperimentConfig config) throws SQLException {
        String sql = """
                INSERT OR REPLACE INTO experiment_configs
                (experiment_id, name, description, duration_ticks, behavior_mode,
                 seeds_json, base_config_json, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, config.getExperimentId());
            ps.setString(2, config.getName());
            ps.setString(3, config.getDescription());
            ps.setInt(4, config.getDurationTicks());
            ps.setString(5, config.getBehaviorMode().name());
            ps.setString(6, toJson(config.getSeeds()));
            ps.setString(7, toJson(config.getBaseConfig()));
            ps.setString(8, Instant.now().toString());
            ps.executeUpdate();
        }
    }

    private void upsertExperimentConfigIfMissing(Connection conn, ExperimentConfig config) throws SQLException {
        String sql = """
                INSERT OR IGNORE INTO experiment_configs
                (experiment_id, name, description, duration_ticks, behavior_mode,
                 seeds_json, base_config_json, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, config.getExperimentId());
            ps.setString(2, config.getName());
            ps.setString(3, config.getDescription());
            ps.setInt(4, config.getDurationTicks());
            ps.setString(5, config.getBehaviorMode().name());
            ps.setString(6, toJson(config.getSeeds()));
            ps.setString(7, toJson(config.getBaseConfig()));
            ps.setString(8, Instant.now().toString());
            ps.executeUpdate();
        }
    }

    private void insertExperimentResult(Connection conn, ExperimentRunResult run, String sessionId) throws SQLException {
        String sql = """
                INSERT OR REPLACE INTO experiment_results
                (run_id, experiment_id, session_id, seed, duration_ticks, execution_time_ms,
                 final_population, survival_rate, population_growth_rate, cooperation_rate,
                 average_energy, max_generation, population_diversity, total_resources_consumed,
                 strategy_effectiveness_json, evolutionary_trend_json, recorded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        MetricsSnapshot s = run.finalSnapshot();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, run.runId());
            ps.setString(2, run.experimentId());
            ps.setString(3, sessionId);
            ps.setLong(4, run.seed());
            ps.setInt(5, run.durationTicks());
            ps.setLong(6, run.executionTimeMillis());
            ps.setInt(7, s.totalPopulation());
            ps.setDouble(8, s.survivalRate());
            ps.setDouble(9, run.populationGrowthRate());
            ps.setDouble(10, s.cooperationRate());
            ps.setDouble(11, s.averageEnergy());
            ps.setInt(12, s.maxGeneration());
            ps.setDouble(13, s.populationDiversity());
            ps.setDouble(14, s.totalResourcesConsumed());
            ps.setString(15, toJson(run.strategyEffectiveness()));
            ps.setString(16, toJson(run.evolutionaryTrend()));
            ps.setString(17, Instant.now().toString());
            ps.executeUpdate();
        }
    }

    private PersistedSessionRecord mapSession(ResultSet rs) throws SQLException {
        return new PersistedSessionRecord(
                rs.getString("session_id"),
                rs.getString("config_id"),
                rs.getString("name"),
                rs.getString("behavior_mode"),
                rs.getString("started_at"),
                rs.getString("ended_at"),
                rs.getLong("total_ticks"),
                rs.getInt("final_population"),
                rs.getLong("total_births"),
                rs.getLong("total_deaths"),
                rs.getString("status")
        );
    }

    private PersistedExperimentConfigRecord mapExperimentConfig(ResultSet rs)
            throws SQLException, JsonProcessingException {
        List<Long> seeds = mapper.readValue(rs.getString("seeds_json"), new TypeReference<>() {
        });
        SimulationConfig baseConfig = mapper.readValue(rs.getString("base_config_json"), SimulationConfig.class);
        return new PersistedExperimentConfigRecord(
                rs.getString("experiment_id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getInt("duration_ticks"),
                rs.getString("behavior_mode"),
                seeds,
                baseConfig,
                rs.getString("created_at")
        );
    }

    private String toJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Failed to serialize object to JSON", e);
        }
    }

    private static void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
        }
    }

    private static void restoreAutoCommit(Connection conn, boolean prevAutoCommit) {
        try {
            conn.setAutoCommit(prevAutoCommit);
        } catch (SQLException ignored) {
        }
    }
}
