package com.arstudio.servlet;

import com.arstudio.backend.db.AuthUtil;
import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.ProjectEntity;
import com.arstudio.backend.db.SceneRepository;
import com.arstudio.backend.db.UserEntity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.regex.Pattern;

/**
 * Shared request/response utility helper and authentication/ownership guards for AR Studio Servlets.
 */
public final class ServletSupport {

    public static final int MAX_BODY_BYTES = 5 * 1024 * 1024;
    public static final String SESSION_COOKIE = "AR_SESSION";
    public static final Pattern HEX_COLOR_PATTERN = Pattern.compile("^#[0-9a-fA-F]{6}$");

    private ServletSupport() {}

    public static void configureJsonHeaders(HttpServletResponse resp) {
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Cache-Control", "no-store");
    }

    public static String readBody(HttpServletRequest req) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = req.getReader()) {
            char[] buf = new char[4096];
            int total = 0;
            int read;
            while ((read = reader.read(buf)) != -1) {
                total += read;
                if (total > MAX_BODY_BYTES) {
                    throw new IllegalArgumentException("Request payload exceeds maximum allowed size");
                }
                sb.append(buf, 0, read);
            }
        }
        return sb.toString();
    }

    public static long parsePositiveId(String raw) {
        if (raw == null || raw.isBlank()) return -1;
        try {
            long val = Long.parseLong(raw.trim());
            return val > 0 ? val : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static String validateHexColor(String color, String fallback) {
        String val = (color == null || color.isBlank()) ? fallback : color.trim();
        if (!HEX_COLOR_PATTERN.matcher(val).matches()) {
            throw new IllegalArgumentException("Invalid color hex format (expected #RRGGBB)");
        }
        return val;
    }

    public static String extractSessionToken(HttpServletRequest req) {
        if (req == null) return null;
        String auth = req.getHeader("Authorization");
        if (auth != null && auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String tok = auth.substring(7).trim();
            if (!tok.isEmpty()) return tok;
        }
        String cookieHeader = req.getHeader("Cookie");
        if (cookieHeader != null && !cookieHeader.isBlank()) {
            for (String part : cookieHeader.split(";")) {
                String trimmed = part.trim();
                int eq = trimmed.indexOf('=');
                if (eq > 0 && SESSION_COOKIE.equals(trimmed.substring(0, eq).trim())) {
                    String val = trimmed.substring(eq + 1).trim();
                    if (!val.isEmpty()) return val;
                }
            }
        }
        return null;
    }

    public static UserEntity authenticate(HttpServletRequest req, SceneRepository repo) throws BackendDatabaseException {
        String token = extractSessionToken(req);
        if (token == null || token.isBlank()) return null;
        return repo.findUserBySessionTokenHash(AuthUtil.sha256Hex(token));
    }

    public static UserEntity requireAuthenticatedUser(HttpServletRequest req, HttpServletResponse resp,
                                                      SceneRepository repo) throws IOException {
        try {
            UserEntity user = authenticate(req, repo);
            if (user == null) {
                resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                resp.getWriter().write("{\"error\":\"Authentication required\"}");
                return null;
            }
            return user;
        } catch (BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Authentication store error\"}");
            return null;
        }
    }

    public static ProjectEntity requireOwnedProject(long projectId, UserEntity user, HttpServletResponse resp,
                                                    SceneRepository repo) throws IOException, BackendDatabaseException {
        ProjectEntity proj = repo.findProjectById(projectId);
        if (proj == null) {
            resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
            resp.getWriter().write("{\"error\":\"Project not found\"}");
            return null;
        }
        if (proj.getUserId() != user.getId()) {
            resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
            resp.getWriter().write("{\"error\":\"Access denied: project belongs to another user\"}");
            return null;
        }
        return proj;
    }

    public static void sendForbidden(HttpServletResponse resp, String msg) throws IOException {
        resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
        resp.getWriter().write("{\"error\":\"" + JsonUtil.escape(msg) + "\"}");
    }
}
