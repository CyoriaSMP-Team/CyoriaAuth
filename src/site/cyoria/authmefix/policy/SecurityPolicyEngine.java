/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.entity.Player
 */
package site.cyoria.authmefix.policy;

import org.bukkit.entity.Player;
import site.cyoria.authmefix.core.Settings;
import site.cyoria.authmefix.data.SecurityRepository;
import site.cyoria.authmefix.flow.WorkflowContext;
import site.cyoria.authmefix.policy.PolicyDecision;

public final class SecurityPolicyEngine {
    private final Settings settings;

    public SecurityPolicyEngine(Settings settings) {
        this.settings = settings;
    }

    public PolicyDecision evaluateLogin(Player player, SecurityRepository.Profile profile, WorkflowContext context) {
        Settings.MfaMode mode = this.modeFor(player);
        if (mode == Settings.MfaMode.REQUIRED_ENROLLMENT && profile.totpSecret() == null) {
            return PolicyDecision.REQUIRE_ENROLLMENT;
        }
        if (!this.settings.mfaEnabled() || profile.totpSecret() == null || mode == Settings.MfaMode.OFF || mode == Settings.MfaMode.OPTIONAL) {
            return PolicyDecision.ALLOW_PASSWORD;
        }
        boolean risk = context.failedPasswords() >= this.settings.failedThreshold() || context.riskFlags().contains("IP_CHANGED") || context.riskFlags().contains("SESSION_EXPIRED");
        return mode == Settings.MfaMode.STRICT || mode == Settings.MfaMode.RISK_BASED && risk ? PolicyDecision.REQUIRE_TOTP : PolicyDecision.ALLOW_PASSWORD;
    }

    public PolicyDecision evaluateSession(boolean valid, boolean ipChanged) {
        return valid && (!this.settings.invalidateIp() || !ipChanged) ? PolicyDecision.ALLOW_SESSION : PolicyDecision.REQUIRE_PASSWORD;
    }

    private Settings.MfaMode modeFor(Player player) {
        if (player.hasPermission("authmefix.policy.strict")) {
            return Settings.MfaMode.STRICT;
        }
        if (player.hasPermission("authmefix.policy.staff")) {
            return Settings.MfaMode.RISK_BASED;
        }
        return this.settings.defaultMode();
    }
}

