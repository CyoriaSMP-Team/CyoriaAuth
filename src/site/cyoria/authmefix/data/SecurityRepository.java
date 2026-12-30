/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.data;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import site.cyoria.authmefix.data.Database;
import site.cyoria.authmefix.flow.WorkflowContext;

public final class SecurityRepository {
    private final Database db;

    public SecurityRepository(Database db) {
        this.db = db;
    }

    /*
     * Enabled aggressive exception aggregation
     */
    public Profile profile(UUID id) {
        try (Connection c = this.db.connection();){
            Profile profile;
            block18: {
                ResultSet r;
                PreparedStatement p;
                block16: {
                    Profile profile2;
                    block17: {
                        p = c.prepareStatement("SELECT * FROM af_profiles WHERE uuid=?");
                        try {
                            p.setString(1, id.toString());
                            r = p.executeQuery();
                            if (r.next()) break block16;
                            this.ensure(c, id);
                            profile2 = new Profile(id, null, null, null, 0L, 0, null, null, 0L);
                            if (p == null) break block17;
                        }
                        catch (Throwable throwable) {
                            if (p != null) {
                                try {
                                    p.close();
                                }
                                catch (Throwable throwable2) {
                                    throwable.addSuppressed(throwable2);
                                }
                            }
                            throw throwable;
                        }
                        p.close();
                    }
                    return profile2;
                }
                profile = new Profile(id, r.getString("verified_email"), r.getString("pending_email"), r.getString("email_code_hash"), r.getLong("email_expires"), r.getInt("email_attempts"), r.getString("totp_secret"), r.getString("pending_totp_secret"), r.getLong("pending_totp_expires"));
                if (p == null) break block18;
                p.close();
            }
            return profile;
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    private void ensure(Connection c, UUID id) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT OR IGNORE INTO af_profiles(uuid) VALUES(?)");){
            p.setString(1, id.toString());
            p.executeUpdate();
        }
    }

