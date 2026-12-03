package com.emergence.persistence;

import com.emergence.analytics.ExperimentConfig;
import com.emergence.core.SimulationConfig;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Handles JSON export/import, strict input validation, and default restoration
 * for {@link SimulationConfig} and {@link ExperimentConfig}.
 */
public final class ConfigManager {

    private static final ObjectMapper MAPPER = createStrictMapper();

    private ConfigManager() {
    }

    private static ObjectMapper createStrictMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.enable(SerializationFeature.INDENT_OUTPUT);
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
        return mapper;
    }

    public static SimulationConfig createDefaultSimulationConfig() {
        return new SimulationConfig();
    }

    public static ExperimentConfig createDefaultExperimentConfig() {
        ExperimentConfig cfg = new ExperimentConfig(
                "Default Laboratory Experiment",
                "Standard 100x100 multi-agent experiment with balanced resources and mutation.",
                100,
                new SimulationConfig()
        );
        cfg.withSeedRange(42L, 3);
        return cfg;
    }

    public static String toJson(SimulationConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        config.validate();
        try {
            return MAPPER.writeValueAsString(config);
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Failed to serialize SimulationConfig to JSON", e);
        }
    }

    public static String toJson(ExperimentConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        config.validate();
        try {
            return MAPPER.writeValueAsString(config);
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Failed to serialize ExperimentConfig to JSON", e);
        }
    }

    public static SimulationConfig fromSimulationConfigJson(String json) {
        if (json == null || json.isBlank()) {
            throw new PersistenceException("Configuration JSON content is empty.");
        }
        try {
            SimulationConfig config = MAPPER.readValue(json, SimulationConfig.class);
            if (config == null) {
                throw new PersistenceException("Configuration JSON decoded to null.");
            }
            config.validate();
            return config;
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Invalid SimulationConfig JSON: " + e.getOriginalMessage(), e);
        } catch (IllegalArgumentException e) {
            throw new PersistenceException("Invalid SimulationConfig parameter: " + e.getMessage(), e);
        }
    }

    public static ExperimentConfig fromExperimentConfigJson(String json) {
        if (json == null || json.isBlank()) {
            throw new PersistenceException("Experiment configuration JSON content is empty.");
        }
        try {
            ExperimentConfig config = MAPPER.readValue(json, ExperimentConfig.class);
            if (config == null) {
                throw new PersistenceException("Experiment configuration JSON decoded to null.");
            }
            config.validate();
            return config;
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Invalid ExperimentConfig JSON: " + e.getOriginalMessage(), e);
        } catch (IllegalArgumentException e) {
            throw new PersistenceException("Invalid ExperimentConfig parameter: " + e.getMessage(), e);
        }
    }

    public static void exportSimulationConfig(SimulationConfig config, Path path) {
        Objects.requireNonNull(path, "path must not be null");
        String json = toJson(config);
        writeFile(path, json);
    }

    public static SimulationConfig importSimulationConfig(Path path) {
        String json = readFile(path);
        return fromSimulationConfigJson(json);
    }

    public static void exportExperimentConfig(ExperimentConfig config, Path path) {
        Objects.requireNonNull(path, "path must not be null");
        String json = toJson(config);
        writeFile(path, json);
    }

    public static ExperimentConfig importExperimentConfig(Path path) {
        String json = readFile(path);
        return fromExperimentConfigJson(json);
    }

    private static void writeFile(Path path, String content) {
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new PersistenceException("Failed to write configuration file: " + path, e);
        }
    }

    private static String readFile(Path path) {
        Objects.requireNonNull(path, "path must not be null");
        if (!Files.exists(path)) {
            throw new PersistenceException("Configuration file does not exist: " + path);
        }
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new PersistenceException("Failed to read configuration file: " + path, e);
        }
    }
}
