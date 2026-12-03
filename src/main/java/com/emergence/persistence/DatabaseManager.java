package com.emergence.persistence;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Manages SQLite JDBC connections, schema initialization, and transaction lifecycle.
 */
public final class DatabaseManager implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(DatabaseManager.class);

    private final String jdbcUrl;
    private Connection connection;
    private boolean closed = false;

    public DatabaseManager(Path dbFilePath) {
        Objects.requireNonNull(dbFilePath, "dbFilePath must not be null");
        Path absPath = dbFilePath.toAbsolutePath();
        Path parent = absPath.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new PersistenceException("Failed to create database parent directory: " + parent, e);
            }
        }
        this.jdbcUrl = "jdbc:sqlite:" + absPath;
        initialize();
    }

    private DatabaseManager(String jdbcUrl) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl must not be null");
        initialize();
    }

    public static DatabaseManager inMemory() {
        return new DatabaseManager("jdbc:sqlite::memory:");
    }

    private void initialize() {
        try {
            this.connection = DriverManager.getConnection(jdbcUrl);
            try (Statement stmt = connection.createStatement()) {
                stmt.execute("PRAGMA foreign_keys = ON;");
            }
            initializeSchema();
            LOG.info("SQLite database initialized: {}", jdbcUrl);
        } catch (SQLException e) {
            closeQuietly();
            throw new PersistenceException("Failed to initialize SQLite database: " + jdbcUrl, e);
        }
    }

    public synchronized Connection getConnection() {
        if (closed || connection == null) {
            throw new PersistenceException("DatabaseManager is closed");
        }
        return connection;
    }

    private void initializeSchema() throws SQLException {
        String[] ddlStatements = {
                """
                CREATE TABLE IF NOT EXISTS simulation_configs (
                    config_id TEXT PRIMARY KEY,
                    created_at TEXT NOT NULL,
                    world_width INTEGER NOT NULL,
                    world_height INTEGER NOT NULL,
                    initial_population INTEGER NOT NULL,
                    max_population INTEGER NOT NULL,
                    random_seed INTEGER NOT NULL,
                    mutation_rate REAL NOT NULL,
                    mutation_strength REAL NOT NULL,
                    config_json TEXT NOT NULL
                );
                """,
                """
                CREATE TABLE IF NOT EXISTS simulation_sessions (
                    session_id TEXT PRIMARY KEY,
                    config_id TEXT NOT NULL,
                    name TEXT NOT NULL,
                    behavior_mode TEXT NOT NULL,
                    started_at TEXT NOT NULL,
                    ended_at TEXT,
                    total_ticks INTEGER NOT NULL,
                    final_population INTEGER NOT NULL,
                    total_births INTEGER NOT NULL,
                    total_deaths INTEGER NOT NULL,
                    status TEXT NOT NULL,
                    FOREIGN KEY (config_id) REFERENCES simulation_configs(config_id) ON DELETE RESTRICT
                );
                """,
                """
                CREATE TABLE IF NOT EXISTS analytics_metrics (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    session_id TEXT NOT NULL,
                    tick INTEGER NOT NULL,
                    total_population INTEGER NOT NULL,
                    total_births INTEGER NOT NULL,
                    total_deaths INTEGER NOT NULL,
                    birth_rate REAL NOT NULL,
                    death_rate REAL NOT NULL,
                    survival_rate REAL NOT NULL,
                    average_energy REAL NOT NULL,
                    average_health REAL NOT NULL,
                    average_age REAL NOT NULL,
                    resources_available REAL NOT NULL,
                    resources_consumed REAL NOT NULL,
                    cooperation_rate REAL NOT NULL,
                    defection_rate REAL NOT NULL,
                    average_payoff REAL NOT NULL,
                    active_groups INTEGER NOT NULL,
                    groups_formed INTEGER NOT NULL,
                    groups_dissolved INTEGER NOT NULL,
                    network_density REAL NOT NULL,
                    average_trust REAL NOT NULL,
                    max_generation INTEGER NOT NULL,
                    average_generation REAL NOT NULL,
                    population_diversity REAL NOT NULL,
                    FOREIGN KEY (session_id) REFERENCES simulation_sessions(session_id) ON DELETE CASCADE
                );
                """,
                """
                CREATE INDEX IF NOT EXISTS idx_analytics_session_tick
                    ON analytics_metrics (session_id, tick);
                """,
                """
                CREATE TABLE IF NOT EXISTS population_statistics (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    session_id TEXT NOT NULL,
                    tick INTEGER NOT NULL,
                    mean_aggression REAL NOT NULL,
                    mean_cooperation REAL NOT NULL,
                    mean_sociability REAL NOT NULL,
                    mean_exploration REAL NOT NULL,
                    mean_risk_tolerance REAL NOT NULL,
                    mean_trust_propensity REAL NOT NULL,
                    trait_distribution_json TEXT NOT NULL,
                    strategy_distribution_json TEXT NOT NULL,
                    trait_survival_correlation_json TEXT,
                    FOREIGN KEY (session_id) REFERENCES simulation_sessions(session_id) ON DELETE CASCADE
                );
                """,
                """
                CREATE TABLE IF NOT EXISTS experiment_configs (
                    experiment_id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    description TEXT NOT NULL,
                    duration_ticks INTEGER NOT NULL,
                    behavior_mode TEXT NOT NULL,
                    seeds_json TEXT NOT NULL,
                    base_config_json TEXT NOT NULL,
                    created_at TEXT NOT NULL
                );
                """,
                """
                CREATE TABLE IF NOT EXISTS experiment_results (
                    run_id TEXT PRIMARY KEY,
                    experiment_id TEXT NOT NULL,
                    session_id TEXT NOT NULL,
                    seed INTEGER NOT NULL,
                    duration_ticks INTEGER NOT NULL,
                    execution_time_ms INTEGER NOT NULL,
                    final_population INTEGER NOT NULL,
                    survival_rate REAL NOT NULL,
                    population_growth_rate REAL NOT NULL,
                    cooperation_rate REAL NOT NULL,
                    average_energy REAL NOT NULL,
                    max_generation INTEGER NOT NULL,
                    population_diversity REAL NOT NULL,
                    total_resources_consumed REAL NOT NULL,
                    strategy_effectiveness_json TEXT NOT NULL,
                    evolutionary_trend_json TEXT NOT NULL,
                    recorded_at TEXT NOT NULL,
                    FOREIGN KEY (experiment_id) REFERENCES experiment_configs(experiment_id) ON DELETE CASCADE,
                    FOREIGN KEY (session_id) REFERENCES simulation_sessions(session_id) ON DELETE CASCADE
                );
                """
        };

        try (Statement stmt = connection.createStatement()) {
            for (String ddl : ddlStatements) {
                stmt.execute(ddl);
            }
        }
    }

    public synchronized List<String> listTables() {
        String sql = "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name";
        List<String> tables = new ArrayList<>();
        try (PreparedStatement ps = getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                tables.add(rs.getString("name"));
            }
            return tables;
        } catch (SQLException e) {
            throw new PersistenceException("Failed to list database tables", e);
        }
    }

    private void closeQuietly() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
            }
        }
    }

    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            closeQuietly();
            connection = null;
        }
    }
}
