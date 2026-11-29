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
import java.util.Map;

/**
 * Java Servlet handling RESTful CRUD operations for persisted 3D/AR Scenes.
 * Supports:
 *   GET    /api/scenes           (list all saved scenes)
 *   GET    /api/scenes?id={id}   (retrieve full scene + all scene_objects)
 *   POST   /api/scenes           (create scene with all objects & 9-DOF transforms)
 *   PUT    /api/scenes?id={id}   (update existing scene & replace objects transactionally)
 *   DELETE /api/scenes?id={id}   (cascade-delete scene & scene_objects)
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
            SceneEntity parsed = parseScenePayload(body);
            SceneEntity saved = repository.saveScene(parsed);
            resp.setStatus(HttpServletResponse.SC_CREATED);
            out.write(JsonUtil.sceneToJson(saved));
        } catch (IllegalArgumentException | BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        configureJsonHeaders(resp);
        long id = parsePositiveId(req.getParameter("id"));
        String body = readBody(req);
        try (PrintWriter out = resp.getWriter()) {
            if (id <= 0) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                out.write("{\"error\":\"Query parameter 'id' must be a positive integer\"}");
                return;
            }
            SceneEntity parsed = parseScenePayload(body);
            SceneEntity updated = repository.updateScene(id, parsed);
            if (updated == null) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                out.write("{\"error\":\"Scene not found\"}");
                return;
            }
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write(JsonUtil.sceneToJson(updated));
        } catch (IllegalArgumentException | BackendDatabaseException e) {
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

    @SuppressWarnings("unchecked")
    private SceneEntity parseScenePayload(String json) {
        Map<String, Object> root = JsonUtil.parseObject(json);
        String sceneName = JsonUtil.getString(root, "sceneName", "");
        if (sceneName == null || sceneName.isBlank()) {
            throw new IllegalArgumentException("Field 'sceneName' is required");
        }
        String description = JsonUtil.getString(root, "description", "");
        String platform = JsonUtil.getString(root, "platform", "Web-AR");

        List<PlacedObjectEntity> objects = new ArrayList<>();
        Object rawObjects = root.get("objects");
        if (rawObjects != null) {
            if (!(rawObjects instanceof List<?> list)) {
                throw new IllegalArgumentException("Field 'objects' must be an array");
            }
            for (Object entry : list) {
                if (!(entry instanceof Map<?, ?> rawMap)) {
                    throw new IllegalArgumentException("Each item in 'objects' must be an object");
                }
                Map<String, Object> o = (Map<String, Object>) rawMap;
                String objectType = JsonUtil.getString(o, "objectType", "CUBE");
                String objectName = JsonUtil.getString(o, "objectName", objectType);
                float px = JsonUtil.getFloat(o, "posX", JsonUtil.getFloat(o, "position_x", 0f));
                float py = JsonUtil.getFloat(o, "posY", JsonUtil.getFloat(o, "position_y", 0f));
                float pz = JsonUtil.getFloat(o, "posZ", JsonUtil.getFloat(o, "position_z", 0f));
                float rx = JsonUtil.getFloat(o, "rotX", JsonUtil.getFloat(o, "rotation_x", 0f));
                float ry = JsonUtil.getFloat(o, "rotY", JsonUtil.getFloat(o, "rotation_y", 0f));
                float rz = JsonUtil.getFloat(o, "rotZ", JsonUtil.getFloat(o, "rotation_z", 0f));
                float uniformScale = JsonUtil.getFloat(o, "scale", 1f);
                float sx = JsonUtil.getFloat(o, "scaleX", JsonUtil.getFloat(o, "scale_x", uniformScale));
                float sy = JsonUtil.getFloat(o, "scaleY", JsonUtil.getFloat(o, "scale_y", uniformScale));
                float sz = JsonUtil.getFloat(o, "scaleZ", JsonUtil.getFloat(o, "scale_z", uniformScale));
                String color = JsonUtil.getString(o, "materialColor", JsonUtil.getString(o, "material_color", "#38bdf8"));

                objects.add(new PlacedObjectEntity(
                        0, 0, objectType, objectName,
                        px, py, pz, rx, ry, rz, sx, sy, sz, color
                ));
            }
        }

        long now = System.currentTimeMillis();
        return new SceneEntity(0, sceneName, description, platform, now, now, objects);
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
