package com.arstudio.servlet;

import com.arstudio.backend.db.AuthUtil;
import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.SceneRepository;
import com.arstudio.backend.db.UserEntity;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Servlet handling user registration, login (rate-limited), session verification, and logout (/api/auth).
 */
@WebServlet(name = "AuthServlet", urlPatterns = {"/api/auth"})
public class AuthServlet extends HttpServlet {

    private static final long SESSION_TTL_MS = 7L * 24 * 60 * 60 * 1000;
    private static final int MAX_FAILED_ATTEMPTS = 10;
    private static final long RATE_WINDOW_MS = 60_000L;
    private final SceneRepository repository;
    private final Map<String, long[]> failedLoginAttempts = new ConcurrentHashMap<>();

    public AuthServlet() {
        this(DatabaseManager.getInstance());
    }

    public AuthServlet(SceneRepository repository) {
        this.repository = repository;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        try (PrintWriter out = resp.getWriter()) {
            UserEntity user = ServletSupport.authenticate(req, repository);
            if (user == null) {
                boolean passive = "1".equals(req.getParameter("passive"));
                resp.setStatus(passive ? HttpServletResponse.SC_OK : HttpServletResponse.SC_UNAUTHORIZED);
                out.write("{\"authenticated\":false,\"error\":\"Authentication required\"}");
                return;
            }
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write("{\"authenticated\":true,\"user\":" + JsonUtil.userToJson(user) + "}");
        } catch (BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Internal auth error\"}");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        String action = req.getParameter("action");
        if (action == null || action.isBlank()) action = "login";

        try (PrintWriter out = resp.getWriter()) {
            if ("logout".equalsIgnoreCase(action)) {
                String token = ServletSupport.extractSessionToken(req);
                if (token != null) {
                    repository.deleteSession(AuthUtil.sha256Hex(token));
                }
                resp.addHeader("Set-Cookie", ServletSupport.SESSION_COOKIE + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0");
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write("{\"authenticated\":false,\"loggedOut\":true}");
                return;
            }

            String body = ServletSupport.readBody(req);
            Map<String, Object> root = JsonUtil.parseObject(body);
            String username = JsonUtil.getString(root, "username", "").trim();
            String password = JsonUtil.getString(root, "password", "");

            if ("register".equalsIgnoreCase(action)) {
                String displayName = JsonUtil.getString(root, "displayName", username).trim();
                String hash = AuthUtil.hashPassword(password);
                UserEntity existing = repository.findUserByUsername(username);
                if (existing != null) {
                    resp.setStatus(HttpServletResponse.SC_CONFLICT);
                    out.write("{\"error\":\"Username already exists\"}");
                    return;
                }
                UserEntity created = repository.registerUser(username, displayName, hash);
                String rawToken = issueSessionCookie(created.getId(), req, resp);
                resp.setStatus(HttpServletResponse.SC_CREATED);
                out.write("{\"authenticated\":true,\"token\":\"" + JsonUtil.escape(rawToken) + "\",\"user\":" + JsonUtil.userToJson(created) + "}");
                return;
            }

            // login (rate-limited per username per 60s window)
            String rateKey = username.toLowerCase(Locale.ROOT);
            if (isRateLimited(rateKey)) {
                resp.setStatus(429);
                out.write("{\"error\":\"Too many failed login attempts. Please retry after 60 seconds.\"}");
                return;
            }
            UserEntity user = repository.findUserByUsername(username);
            if (user == null || !AuthUtil.verifyPassword(password, user.getPasswordHash())) {
                recordFailedAttempt(rateKey);
                resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                out.write("{\"error\":\"Invalid username or password\"}");
                return;
            }
            failedLoginAttempts.remove(rateKey);
            String rawToken = issueSessionCookie(user.getId(), req, resp);
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write("{\"authenticated\":true,\"token\":\"" + JsonUtil.escape(rawToken) + "\",\"user\":" + JsonUtil.userToJson(user) + "}");
        } catch (IllegalArgumentException | BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private boolean isRateLimited(String key) {
        long[] entry = failedLoginAttempts.get(key);
        if (entry == null) return false;
        if (System.currentTimeMillis() - entry[1] > RATE_WINDOW_MS) {
            failedLoginAttempts.remove(key);
            return false;
        }
        return entry[0] >= MAX_FAILED_ATTEMPTS;
    }

    private void recordFailedAttempt(String key) {
        long now = System.currentTimeMillis();
        failedLoginAttempts.compute(key, (k, existing) -> {
            if (existing == null || now - existing[1] > RATE_WINDOW_MS) {
                return new long[]{1L, now};
            }
            existing[0]++;
            return existing;
        });
    }

    private String issueSessionCookie(long userId, HttpServletRequest req, HttpServletResponse resp) throws BackendDatabaseException {
        String rawToken = AuthUtil.generateSessionToken();
        long expiresAt = System.currentTimeMillis() + SESSION_TTL_MS;
        repository.createSession(AuthUtil.sha256Hex(rawToken), userId, expiresAt);
        boolean isHttps = "https".equalsIgnoreCase(req.getHeader("X-Forwarded-Proto"));
        String secureFlag = isHttps ? "; Secure" : "";
        resp.addHeader("Set-Cookie",
                ServletSupport.SESSION_COOKIE + "=" + rawToken + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=604800" + secureFlag);
        return rawToken;
    }
}
