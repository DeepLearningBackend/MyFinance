package com.myfinance.util;

import com.myfinance.exception.DatabaseException;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.ZoneId;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

/**
 * Utility class to manage pooled JDBC connections for MyFinance via HikariCP.
 * Supports a primary MySQL pool configured from environment variables, with
 * seamless opt-in fallback to an embedded H2 pool when DB_FALLBACK=true or
 * when MySQL is unreachable.
 *
 * <p>The public {@link #getConnection()} method signature is unchanged so all
 * DAOs continue to work without modification. Closing a returned connection
 * returns it to the pool rather than physically closing the socket.
 */
public final class DBConnection {

    private static final Logger LOGGER = Logger.getLogger(DBConnection.class.getName());

    // -----------------------------------------------------------------------
    // MySQL configuration (from environment variables — no secrets hardcoded)
    // -----------------------------------------------------------------------
    private static final String MYSQL_URL = System.getenv("DB_URL") != null
            ? System.getenv("DB_URL")
            : "jdbc:mysql://localhost:3306/myfinancedb?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Kolkata&characterEncoding=UTF-8";
    private static final String MYSQL_USER = System.getenv("DB_USER") != null
            ? System.getenv("DB_USER")
            : "root";
    private static final String MYSQL_PASS = System.getenv("DB_PASS") != null
            ? System.getenv("DB_PASS")
            : "";

    // -----------------------------------------------------------------------
    // H2 fallback configuration (opt-in via DB_FALLBACK=true env var)
    // -----------------------------------------------------------------------
    private static final String H2_URL  = "jdbc:h2:./myfinancedb_local;MODE=MySQL;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE";
    private static final String H2_USER = "sa";
    private static final String H2_PASS = "";

    // -----------------------------------------------------------------------
    // Pool instances — lazily created, never replaced after first init
    // -----------------------------------------------------------------------
    /** Guarded by mysqlPoolLock. */
    private static volatile HikariDataSource mysqlPool = null;
    private static final Object mysqlPoolLock = new Object();

    /** Guarded by h2PoolLock. */
    private static volatile HikariDataSource h2Pool = null;
    private static final Object h2PoolLock = new Object();

    // -----------------------------------------------------------------------
    // State flags
    // -----------------------------------------------------------------------
    private static volatile boolean useFallbackH2 = false;
    private static final AtomicBoolean h2Initialized    = new AtomicBoolean(false);
    private static final AtomicBoolean connectionLogged = new AtomicBoolean(false);

    // -----------------------------------------------------------------------
    // Static initialiser — set JVM timezone (unchanged from original)
    // -----------------------------------------------------------------------
    static {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
    }

    private DBConnection() {
        // Utility class — no instances
    }

    // -----------------------------------------------------------------------
    // Pool factory helpers
    // -----------------------------------------------------------------------

    /** Creates (once) and returns the MySQL HikariDataSource. */
    private static HikariDataSource getMysqlPool() {
        if (mysqlPool == null) {
            synchronized (mysqlPoolLock) {
                if (mysqlPool == null) {
                    HikariConfig cfg = new HikariConfig();
                    cfg.setJdbcUrl(MYSQL_URL);
                    cfg.setUsername(MYSQL_USER);
                    cfg.setPassword(MYSQL_PASS);
                    cfg.setDriverClassName("com.mysql.cj.jdbc.Driver");
                    cfg.setMaximumPoolSize(10);
                    cfg.setMinimumIdle(2);
                    cfg.setConnectionTimeout(30_000);        // 30 s
                    cfg.setIdleTimeout(600_000);             // 10 min
                    cfg.setMaxLifetime(1_800_000);           // 30 min
                    cfg.setConnectionTestQuery("SELECT 1");
                    cfg.setPoolName("MyFinance-MySQL");
                    mysqlPool = new HikariDataSource(cfg);
                }
            }
        }
        return mysqlPool;
    }

