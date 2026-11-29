package com.arstudio.servlet;

import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.PlacedObjectEntity;
import com.arstudio.backend.db.SceneEntity;
import com.arstudio.backend.db.SceneRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Java Servlet handling RESTful CRUD operations for persisted AR Scenes.
 * Supports GET (list or fetch by id), POST (create scene with placed objects),
 * and DELETE (remove scene by id).
 */
@WebServlet(name = "SceneServlet", urlPatterns = {"/api/scenes"})
public class SceneServlet extends HttpServlet {

    private final SceneRepository repository;

    public SceneServlet() {
        this(DatabaseManager.getInstance());
    }

    public SceneServlet(SceneRepository repository) {
        this.repository = repository;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        configureJsonHeaders(resp);
        String idParam = req.getParameter("id");
        try (PrintWriter out = resp.getWriter()) {
            if (idParam != null && !idParam.isBlank()) {
                long id = parsePositiveId(idParam);
                if (id <= 0) {
                    resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    out.write("{\"error\":\"Invalid scene id\"}");
                    return;
                }
                SceneEntity scene = repository.findById(id);
                if (scene == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    out.write("{\"error\":\"Scene not found\"}");
                    return;
                }
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.sceneToJson(scene));
            } else {
                List<SceneEntity> all = repository.findAll();
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.scenesToJson(all));
            }
        } catch (BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        configureJsonHeaders(resp);
        String body = readBody(req);
        try (PrintWriter out = resp.getWriter()) {
            String sceneName = JsonUtil.extractStringField(body, "sceneName");
            if (sceneName == null || sceneName.isBlank()) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                out.write("{\"error\":\"Field 'sceneName' is required\"}");
                return;
            }
            String platform = JsonUtil.extractStringField(body, "platform");
            List<PlacedObjectEntity> objects = parsePlacedObjects(body);
            SceneEntity saved = repository.saveScene(new SceneEntity(0, sceneName, platform, System.currentTimeMillis(), objects));
            resp.setStatus(HttpServletResponse.SC_CREATED);
            out.write(JsonUtil.sceneToJson(saved));
        } catch (BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        configureJsonHeaders(resp);
        String idParam = req.getParameter("id");
        try (PrintWriter out = resp.getWriter()) {
            long id = parsePositiveId(idParam);
            if (id <= 0) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                out.write("{\"error\":\"Query parameter 'id' must be a positive integer\"}");
                return;
            }
            boolean deleted = repository.deleteById(id);
            if (!deleted) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                out.write("{\"error\":\"Scene not found\"}");
                return;
            }
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write("{\"deleted\":true,\"id\":" + id + "}");
        } catch (BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    private List<PlacedObjectEntity> parsePlacedObjects(String json) {
        List<PlacedObjectEntity> list = new ArrayList<>();
        if (json == null) return list;
        int start = json.indexOf("\"objects\"");
        if (start < 0) return list;
        int arrStart = json.indexOf('[', start);
        int arrEnd = json.indexOf(']', arrStart);
        if (arrStart < 0 || arrEnd < 0) return list;

        String arrayChunk = json.substring(arrStart + 1, arrEnd);
        Matcher objMatcher = Pattern.compile("\\{([^}]*)\\}").matcher(arrayChunk);
        while (objMatcher.find()) {
            String item = objMatcher.group(0);
            String type = JsonUtil.extractStringField(item, "objectType");
            if (type == null || type.isBlank()) {
                type = "CUBE";
            }
            float px = JsonUtil.extractFloatField(item, "posX", 0f);
            float py = JsonUtil.extractFloatField(item, "posY", 0f);
            float pz = JsonUtil.extractFloatField(item, "posZ", 0f);
            float ry = JsonUtil.extractFloatField(item, "rotY", 0f);
            float sc = JsonUtil.extractFloatField(item, "scale", 1f);
            list.add(new PlacedObjectEntity(0, 0, type.toUpperCase(), px, py, pz, ry, sc));
        }
        return list;
    }

    private long parsePositiveId(String raw) {
        if (raw == null || raw.isBlank()) return -1;
        try {
            long val = Long.parseLong(raw.trim());
            return val > 0 ? val : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String readBody(HttpServletRequest req) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = req.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private void configureJsonHeaders(HttpServletResponse resp) {
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Access-Control-Allow-Origin", "*");
    }
}
