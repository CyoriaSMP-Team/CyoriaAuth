/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import site.cyoria.authmefix.api.AuthenticationWorkflowService;
import site.cyoria.authmefix.api.SecuritySessionService;
import site.cyoria.authmefix.core.Settings;
import site.cyoria.authmefix.data.SecurityRepository;
import site.cyoria.authmefix.flow.WorkflowContext;

public final class OptionalApiServer {
    private final SecuritySessionService sessions;
    private final AuthenticationWorkflowService workflows;
    private final Settings.ApiSettings settings;
    private HttpServer server;

    public OptionalApiServer(SecuritySessionService sessions, AuthenticationWorkflowService workflows, Settings.ApiSettings settings) {
        this.sessions = sessions;
        this.workflows = workflows;
        this.settings = settings;
    }

    public void start() throws IOException {
        if (!this.settings.enabled() || this.settings.bearerToken().isBlank()) {
            return;
        }
        this.server = HttpServer.create(new InetSocketAddress(this.settings.bind(), this.settings.port()), 0);
        this.server.createContext("/v1/accounts", this::handle);
        this.server.createContext("/v1/challenges", this::challenge);
        this.server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        this.server.start();
    }

    private void challenge(HttpExchange x) throws IOException {
        if (!("Bearer " + this.settings.bearerToken()).equals(x.getRequestHeaders().getFirst("Authorization"))) {
            this.send(x, 401, "{\"error\":\"unauthorized\"}");
            return;
        }
        String[] p = x.getRequestURI().getPath().split("/");
        if (p.length < 4) {
            this.send(x, 400, "{\"error\":\"invalid_request\"}");
            return;
        }
        if (x.getRequestMethod().equals("GET")) {
            Optional<WorkflowContext> w = this.workflows.workflow(p[3]);
            this.send(x, w.isPresent() ? 200 : 404, w.map(v -> "{\"id\":\"" + v.id() + "\",\"state\":\"" + String.valueOf((Object)v.state()) + "\",\"expiresAt\":" + v.expiresAt() + "}").orElse("{\"error\":\"not_found\"}"));
            return;
        }
        if (p.length == 5 && x.getRequestMethod().equals("POST")) {
            boolean ok = p[4].equals("approve") ? this.workflows.approveExternal(p[3]) : p[4].equals("deny") && this.workflows.denyExternal(p[3]);
            this.send(x, ok ? 204 : 409, "");
            return;
        }
        this.send(x, 404, "{\"error\":\"not_found\"}");
    }

    public void stop() {
        if (this.server != null) {
            this.server.stop(0);
        }
    }

    private void handle(HttpExchange x) throws IOException {
        if (!("Bearer " + this.settings.bearerToken()).equals(x.getRequestHeaders().getFirst("Authorization"))) {
            this.send(x, 401, "{\"error\":\"unauthorized\"}");
            return;
        }
        String[] p = x.getRequestURI().getPath().split("/");
        try {
            UUID id = UUID.fromString(p[3]);
            if (p.length == 5 && p[4].equals("security-status") && x.getRequestMethod().equals("GET")) {
                this.send(x, 200, "{\"accountId\":\"" + String.valueOf(id) + "\",\"activeSessions\":" + this.sessions.sessions(id).stream().filter(s -> s.revokedAt() == 0L).count() + "}");
                return;
            }
            if (p.length == 5 && p[4].equals("sessions") && x.getRequestMethod().equals("GET")) {
                StringBuilder b = new StringBuilder("[");
                for (SecurityRepository.Session s2 : this.sessions.sessions(id)) {
                    if (b.length() > 1) {
                        b.append(',');
                    }
                    b.append("{\"id\":\"").append(s2.id()).append("\",\"authLevel\":\"").append(s2.authLevel()).append("\",\"expiresAt\":").append(s2.expiresAt()).append(",\"revoked\":").append(s2.revokedAt() > 0L).append('}');
                }
                this.send(x, 200, b.append(']').toString());
                return;
            }
            if (p.length == 6 && p[4].equals("sessions") && x.getRequestMethod().equals("DELETE")) {
                this.send(x, this.sessions.revoke(id, p[5]) ? 204 : 404, "");
                return;
            }
            this.send(x, 404, "{\"error\":\"not_found\"}");
        }
        catch (IllegalArgumentException e) {
            this.send(x, 400, "{\"error\":\"invalid_request\"}");
        }
    }

    private void send(HttpExchange x, int code, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type", "application/json");
        x.sendResponseHeaders(code, b.length);
        try (OutputStream o = x.getResponseBody();){
            o.write(b);
        }
    }
}

