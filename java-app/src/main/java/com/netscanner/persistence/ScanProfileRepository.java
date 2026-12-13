package com.netscanner.persistence;

import com.netscanner.model.ScanProfile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** SQLite persistence for reusable Host Discovery and TCP Port Scan profiles. */
public final class ScanProfileRepository {
    private static final int MIN_TIMEOUT_MS = 100;
    private static final int MAX_TIMEOUT_MS = 3000;
    private static final int MAX_WORKERS = 128;
    private static final int MAX_NAME_LENGTH = 64;

    private final Path databasePath;
    private final String jdbcUrl;

    public ScanProfileRepository(Path databasePath) throws IOException, SQLException {
        if (databasePath == null) {
            throw new IllegalArgumentException("databasePath must not be null.");
        }
        this.databasePath = databasePath.toAbsolutePath().normalize();
        Path parent = this.databasePath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        this.jdbcUrl = "jdbc:sqlite:" + this.databasePath;
        initialize();
    }

    private Connection openConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        return connection;
    }

    private void initialize() throws SQLException {
        String sql = """
                CREATE TABLE IF NOT EXISTS scan_profiles (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL COLLATE NOCASE UNIQUE
                        CHECK (length(trim(name)) BETWEEN 1 AND 64),
                    scan_type TEXT NOT NULL
                        CHECK (scan_type IN ('HOST_DISCOVERY', 'TCP_PORT_SCAN')),
                    target TEXT NOT NULL CHECK (length(trim(target)) > 0),
                    ports TEXT,
                    timeout_ms INTEGER NOT NULL CHECK (timeout_ms BETWEEN 100 AND 3000),
                    max_workers INTEGER NOT NULL CHECK (max_workers BETWEEN 1 AND 128),
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    CHECK (
                        (scan_type = 'HOST_DISCOVERY' AND ports IS NULL)
                        OR
                        (scan_type = 'TCP_PORT_SCAN' AND ports IS NOT NULL AND length(trim(ports)) > 0)
                    )
                )
                """;
        try (Connection connection = openConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(sql);
            statement.execute("""
                    CREATE INDEX IF NOT EXISTS idx_scan_profiles_updated_at
                    ON scan_profiles (updated_at DESC, id DESC)
                    """);
        }
    }

    /** Returns all profiles in case-insensitive name order. */
    public List<ScanProfile> findAll() throws SQLException {
        String sql = """
                SELECT id, name, scan_type, target, ports, timeout_ms, max_workers, created_at, updated_at
                FROM scan_profiles
                ORDER BY name COLLATE NOCASE ASC, id ASC
                """;
        List<ScanProfile> profiles = new ArrayList<>();
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                profiles.add(readProfile(result));
            }
        }
        return profiles;
    }

    /** Validates and inserts a new reusable scan configuration. */
    public ScanProfile createProfile(
            String name,
            String scanType,
            String target,
            String ports,
            int timeoutMs,
            int maxWorkers
    ) throws SQLException {
        ProfileValues values = validate(name, scanType, target, ports, timeoutMs, maxWorkers);
        String now = Instant.now().toString();
        String sql = """
                INSERT INTO scan_profiles
                    (name, scan_type, target, ports, timeout_ms, max_workers, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection connection = openConnection()) {
            ensureNameAvailable(connection, values.name(), 0);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindValues(statement, values);
                statement.setString(7, now);
                statement.setString(8, now);
                statement.executeUpdate();
            }
            long id;
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery("SELECT last_insert_rowid()")) {
                if (!result.next()) {
                    throw new SQLException("Could not retrieve the new scan profile ID.");
                }
                id = result.getLong(1);
            }
            return findById(connection, id);
        }
    }

    /** Updates one profile while preserving its identity and creation time. */
    public ScanProfile updateProfile(
            long id,
            String name,
            String scanType,
            String target,
            String ports,
            int timeoutMs,
            int maxWorkers
    ) throws SQLException {
        if (id < 1) {
            throw new IllegalArgumentException("A valid profile ID is required.");
        }
        ProfileValues values = validate(name, scanType, target, ports, timeoutMs, maxWorkers);
        String sql = """
                UPDATE scan_profiles
                SET name = ?, scan_type = ?, target = ?, ports = ?,
                    timeout_ms = ?, max_workers = ?, updated_at = ?
                WHERE id = ?
                """;
        try (Connection connection = openConnection()) {
            ensureNameAvailable(connection, values.name(), id);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindValues(statement, values);
                statement.setString(7, Instant.now().toString());
                statement.setLong(8, id);
                if (statement.executeUpdate() != 1) {
                    throw new IllegalArgumentException("The selected scan profile no longer exists.");
                }
            }
            return findById(connection, id);
        }
    }

    /** Deletes the selected profile without changing scan history. */
    public void deleteProfile(long id) throws SQLException {
        if (id < 1) {
            throw new IllegalArgumentException("A valid profile ID is required.");
        }
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM scan_profiles WHERE id = ?")) {
            statement.setLong(1, id);
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("The selected scan profile no longer exists.");
            }
        }
    }

    private static void bindValues(PreparedStatement statement, ProfileValues values) throws SQLException {
        statement.setString(1, values.name());
        statement.setString(2, values.scanType());
        statement.setString(3, values.target());
        if (values.ports() == null) {
            statement.setNull(4, java.sql.Types.VARCHAR);
        } else {
            statement.setString(4, values.ports());
        }
        statement.setInt(5, values.timeoutMs());
        statement.setInt(6, values.maxWorkers());
    }

    private static ProfileValues validate(
            String name,
            String scanType,
            String target,
            String ports,
            int timeoutMs,
            int maxWorkers
    ) {
        String normalizedName = name == null ? "" : name.trim();
        if (normalizedName.isEmpty() || normalizedName.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Profile name must contain between 1 and 64 characters.");
        }
        if (!"HOST_DISCOVERY".equals(scanType) && !"TCP_PORT_SCAN".equals(scanType)) {
            throw new IllegalArgumentException("Select Host Discovery or TCP Port Scan.");
        }
        String normalizedTarget = target == null ? "" : target.trim();
        if (normalizedTarget.isEmpty()) {
            throw new IllegalArgumentException("A target is required.");
        }
        String normalizedPorts = null;
        if ("TCP_PORT_SCAN".equals(scanType)) {
            normalizedPorts = ports == null ? "" : ports.trim();
            if (normalizedPorts.isEmpty()) {
                throw new IllegalArgumentException("At least one TCP port or range is required.");
            }
        }
        if (timeoutMs < MIN_TIMEOUT_MS || timeoutMs > MAX_TIMEOUT_MS) {
            throw new IllegalArgumentException("Timeout must be between 100 and 3000 ms.");
        }
        if (maxWorkers < 1 || maxWorkers > MAX_WORKERS) {
            throw new IllegalArgumentException("Max workers must be between 1 and 128.");
        }
        return new ProfileValues(
                normalizedName, scanType, normalizedTarget, normalizedPorts, timeoutMs, maxWorkers
        );
    }

    private static void ensureNameAvailable(Connection connection, String name, long excludedId)
            throws SQLException {
        String sql = "SELECT 1 FROM scan_profiles WHERE name = ? COLLATE NOCASE AND id <> ? LIMIT 1";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            statement.setLong(2, excludedId);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    throw new IllegalArgumentException("A profile with this name already exists.");
                }
            }
        }
    }

    private static ScanProfile findById(Connection connection, long id) throws SQLException {
        String sql = """
                SELECT id, name, scan_type, target, ports, timeout_ms, max_workers, created_at, updated_at
                FROM scan_profiles WHERE id = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("The saved scan profile could not be read back.");
                }
                return readProfile(result);
            }
        }
    }

    private static ScanProfile readProfile(ResultSet result) throws SQLException {
        return new ScanProfile(
                result.getLong("id"),
                result.getString("name"),
                result.getString("scan_type"),
                result.getString("target"),
                result.getString("ports"),
                result.getInt("timeout_ms"),
                result.getInt("max_workers"),
                result.getString("created_at"),
                result.getString("updated_at")
        );
    }

    public Path databasePath() {
        return databasePath;
    }

    private record ProfileValues(
            String name,
            String scanType,
            String target,
            String ports,
            int timeoutMs,
            int maxWorkers
    ) {
    }
}
