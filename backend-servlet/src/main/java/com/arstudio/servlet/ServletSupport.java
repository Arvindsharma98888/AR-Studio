package com.arstudio.servlet;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.regex.Pattern;

/**
 * Shared request/response utility helper for AR Studio Servlets.
 */
public final class ServletSupport {

    public static final int MAX_BODY_BYTES = 4 * 1024 * 1024;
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
}
