/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.entity.Player
 *  org.bukkit.event.Event
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 */
package site.cyoria.authmefix.core;

import com.cyoriasmp.core.scheduler.FoliaScheduler;
import java.net.InetAddress;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import site.cyoria.authmefix.api.AuthenticationWorkflowService;
import site.cyoria.authmefix.api.SecuritySessionService;
import site.cyoria.authmefix.auth.AuthMeAdapter;
import site.cyoria.authmefix.core.Crypto;
import site.cyoria.authmefix.core.Settings;
import site.cyoria.authmefix.core.SmtpMailer;
import site.cyoria.authmefix.core.TotpQrPresenter;
import site.cyoria.authmefix.data.SecurityRepository;
import site.cyoria.authmefix.event.AuthMeFixAuthenticationSuccessEvent;
import site.cyoria.authmefix.event.AuthMeFixEmailVerifiedEvent;
import site.cyoria.authmefix.event.AuthMeFixSessionRevokedEvent;
import site.cyoria.authmefix.event.AuthMeFixStepUpRequiredEvent;
import site.cyoria.authmefix.flow.WorkflowContext;
import site.cyoria.authmefix.flow.WorkflowState;
import site.cyoria.authmefix.policy.PolicyDecision;
import site.cyoria.authmefix.policy.SecurityPolicyEngine;

