/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.api;

import java.util.List;
import java.util.UUID;
import site.cyoria.authmefix.data.SecurityRepository;

public interface SecuritySessionService {
    public List<SecurityRepository.Session> sessions(UUID var1);

    public boolean revoke(UUID var1, String var2);
}

