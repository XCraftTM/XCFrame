package dev.xcrafttm.xcframe.paper.storage;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * One SQLite connection (driver bundled with Paper). Reads at startup run on the caller; writes go through a single
 * background thread so the main thread never waits for the disk and statements never interleave.
 */
public final class Database implements AutoCloseable {

    private final Connection connection;
    private final ExecutorService writer;
    private final Logger logger;

    public Database(Path file, Logger logger) throws SQLException {
        this.logger = logger;
        this.connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        this.writer = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "XCFrame-DB");
            thread.setDaemon(true);
            return thread;
        });
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL");
            st.execute("PRAGMA synchronous=NORMAL");
            st.execute("PRAGMA busy_timeout=5000");
            st.execute("PRAGMA foreign_keys=ON");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS media (
                      hash TEXT PRIMARY KEY,
                      type TEXT NOT NULL,
                      width INTEGER NOT NULL,
                      height INTEGER NOT NULL,
                      frame_count INTEGER NOT NULL,
                      duration_ms INTEGER NOT NULL,
                      size_bytes INTEGER NOT NULL,
                      name TEXT NOT NULL UNIQUE,
                      uploader TEXT,
                      uploader_name TEXT,
                      source TEXT NOT NULL,
                      created INTEGER NOT NULL
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS frames (
                      id TEXT PRIMARY KEY,
                      world TEXT NOT NULL,
                      x INTEGER NOT NULL,
                      y INTEGER NOT NULL,
                      z INTEGER NOT NULL,
                      facing INTEGER NOT NULL,
                      rotation INTEGER NOT NULL,
                      width REAL NOT NULL,
                      height REAL NOT NULL,
                      offset_u REAL NOT NULL,
                      offset_v REAL NOT NULL,
                      media_hash TEXT NOT NULL,
                      fit TEXT NOT NULL,
                      full_bright INTEGER NOT NULL,
                      anim_start INTEGER NOT NULL,
                      owner TEXT NOT NULL,
                      owner_name TEXT NOT NULL,
                      created INTEGER NOT NULL
                    )""");
            st.execute("CREATE INDEX IF NOT EXISTS frames_world ON frames(world)");
            addColumnIfMissing(st, "frames", "filter", "TEXT NOT NULL DEFAULT 'AUTO'");
        }
    }

    /** Small schema migration for databases created by older versions. */
    private static void addColumnIfMissing(Statement st, String table, String column, String definition)
            throws SQLException {
        try (java.sql.ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    return;
                }
            }
        }
        st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }

    public Connection connection() {
        return connection;
    }

    @FunctionalInterface
    public interface SqlTask {
        void run(Connection connection) throws SQLException;
    }

    /** Queues a write on the database thread. Failures are logged, never thrown at the caller. */
    public void write(SqlTask task) {
        writer.execute(() -> {
            try {
                task.run(connection);
            } catch (SQLException e) {
                logger.log(Level.SEVERE, "Database write failed", e);
            }
        });
    }

    @Override
    public void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) {
                logger.warning("Database writes did not finish within 10 s");
            }
            connection.close();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Closing the database failed", e);
        }
    }
}
