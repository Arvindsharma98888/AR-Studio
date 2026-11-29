package com.arstudio.servlet;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lightweight standalone Servlet runner using JDK's built-in HttpServer so reviewers
 * can run and test AR Studio Servlets (GET, POST, PUT, DELETE) and ES module assets immediately.
 */
public class EmbeddedServletServer {

    private final HttpServer server;
    private final ExecutorService executor;
    private final Path webAppRoot;

    public EmbeddedServletServer(int port, Path webAppRoot) throws IOException {
        this.webAppRoot = webAppRoot;
        this.executor = Executors.newFixedThreadPool(4);
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.setExecutor(this.executor);

        Map<String, HttpServlet> servletRoutes = new HashMap<>();
        servletRoutes.put("/api/auth", new AuthServlet());
        servletRoutes.put("/api/scenes", new SceneServlet());
        servletRoutes.put("/api/objects", new ObjectCatalogServlet());
        servletRoutes.put("/api/health", new HealthServlet());
        servletRoutes.put("/api/projects", new ProjectServlet());
        servletRoutes.put("/api/versions", new VersionServlet());
        servletRoutes.put("/api/assets", new AssetServlet());

        for (Map.Entry<String, HttpServlet> entry : servletRoutes.entrySet()) {
            server.createContext(entry.getKey(), exchange -> dispatchToServlet(exchange, entry.getValue()));
        }

        server.createContext("/", this::serveStaticWebApp);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
        executor.shutdownNow();
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    private void dispatchToServlet(HttpExchange exchange, HttpServlet servlet) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            String origin = exchange.getRequestHeaders().getFirst("Origin");
            if (isAllowedOrigin(origin)) {
                exchange.getResponseHeaders().add("Access-Control-Allow-Origin", origin);
            }
            exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
            exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type, Authorization");
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        Map<String, String> queryParams = parseQueryParams(exchange.getRequestURI().getRawQuery());
        ByteArrayOutputStream responseBuffer = new ByteArrayOutputStream();
        PrintWriter writer = new PrintWriter(new OutputStreamWriter(responseBuffer, StandardCharsets.UTF_8), true);
        final int[] statusHolder = {HttpServletResponse.SC_OK};
        final Map<String, List<String>> headers = new HashMap<>();

        HttpServletRequest req = new HttpServletRequest() {
            @Override
            public String getMethod() {
                return exchange.getRequestMethod();
            }

            @Override
            public String getRequestURI() {
                return exchange.getRequestURI().getPath();
            }

            @Override
            public String getParameter(String name) {
                return queryParams.get(name);
            }

            @Override
            public BufferedReader getReader() {
                return new BufferedReader(new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8));
            }

            @Override
            public String getHeader(String name) {
                return exchange.getRequestHeaders().getFirst(name);
            }
        };

        HttpServletResponse resp = new HttpServletResponse() {
            @Override
            public void setStatus(int sc) {
                statusHolder[0] = sc;
            }

            @Override
            public void setContentType(String type) {
                headers.put("Content-Type", new ArrayList<>(List.of(type)));
            }

            @Override
            public void setCharacterEncoding(String charset) {
                // Included in Content-Type UTF-8 output
            }

            @Override
            public void setHeader(String name, String value) {
                headers.put(name, new ArrayList<>(List.of(value)));
            }

            @Override
            public void addHeader(String name, String value) {
                headers.computeIfAbsent(name, k -> new ArrayList<>()).add(value);
            }

            @Override
            public PrintWriter getWriter() {
                return writer;
            }
        };

        try {
            servlet.service(req, resp);
        } catch (ServletException e) {
            statusHolder[0] = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
            writer.write("{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        } finally {
            writer.flush();
        }

        for (Map.Entry<String, List<String>> h : headers.entrySet()) {
            for (String val : h.getValue()) {
                exchange.getResponseHeaders().add(h.getKey(), val);
            }
        }
        byte[] bytes = responseBuffer.toByteArray();
        exchange.sendResponseHeaders(statusHolder[0], bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void serveStaticWebApp(HttpExchange exchange) throws IOException {
        String reqPath = exchange.getRequestURI().getPath();
        if ("/".equals(reqPath) || reqPath.isEmpty()) {
            reqPath = "/index.html";
        }
        Path target = webAppRoot.resolve(reqPath.substring(1)).normalize();
        if (!target.startsWith(webAppRoot) || !Files.exists(target) || Files.isDirectory(target)) {
            byte[] notFound = "404 Not Found".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(404, notFound.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(notFound);
            }
            return;
        }
        byte[] content = Files.readAllBytes(target);
        exchange.getResponseHeaders().set("Content-Type", resolveMimeType(target));
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(content);
        }
    }

    private String resolveMimeType(Path file) {
        String name = file.getFileName().toString().toLowerCase();
        if (name.endsWith(".html")) return "text/html; charset=UTF-8";
        if (name.endsWith(".js") || name.endsWith(".mjs")) return "text/javascript; charset=UTF-8";
        if (name.endsWith(".css")) return "text/css; charset=UTF-8";
        if (name.endsWith(".json") || name.endsWith(".gltf")) return "application/json; charset=UTF-8";
        if (name.endsWith(".glb")) return "model/gltf-binary";
        if (name.endsWith(".bin")) return "application/octet-stream";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    private boolean isAllowedOrigin(String origin) {
        if (origin == null || origin.isBlank()) return false;
        return origin.startsWith("http://localhost")
                || origin.startsWith("https://localhost")
                || origin.startsWith("http://127.0.0.1")
                || origin.startsWith("https://127.0.0.1");
    }

    private Map<String, String> parseQueryParams(String rawQuery) {
        Map<String, String> map = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) return map;
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String key = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                String val = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                map.put(key, val);
            }
        }
        return map;
    }

    public static void main(String[] args) throws IOException {
        int port = 8080;
        Path webRoot = Path.of("src/main/webapp");
        if (!Files.exists(webRoot)) {
            webRoot = Path.of("backend-servlet/src/main/webapp");
        }
        EmbeddedServletServer server = new EmbeddedServletServer(port, webRoot.toAbsolutePath());
        server.start();
        System.out.println("AR Studio Servlet Server running at http://localhost:" + port);
        System.out.println("Endpoints: /api/health | /api/objects | /api/scenes (GET, POST, PUT, DELETE)");
    }
}