public final class AuthService
implements AuthenticationWorkflowService,
SecuritySessionService {
    private final JavaPlugin plugin;
    private final Settings settings;
    private final SecurityRepository repo;
    private final AuthMeAdapter authMe;
    private final Logger log;
    private final Crypto crypto;
    private final SmtpMailer mailer;
    private final SecurityPolicyEngine policy;
    private final Map<UUID, WorkflowContext> contexts = new ConcurrentHashMap<UUID, WorkflowContext>();
    private final Map<UUID, Long> recentReauth = new ConcurrentHashMap<UUID, Long>();
    private final Set<UUID> emailDeliveries = ConcurrentHashMap.newKeySet();

    public AuthService(JavaPlugin plugin, Settings settings, SecurityRepository repo, AuthMeAdapter authMe, Logger log) {
        this.plugin = plugin;
        this.settings = settings;
        this.repo = repo;
        this.authMe = authMe;
        this.log = log;
        this.crypto = new Crypto(settings.key());
        this.mailer = new SmtpMailer(settings.mail(), log);
        this.policy = new SecurityPolicyEngine(settings);
    }

    public void start() {
        this.plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(this.plugin, task -> this.contexts.values().removeIf(w -> {
            if (w.expired()) {
                w.transition(WorkflowState.EXPIRED);
                this.repo.saveWorkflow((WorkflowContext)w);
                return true;
            }
            return false;
        }), 20L, 600L);
    }

    public void stop() {
        this.contexts.clear();
        this.recentReauth.clear();
    }

    public void join(Player p) {
        boolean ipChanged;
        if (!this.authMe.registered(p)) {
            return;
        }
        String ip = this.ip(p);
        long now = Instant.now().toEpochMilli();
        Optional valid = this.settings.sessionsEnabled() ? this.repo.validSession(p.getUniqueId(), ip, now) : Optional.empty();
        boolean bl = ipChanged = valid.isPresent() && !((SecurityRepository.Session)valid.get()).ipHash().equals(ip);
        if (this.policy.evaluateSession(valid.isPresent(), ipChanged) == PolicyDecision.ALLOW_SESSION) {
            this.authMe.finaliseLogin(p);
            this.repo.audit(p.getUniqueId(), "SESSION_RESUME", "SUCCESS", ip, null);
            return;
        }
        WorkflowContext w = new WorkflowContext(p.getUniqueId(), WorkflowContext.Purpose.LOGIN, ip, now + this.settings.contextTimeout().toMillis());
        w.transition(WorkflowState.AUTHENTICATION_REQUIRED);
        if (ipChanged) {
            w.risk("IP_CHANGED");
        }
        if (!valid.isPresent()) {
            w.risk("SESSION_EXPIRED");
        }
        this.contexts.put(p.getUniqueId(), w);
        this.repo.saveWorkflow(w);
    }

    public void leave(Player p) {
        this.contexts.remove(p.getUniqueId());
    }

    @Override
    public Optional<WorkflowContext> activeWorkflow(UUID id) {
        return Optional.ofNullable(this.contexts.get(id));
    }

    @Override
    public Optional<WorkflowContext> workflow(String workflowId) {
        return this.contexts.values().stream().filter(w -> w.id().equals(workflowId)).findFirst();
    }

    public String requestExternalApproval(Player p) {
        WorkflowContext w = this.contexts.get(p.getUniqueId());
        if (w == null || w.state() != WorkflowState.TOTP_CHALLENGE) {
            return "No step-up challenge is pending.";
        }
        w.transition(WorkflowState.EXTERNAL_APPROVAL_CHALLENGE);
        this.repo.saveWorkflow(w);
        return "External approval requested: " + w.id();
    }

    @Override
    public boolean approveExternal(String workflowId) {
        Optional<WorkflowContext> found = this.workflow(workflowId);
        if (found.isEmpty() || found.get().state() != WorkflowState.EXTERNAL_APPROVAL_CHALLENGE) {
            return false;
        }
        WorkflowContext w = found.get();
        Player p = Bukkit.getPlayer((UUID)w.playerId());
        if (p == null) {
            return false;
        }
        this.complete(p, w, "EXTERNAL_APPROVAL");
        return true;
    }

    @Override
    public boolean denyExternal(String workflowId) {
        Optional<WorkflowContext> found = this.workflow(workflowId);
        if (found.isEmpty()) {
            return false;
        }
        WorkflowContext w = found.get();
        w.transition(WorkflowState.DENIED);
        this.repo.saveWorkflow(w);
        this.contexts.remove(w.playerId());
        return true;
    }

    @Override
    public List<SecurityRepository.Session> sessions(UUID id) {
        return this.repo.sessions(id);
    }

    @Override
    public boolean revoke(UUID playerId, String id) {
        return this.repo.revoke(id, playerId);
    }

    public String login(Player p, String password) {
        WorkflowContext c = this.contexts.computeIfAbsent(p.getUniqueId(), id -> {
            WorkflowContext w = new WorkflowContext((UUID)id, WorkflowContext.Purpose.LOGIN, this.ip(p), Instant.now().plus(this.settings.contextTimeout()).toEpochMilli());
            w.transition(WorkflowState.AUTHENTICATION_REQUIRED);
            this.repo.saveWorkflow(w);
            return w;
        });
        if (c.expired()) {
            c.transition(WorkflowState.EXPIRED);
            this.repo.saveWorkflow(c);
            return "Login request expired. Reconnect and try again.";
        }
        if (c.state() != WorkflowState.AUTHENTICATION_REQUIRED) {
            return "Password was already verified; complete the requested security step.";
        }
        c.transition(WorkflowState.PASSWORD_CHECK);
        this.repo.saveWorkflow(c);
        if (!this.authMe.verifyPassword(p, password)) {
            c.failedPassword();
            c.transition(WorkflowState.AUTHENTICATION_REQUIRED);
            this.repo.saveWorkflow(c);
            this.repo.audit(p.getUniqueId(), "PASSWORD", "FAILURE", c.ipHash(), c.id());
            return "Incorrect password.";
        }
        this.repo.audit(p.getUniqueId(), "PASSWORD", "SUCCESS", c.ipHash(), c.id());
        SecurityRepository.Profile profile = this.repo.profile(p.getUniqueId());
        c.transition(WorkflowState.SECURITY_DECISION);
        PolicyDecision decision = this.policy.evaluateLogin(p, profile, c);
        this.repo.saveWorkflow(c);
        if (decision == PolicyDecision.REQUIRE_ENROLLMENT) {
            c.transition(WorkflowState.ENROLLMENT_REQUIRED);
            this.repo.saveWorkflow(c);
            return "This account must enroll in 2FA first: /twofactor setup";
        }
        if (decision == PolicyDecision.REQUIRE_TOTP) {
            c.transition(WorkflowState.TOTP_CHALLENGE);
            this.repo.saveWorkflow(c);
            Bukkit.getPluginManager().callEvent((Event)new AuthMeFixStepUpRequiredEvent(p, c.id()));
            return "Enter your authenticator code: /twofactor code <code>, or use /twofactor recovery <code>.";
        }
        this.complete(p, c, "PASSWORD");
        return "Login approved.";
    }

    public String verifyTotp(Player p, String code) {
        WorkflowContext c = this.contexts.get(p.getUniqueId());
        SecurityRepository.Profile profile = this.repo.profile(p.getUniqueId());
        if (c == null || c.state() != WorkflowState.TOTP_CHALLENGE) {
            return "No TOTP challenge is pending.";
        }
        if (profile.totpSecret() == null || !Crypto.totp(new String(this.crypto.decrypt(profile.totpSecret())), code.replace(" ", ""))) {
            this.repo.audit(p.getUniqueId(), "MFA_TOTP", "FAILURE", c.ipHash(), c.id());
            return "Invalid authenticator code.";
        }
        this.repo.audit(p.getUniqueId(), "MFA_TOTP", "SUCCESS", c.ipHash(), c.id());
        if (c.purpose() == WorkflowContext.Purpose.SENSITIVE_ACTION) {
            this.finishReauth(p, c);
            return "Re-authentication complete.";
        }
        this.complete(p, c, "PASSWORD_TOTP");
        return "Two-factor verification complete.";
    }

    public String verifyRecovery(Player p, String code) {
        WorkflowContext c = this.contexts.get(p.getUniqueId());
        if (c == null || c.state() != WorkflowState.TOTP_CHALLENGE) {
            return "No recovery challenge is pending.";
        }
        if (!this.repo.consumeRecovery(p.getUniqueId(), this.crypto.hash(code.replace("-", "").toUpperCase()))) {
            this.repo.audit(p.getUniqueId(), "RECOVERY_CODE", "FAILURE", c.ipHash(), c.id());
            return "Invalid or already-used recovery code.";
        }
        this.repo.audit(p.getUniqueId(), "RECOVERY_CODE", "SUCCESS", c.ipHash(), c.id());
        this.complete(p, c, "PASSWORD_TOTP");
        return "Recovery code accepted.";
    }

    private void complete(Player p, WorkflowContext c, String level) {
        c.transition(WorkflowState.FULLY_AUTHENTICATED);
        this.repo.saveWorkflow(c);
        long now = Instant.now().toEpochMilli();
        this.repo.createSession(new SecurityRepository.Session(UUID.randomUUID().toString(), p.getUniqueId(), now, now + this.settings.sessionLifetime().toMillis(), 0L, level, String.join((CharSequence)",", c.riskFlags()), c.ipHash()));
        this.authMe.finaliseLogin(p);
        this.contexts.remove(p.getUniqueId());
        this.repo.audit(p.getUniqueId(), "LOGIN", "SUCCESS", c.ipHash(), c.id());
        Bukkit.getPluginManager().callEvent((Event)new AuthMeFixAuthenticationSuccessEvent(p, level));
    }

    public String beginTotp(Player p) {
        SecurityRepository.Profile x = this.repo.profile(p.getUniqueId());
        String secret = Crypto.base32(Crypto.random(20));
        this.repo.saveProfile(new SecurityRepository.Profile(x.id(), x.verifiedEmail(), x.pendingEmail(), x.emailCodeHash(), x.emailExpires(), x.emailAttempts(), x.totpSecret(), this.crypto.encrypt(secret.getBytes()), Instant.now().plus(this.settings.contextTimeout()).toEpochMilli()));
        TotpQrPresenter.send(p, p.getName(), secret);
        return "Secret: " + secret + "  Then confirm: /twofactor confirm <code>";
    }

    public String confirmTotp(Player p, String code) {
        SecurityRepository.Profile x = this.repo.profile(p.getUniqueId());
        if (x.pendingTotpSecret() == null || x.pendingTotpExpires() < Instant.now().toEpochMilli()) {
            return "No active TOTP setup request.";
        }
        String secret = new String(this.crypto.decrypt(x.pendingTotpSecret()));
        if (!Crypto.totp(secret, code.replace(" ", ""))) {
            return "Invalid authenticator code.";
        }
        this.repo.saveProfile(new SecurityRepository.Profile(x.id(), x.verifiedEmail(), x.pendingEmail(), x.emailCodeHash(), x.emailExpires(), x.emailAttempts(), this.crypto.encrypt(secret.getBytes()), null, 0L));
        ArrayList<String> codes = new ArrayList<String>();
        ArrayList<String> hashes = new ArrayList<String>();
        for (int i = 0; i < 10; ++i) {
            String v = this.crypto.randomCode(10);
            codes.add(v);
            hashes.add(this.crypto.hash(v));
        }
        this.repo.replaceRecovery(p.getUniqueId(), hashes);
        this.repo.audit(p.getUniqueId(), "MFA_ENROLL", "SUCCESS", this.ip(p), null);
        return "2FA enabled. Recovery codes (save now): " + String.join((CharSequence)", ", codes);
    }

    public String disableTotp(Player p) {
        if (!this.recentlyReauthenticated(p)) {
            return "Re-authentication required: /security reauth <password>";
        }
        SecurityRepository.Profile x = this.repo.profile(p.getUniqueId());
        if (x.totpSecret() == null) {
            return "2FA is not enabled.";
        }
        this.repo.saveProfile(new SecurityRepository.Profile(x.id(), x.verifiedEmail(), x.pendingEmail(), x.emailCodeHash(), x.emailExpires(), x.emailAttempts(), null, null, 0L));
        this.repo.replaceRecovery(p.getUniqueId(), List.of());
        this.repo.audit(p.getUniqueId(), "MFA_DISABLE", "SUCCESS", this.ip(p), null);
        return "2FA disabled.";
    }

    public String reauthenticate(Player p, String password) {
        WorkflowContext c = new WorkflowContext(p.getUniqueId(), WorkflowContext.Purpose.SENSITIVE_ACTION, this.ip(p), Instant.now().plus(this.settings.contextTimeout()).toEpochMilli());
        c.transition(WorkflowState.SENSITIVE_REAUTH_REQUIRED);
        this.contexts.put(p.getUniqueId(), c);
        this.repo.saveWorkflow(c);
        if (!this.authMe.verifyPassword(p, password)) {
            c.failedPassword();
            this.repo.saveWorkflow(c);
            this.repo.audit(p.getUniqueId(), "SENSITIVE_REAUTH", "FAILURE", c.ipHash(), c.id());
            return "Incorrect password.";
        }
        SecurityRepository.Profile profile = this.repo.profile(p.getUniqueId());
        if (profile.totpSecret() != null) {
            c.transition(WorkflowState.TOTP_CHALLENGE);
            this.repo.saveWorkflow(c);
            return "Enter /twofactor code <code> to complete re-authentication.";
        }
        this.finishReauth(p, c);
        return "Re-authentication complete.";
    }

    private void finishReauth(Player p, WorkflowContext c) {
        c.transition(WorkflowState.FULLY_AUTHENTICATED);
        this.repo.saveWorkflow(c);
        this.recentReauth.put(p.getUniqueId(), Instant.now().plusSeconds(300L).toEpochMilli());
        this.contexts.remove(p.getUniqueId());
        this.repo.audit(p.getUniqueId(), "SENSITIVE_REAUTH", "SUCCESS", c.ipHash(), c.id());
    }

    private boolean recentlyReauthenticated(Player p) {
        return this.recentReauth.getOrDefault(p.getUniqueId(), 0L) > Instant.now().toEpochMilli();
    }

    public String regenerateRecovery(Player p) {
        if (!this.recentlyReauthenticated(p)) {
            return "Re-authentication required: /security reauth <password>";
        }
        SecurityRepository.Profile x = this.repo.profile(p.getUniqueId());
        if (x.totpSecret() == null) {
            return "2FA is not enabled.";
        }
        ArrayList<String> shown = new ArrayList<String>();
        ArrayList<String> hashes = new ArrayList<String>();
        for (int i = 0; i < 10; ++i) {
            String code = this.crypto.randomCode(10);
            shown.add(code);
            hashes.add(this.crypto.hash(code));
        }
        this.repo.replaceRecovery(p.getUniqueId(), hashes);
        this.repo.audit(p.getUniqueId(), "RECOVERY_REGENERATE", "SUCCESS", this.ip(p), null);
        return "New recovery codes (save now): " + String.join((CharSequence)", ", shown);
    }

    public String startEmail(Player p, String email) {
        if (!SmtpMailer.isValidAddress(email)) {
            return "Invalid email address.";
        }
        return this.queueEmail(p, email);
    }

    public String resendEmail(Player p) {
        return this.queueEmail(p, null);
    }

    private String queueEmail(Player p, String requestedEmail) {
        if (!this.mailer.configured()) {
            return "Email verification is unavailable: AuthMe SMTP is not configured.";
        }
        UUID playerId = p.getUniqueId();
        if (!this.emailDeliveries.add(playerId)) {
            return "An email delivery is already in progress.";
        }
        String ipHash = this.ip(p);
        this.plugin.getServer().getAsyncScheduler().runNow(this.plugin, task -> {
            String result;
            try {
                long now = Instant.now().toEpochMilli();
                if (now - this.repo.lastEmailSent(playerId) < this.settings.resendCooldown().toMillis()) {
                    result = "Please wait before requesting another code.";
                } else {
                    String email;
                    SecurityRepository.Profile x = this.repo.profile(playerId);
                    String string = email = requestedEmail == null ? x.pendingEmail() : requestedEmail;
                    if (email == null) {
                        result = "No email verification is pending.";
                    } else {
                        String code = this.crypto.randomCode(8);
                        this.mailer.sendVerification(email, code);
                        this.repo.markEmailSent(playerId, now);
                        this.repo.saveProfile(new SecurityRepository.Profile(x.id(), x.verifiedEmail(), email, this.crypto.hash(code), now + this.settings.emailExpiry().toMillis(), 0, x.totpSecret(), x.pendingTotpSecret(), x.pendingTotpExpires()));
                        WorkflowContext w = new WorkflowContext(playerId, WorkflowContext.Purpose.EMAIL_VERIFICATION, ipHash, now + this.settings.emailExpiry().toMillis());
                        w.transition(WorkflowState.EMAIL_VERIFICATION_PENDING);
                        this.repo.saveWorkflow(w);
                        this.repo.audit(playerId, "EMAIL_VERIFY_REQUEST", "SUCCESS", ipHash, w.id());
                        result = "Verification code sent. Use /email verify <code>.";
                    }
                }
            }
            catch (Exception e) {
                result = e.getMessage() == null ? "Could not send verification email." : e.getMessage();
            }
            finally {
                this.emailDeliveries.remove(playerId);
            }
            String message = result;
            this.plugin.getServer().getGlobalRegionScheduler().run(this.plugin, globalTask -> {
                Player online = Bukkit.getPlayer((UUID)playerId);
                if (online != null) {
                    FoliaScheduler.runForPlayer(this.plugin, online, () -> online.sendMessage("\u00a7e" + message), null);
                }
            });
        });
        return "Sending verification email...";
    }

    public String verifyEmail(Player p, String code) {
        SecurityRepository.Profile x = this.repo.profile(p.getUniqueId());
        if (x.pendingEmail() == null || x.emailExpires() < Instant.now().toEpochMilli()) {
            return "No valid email verification request.";
        }
        if (x.emailAttempts() >= this.settings.emailAttempts()) {
            return "Too many verification attempts; request a new code.";
        }
        if (!this.crypto.hash(code.toUpperCase()).equals(x.emailCodeHash())) {
            this.repo.saveProfile(new SecurityRepository.Profile(x.id(), x.verifiedEmail(), x.pendingEmail(), x.emailCodeHash(), x.emailExpires(), x.emailAttempts() + 1, x.totpSecret(), x.pendingTotpSecret(), x.pendingTotpExpires()));
            return "Invalid verification code.";
        }
        this.repo.saveProfile(new SecurityRepository.Profile(x.id(), x.pendingEmail(), null, null, 0L, 0, x.totpSecret(), x.pendingTotpSecret(), x.pendingTotpExpires()));
        this.authMe.syncVerifiedEmail(p, x.pendingEmail());
        this.repo.audit(p.getUniqueId(), "EMAIL_VERIFIED", "SUCCESS", this.ip(p), null);
        Bukkit.getPluginManager().callEvent((Event)new AuthMeFixEmailVerifiedEvent(p, x.pendingEmail()));
        return "Email verified.";
    }

    public List<SecurityRepository.Session> sessions(Player p) {
        return this.repo.sessions(p.getUniqueId());
    }

    public boolean revoke(Player p, String id) {
        boolean ok = this.repo.revoke(id, p.getUniqueId());
        if (ok) {
            Bukkit.getPluginManager().callEvent((Event)new AuthMeFixSessionRevokedEvent(p, id));
        }
        return ok;
    }

    public String status(Player p) {
        SecurityRepository.Profile x = this.repo.profile(p.getUniqueId());
        return "email=" + (x.verifiedEmail() == null ? "unverified" : x.verifiedEmail()) + ", 2fa=" + (x.totpSecret() != null) + ", sessions=" + this.sessions(p).size();
    }

    private String ip(Player p) {
        InetAddress a = p.getAddress() == null ? null : p.getAddress().getAddress();
        return this.crypto.hash(a == null ? "unknown" : a.getHostAddress());
    }
}

