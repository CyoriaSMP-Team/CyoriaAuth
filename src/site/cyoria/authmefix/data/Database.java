/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.data;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.logging.Logger;

public final class Database {
    private static final String SQLITE_PREFIX = "jdbc:sqlite:";
    private final String url;
    private final Logger log;

    public Database(String url, Logger log) {
        this.url = url;
        this.log = log;
    }

    public Connection connection() throws SQLException {
        this.ensureSqliteParent();
        return DriverManager.getConnection(this.url);
    }

    private void ensureSqliteParent() throws SQLException {
        if (!this.url.startsWith(SQLITE_PREFIX)) {
            return;
        }
        File database = new File(this.url.substring(SQLITE_PREFIX.length())).getAbsoluteFile();
        File parent = database.getParentFile();
        if (!(parent == null || parent.isDirectory() || parent.mkdirs() || parent.isDirectory())) {
            throw new SQLException("Cannot create SQLite directory: " + String.valueOf(parent));
        }
    }

    public void migrate() {
        try (Connection c = this.connection();
             Statement s = c.createStatement();){
            s.executeUpdate("CREATE TABLE IF NOT EXISTS af_profiles (uuid TEXT PRIMARY KEY, verified_email TEXT, pending_email TEXT, email_code_hash TEXT, email_expires INTEGER, email_attempts INTEGER NOT NULL DEFAULT 0, email_last_sent INTEGER, totp_secret TEXT, pending_totp_secret TEXT, pending_totp_expires INTEGER)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS af_sessions (id TEXT PRIMARY KEY, uuid TEXT NOT NULL, created_at INTEGER NOT NULL, last_seen INTEGER NOT NULL, expires_at INTEGER NOT NULL, revoked_at INTEGER, auth_level TEXT NOT NULL, risk_flags TEXT NOT NULL, ip_hash TEXT NOT NULL, source TEXT NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS af_recovery_codes (id INTEGER PRIMARY KEY AUTOINCREMENT, uuid TEXT NOT NULL, code_hash TEXT NOT NULL, used_at INTEGER)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS af_audit (id INTEGER PRIMARY KEY AUTOINCREMENT, uuid TEXT NOT NULL, event_type TEXT NOT NULL, outcome TEXT NOT NULL, source TEXT NOT NULL, ip_hash TEXT, context_id TEXT, metadata TEXT, created_at INTEGER NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS af_workflows (id TEXT PRIMARY KEY, uuid TEXT NOT NULL, purpose TEXT NOT NULL, state TEXT NOT NULL, ip_hash TEXT NOT NULL, risk_flags TEXT NOT NULL, expires_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
        }
        catch (SQLException e) {
            throw new IllegalStateException("Cannot migrate AuthMeFIX database at " + this.url, e);
        }
    }
}