    public void saveProfile(Profile p) {
        try (Connection c = this.db.connection();
             PreparedStatement s = c.prepareStatement("INSERT INTO af_profiles(uuid,verified_email,pending_email,email_code_hash,email_expires,email_attempts,totp_secret,pending_totp_secret,pending_totp_expires) VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(uuid) DO UPDATE SET verified_email=excluded.verified_email,pending_email=excluded.pending_email,email_code_hash=excluded.email_code_hash,email_expires=excluded.email_expires,email_attempts=excluded.email_attempts,totp_secret=excluded.totp_secret,pending_totp_secret=excluded.pending_totp_secret,pending_totp_expires=excluded.pending_totp_expires");){
            s.setString(1, p.id().toString());
            s.setString(2, p.verifiedEmail());
            s.setString(3, p.pendingEmail());
            s.setString(4, p.emailCodeHash());
            s.setLong(5, p.emailExpires());
            s.setInt(6, p.emailAttempts());
            s.setString(7, p.totpSecret());
            s.setString(8, p.pendingTotpSecret());
            s.setLong(9, p.pendingTotpExpires());
            s.executeUpdate();
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    /*
     * Enabled aggressive exception aggregation
     */
    public Optional<Session> validSession(UUID id, String ipHash, long now) {
        try (Connection c = this.db.connection();){
            Optional<Session> optional;
            block18: {
                ResultSet r;
                PreparedStatement p;
                block16: {
                    Optional<Session> optional2;
                    block17: {
                        p = c.prepareStatement("SELECT * FROM af_sessions WHERE uuid=? AND revoked_at IS NULL AND expires_at>? ORDER BY created_at DESC LIMIT 1");
                        try {
                            p.setString(1, id.toString());
                            p.setLong(2, now);
                            r = p.executeQuery();
                            if (r.next()) break block16;
                            optional2 = Optional.empty();
                            if (p == null) break block17;
                        }
                        catch (Throwable throwable) {
                            if (p != null) {
                                try {
                                    p.close();
                                }
                                catch (Throwable throwable2) {
                                    throwable.addSuppressed(throwable2);
                                }
                            }
                            throw throwable;
                        }
                        p.close();
                    }
                    return optional2;
                }
                optional = Optional.of(this.session(r));
                if (p == null) break block18;
                p.close();
            }
            return optional;
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    /*
     * Enabled aggressive exception aggregation
     */
    public List<Session> sessions(UUID id) {
        try (Connection c = this.db.connection();){
            ArrayList<Session> arrayList;
            block15: {
                PreparedStatement p = c.prepareStatement("SELECT * FROM af_sessions WHERE uuid=? ORDER BY created_at DESC");
                try {
                    p.setString(1, id.toString());
                    ResultSet r = p.executeQuery();
                    ArrayList<Session> out = new ArrayList<Session>();
                    while (r.next()) {
                        out.add(this.session(r));
                    }
                    arrayList = out;
                    if (p == null) break block15;
                }
                catch (Throwable throwable) {
                    if (p != null) {
                        try {
                            p.close();
                        }
                        catch (Throwable throwable2) {
                            throwable.addSuppressed(throwable2);
                        }
                    }
                    throw throwable;
                }
                p.close();
            }
            return arrayList;
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    private Session session(ResultSet r) throws SQLException {
        return new Session(r.getString("id"), UUID.fromString(r.getString("uuid")), r.getLong("created_at"), r.getLong("expires_at"), r.getLong("revoked_at"), r.getString("auth_level"), r.getString("risk_flags"), r.getString("ip_hash"));
    }

    public void createSession(Session x) {
        try (Connection c = this.db.connection();
             PreparedStatement p = c.prepareStatement("INSERT INTO af_sessions(id,uuid,created_at,last_seen,expires_at,auth_level,risk_flags,ip_hash,source) VALUES(?,?,?,?,?,?,?,?,?)");){
            p.setString(1, x.id());
            p.setString(2, x.uuid().toString());
            p.setLong(3, x.createdAt());
            p.setLong(4, x.createdAt());
            p.setLong(5, x.expiresAt());
            p.setString(6, x.authLevel());
            p.setString(7, x.riskFlags());
            p.setString(8, x.ipHash());
            p.setString(9, "MINECRAFT");
            p.executeUpdate();
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    /*
     * Enabled aggressive exception aggregation
     */
    public boolean revoke(String sid, UUID id) {
        try (Connection c = this.db.connection();){
            boolean bl;
            block14: {
                PreparedStatement p = c.prepareStatement("UPDATE af_sessions SET revoked_at=? WHERE id=? AND uuid=? AND revoked_at IS NULL");
                try {
                    p.setLong(1, Instant.now().toEpochMilli());
                    p.setString(2, sid);
                    p.setString(3, id.toString());
                    boolean bl2 = bl = p.executeUpdate() == 1;
                    if (p == null) break block14;
                }
                catch (Throwable throwable) {
                    if (p != null) {
                        try {
                            p.close();
                        }
                        catch (Throwable throwable2) {
                            throwable.addSuppressed(throwable2);
                        }
                    }
                    throw throwable;
                }
                p.close();
            }
            return bl;
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    public void replaceRecovery(UUID id, List<String> hashes) {
        try (Connection c = this.db.connection();){
            c.setAutoCommit(false);
            try (PreparedStatement d = c.prepareStatement("DELETE FROM af_recovery_codes WHERE uuid=?");){
                d.setString(1, id.toString());
                d.executeUpdate();
            }
            try (PreparedStatement i = c.prepareStatement("INSERT INTO af_recovery_codes(uuid,code_hash) VALUES(?,?)");){
                for (String h : hashes) {
                    i.setString(1, id.toString());
                    i.setString(2, h);
                    i.addBatch();
                }
                i.executeBatch();
            }
            c.commit();
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    /*
     * Enabled aggressive exception aggregation
     */
    public boolean consumeRecovery(UUID id, String hash) {
        try (Connection c = this.db.connection();){
            boolean bl;
            block14: {
                PreparedStatement p = c.prepareStatement("UPDATE af_recovery_codes SET used_at=? WHERE uuid=? AND code_hash=? AND used_at IS NULL");
                try {
                    p.setLong(1, Instant.now().toEpochMilli());
                    p.setString(2, id.toString());
                    p.setString(3, hash);
                    boolean bl2 = bl = p.executeUpdate() == 1;
                    if (p == null) break block14;
                }
                catch (Throwable throwable) {
                    if (p != null) {
                        try {
                            p.close();
                        }
                        catch (Throwable throwable2) {
                            throwable.addSuppressed(throwable2);
                        }
                    }
                    throw throwable;
                }
                p.close();
            }
            return bl;
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    public void audit(UUID id, String type, String outcome, String ip, String context) {
        try (Connection c = this.db.connection();
             PreparedStatement p = c.prepareStatement("INSERT INTO af_audit(uuid,event_type,outcome,source,ip_hash,context_id,metadata,created_at) VALUES(?,?,?,?,?,?,?,?)");){
            p.setString(1, id.toString());
            p.setString(2, type);
            p.setString(3, outcome);
            p.setString(4, "MINECRAFT");
            p.setString(5, ip);
            p.setString(6, context);
            p.setString(7, "{}");
            p.setLong(8, Instant.now().toEpochMilli());
            p.executeUpdate();
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    public void saveWorkflow(WorkflowContext w) {
        try (Connection c = this.db.connection();
             PreparedStatement p = c.prepareStatement("INSERT INTO af_workflows(id,uuid,purpose,state,ip_hash,risk_flags,expires_at,updated_at) VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET state=excluded.state,risk_flags=excluded.risk_flags,updated_at=excluded.updated_at");){
            p.setString(1, w.id());
            p.setString(2, w.playerId().toString());
            p.setString(3, w.purpose().name());
            p.setString(4, w.state().name());
            p.setString(5, w.ipHash());
            p.setString(6, String.join((CharSequence)",", w.riskFlags()));
            p.setLong(7, w.expiresAt());
            p.setLong(8, Instant.now().toEpochMilli());
            p.executeUpdate();
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    /*
     * Enabled aggressive exception aggregation
     */
    public long lastEmailSent(UUID id) {
        try (Connection c = this.db.connection();){
            long l;
            block14: {
                PreparedStatement p = c.prepareStatement("SELECT email_last_sent FROM af_profiles WHERE uuid=?");
                try {
                    p.setString(1, id.toString());
                    ResultSet r = p.executeQuery();
                    long l2 = l = r.next() ? r.getLong(1) : 0L;
                    if (p == null) break block14;
                }
                catch (Throwable throwable) {
                    if (p != null) {
                        try {
                            p.close();
                        }
                        catch (Throwable throwable2) {
                            throwable.addSuppressed(throwable2);
                        }
                    }
                    throw throwable;
                }
                p.close();
            }
            return l;
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    public void markEmailSent(UUID id, long sentAt) {
        try (Connection c = this.db.connection();){
            this.ensure(c, id);
            try (PreparedStatement p = c.prepareStatement("UPDATE af_profiles SET email_last_sent=? WHERE uuid=?");){
                p.setLong(1, sentAt);
                p.setString(2, id.toString());
                p.executeUpdate();
            }
        }
        catch (SQLException e) {
            throw this.fail(e);
        }
    }

    private RuntimeException fail(SQLException e) {
        return new IllegalStateException("AuthMeFIX database failure", e);
    }

    public record Profile(UUID id, String verifiedEmail, String pendingEmail, String emailCodeHash, long emailExpires, int emailAttempts, String totpSecret, String pendingTotpSecret, long pendingTotpExpires) {
    }

    public record Session(String id, UUID uuid, long createdAt, long expiresAt, long revokedAt, String authLevel, String riskFlags, String ipHash) {
    }
}