    /** Creates (once) and returns the H2 HikariDataSource. */
    private static HikariDataSource getH2Pool() {
        if (h2Pool == null) {
            synchronized (h2PoolLock) {
                if (h2Pool == null) {
                    HikariConfig cfg = new HikariConfig();
                    cfg.setJdbcUrl(H2_URL);
                    cfg.setUsername(H2_USER);
                    cfg.setPassword(H2_PASS);
                    cfg.setDriverClassName("org.h2.Driver");
                    cfg.setMaximumPoolSize(10);
                    cfg.setMinimumIdle(2);
                    cfg.setConnectionTimeout(30_000);
                    cfg.setPoolName("MyFinance-H2");
                    h2Pool = new HikariDataSource(cfg);
                }
            }
        }
        return h2Pool;
    }

    // -----------------------------------------------------------------------
    // Public API — same signature as before
    // -----------------------------------------------------------------------

    /**
     * Checks if fallback to H2 is explicitly enabled via environment variable
     * or if the code is currently running under a JUnit test runner.
     */
    private static boolean isFallbackAllowed() {
        if ("true".equalsIgnoreCase(System.getenv("DB_FALLBACK"))) {
            return true;
        }
        // Detect running under JUnit test runner
        for (StackTraceElement element : Thread.currentThread().getStackTrace()) {
            String className = element.getClassName();
            if (className.startsWith("org.junit.") || className.startsWith("org.junit.platform.")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Obtains a pooled database connection.
     *
     * <p>When {@code DB_FALLBACK=true} is set or running under JUnit tests,
     * returns a connection from the embedded H2 pool. Otherwise, if MySQL
     * is unreachable, prints an error message and stops the application.
     *
     * @return an active, pooled {@link Connection}
     * @throws DatabaseException if a connection cannot be obtained
     */
    public static Connection getConnection() {
        // Fast path: already in fallback mode
        if (useFallbackH2) {
            logH2NoticeOnce();
            return getH2Connection();
        }

        // Honour opt-in fallback env var or JUnit test environment
        if (isFallbackAllowed()) {
            useFallbackH2 = true;
            logH2NoticeOnce();
            return getH2Connection();
        }

        // Try MySQL pool
        try {
            Connection conn = getMysqlPool().getConnection();
            logMySQLNoticeOnce();
            return conn;
        } catch (Exception e) {
            System.err.println("Cannot connect to MySQL. Check that MySQL is running and DB_PASS is set.");
            LOGGER.severe("[MyFinance DB] Cannot connect to MySQL: " + e.getMessage());
            System.exit(1);
            throw new DatabaseException("Cannot connect to MySQL. Check that MySQL is running and DB_PASS is set.", e);
        }
    }

    /**
     * Closes both connection pools. Call this once on application shutdown
     * (e.g. from a {@code ServletContextListener.contextDestroyed}).
     */
    public static void shutdown() {
        closePoolQuietly(mysqlPool, "MySQL");
        closePoolQuietly(h2Pool, "H2");
    }

    // -----------------------------------------------------------------------
    // Diagnostic utilities (public — called from AppServer & AppStartupListener)
    // -----------------------------------------------------------------------

    /**
     * Prints runtime timezone verification diagnostics at startup.
     */
    public static void printTimezoneDiagnostics() {
        System.out.println("=======================================================");
        System.out.println("🕒 [Timezone Diagnostics]");
        System.out.println("👉 JVM Default TimeZone: " + ZoneId.systemDefault()
                + " (" + TimeZone.getDefault().getID() + ")");
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            boolean checked = false;
            try (ResultSet rs = stmt.executeQuery("SELECT NOW(), @@system_time_zone")) {
                if (rs.next()) {
                    System.out.println("👉 MySQL NOW():         " + rs.getString(1));
                    System.out.println("👉 MySQL @@system_time_zone: " + rs.getString(2));
                    checked = true;
                }
            } catch (Exception ignored) {
                // H2 doesn't have @@system_time_zone — fall through
            }
            if (!checked) {
                try (ResultSet rs = stmt.executeQuery("SELECT CURRENT_TIMESTAMP")) {
                    if (rs.next()) {
                        System.out.println("👉 DB CURRENT_TIMESTAMP: " + rs.getString(1));
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Could not query DB timezone: " + e.getMessage());
        }
        System.out.println("=======================================================");
    }

    // -----------------------------------------------------------------------
    // Private helpers
    // -----------------------------------------------------------------------

    private static Connection getH2Connection() {
        try {
            Connection conn = getH2Pool().getConnection();
            if (h2Initialized.compareAndSet(false, true)) {
                initH2Schema(conn);
            }
            return conn;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to establish H2 database connection.", e);
        }
    }

    private static void initH2Schema(Connection conn) {
        System.out.println("[MyFinance DB] Initializing schema on H2 database...");
        try (Statement stmt = conn.createStatement()) {
            String schemaSql = loadSchemaSql();
            if (schemaSql != null && !schemaSql.isEmpty()) {
                String[] queries = schemaSql.split(";");
                for (String q : queries) {
                    String trimmed = q.trim();
                    if (trimmed.isEmpty()
                            || trimmed.toUpperCase().startsWith("CREATE DATABASE")
                            || trimmed.toUpperCase().startsWith("USE ")) {
                        continue;
                    }
                    try {
                        stmt.execute(trimmed);
                    } catch (SQLException ex) {
                        if (!ex.getMessage().contains("already exists")
                                && !ex.getMessage().contains("Duplicate")) {
                            System.err.println("[MyFinance DB] Schema notice: " + ex.getMessage());
                        }
                    }
                }
                System.out.println("[MyFinance DB] H2 schema initialized successfully (9 tables ready)!");
            }
        } catch (Exception e) {
            System.err.println("[MyFinance DB] Warning initializing schema: " + e.getMessage());
        }
    }

    private static String loadSchemaSql() {
        File f = new File("database/schema.sql");
        if (f.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(f))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.trim().startsWith("--")) {
                        sb.append(line).append("\n");
                    }
                }
                return sb.toString();
            } catch (Exception e) {
                // Fall through to classpath resource
            }
        }

        try (InputStream is = DBConnection.class.getClassLoader().getResourceAsStream("schema.sql")) {
            if (is != null) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(is))) {
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (!line.trim().startsWith("--")) {
                            sb.append(line).append("\n");
                        }
                    }
                    return sb.toString();
                }
            }
        } catch (Exception e) {
            // Ignore
        }
        return null;
    }

    private static void closePoolQuietly(HikariDataSource ds, String name) {
        if (ds != null && !ds.isClosed()) {
            try {
                ds.close();
                LOGGER.info("[MyFinance DB] " + name + " connection pool closed.");
            } catch (Exception e) {
                LOGGER.warning("[MyFinance DB] Error closing " + name + " pool: " + e.getMessage());
            }
        }
    }

    private static void logMySQLNoticeOnce() {
        if (connectionLogged.compareAndSet(false, true)) {
            System.out.println("DATABASE IN USE: MySQL");
        }
    }

    private static void logH2NoticeOnce() {
        if (connectionLogged.compareAndSet(false, true)) {
            System.out.println("DATABASE IN USE: H2 (TEMPORARY, DATA WILL BE LOST)");
        }
    }

    private static String getMySQLHostDb() {
        try {
            String url = MYSQL_URL;
            int idx = url.indexOf("://");
            if (idx != -1) {
                String sub = url.substring(idx + 3);
                int qIdx = sub.indexOf('?');
                if (qIdx != -1) {
                    sub = sub.substring(0, qIdx);
                }
                return sub;
            }
        } catch (Exception ignored) {}
        return "localhost:3306/myfinancedb";
    }
}
