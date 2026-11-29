package com.arstudio.servlet;

import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.PlacedObjectEntity;
import com.arstudio.backend.db.ProjectEntity;
import com.arstudio.backend.db.SceneEntity;
import com.arstudio.backend.db.SceneRepository;
import com.arstudio.backend.db.UserEntity;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Java Servlet handling RESTful CRUD operations for persisted 3D/AR Scenes.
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
        ServletSupport.configureJsonHeaders(resp);
        UserEntity caller = ServletSupport.requireAuthenticatedUser(req, resp, repository);
        if (caller == null) return;
        String idParam = req.getParameter("id");
        String projParam = req.getParameter("projectId");
        try (PrintWriter out = resp.getWriter()) {
            if (idParam != null && !idParam.isBlank()) {
                long id = ServletSupport.parsePositiveId(idParam);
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
                if (ServletSupport.requireOwnedProject(scene.getProjectId(), caller, resp, repository) == null) return;
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.sceneToJson(scene));
            } else if (projParam != null && !projParam.isBlank()) {
                long pid = ServletSupport.parsePositiveId(projParam);
                if (pid <= 0) {
                    resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    out.write("{\"error\":\"Invalid projectId\"}");
                    return;
                }
                if (ServletSupport.requireOwnedProject(pid, caller, resp, repository) == null) return;
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.scenesToJson(repository.findByProjectId(pid)));
            } else {
                List<SceneEntity> owned = new ArrayList<>();
                for (ProjectEntity p : repository.listProjectsForUser(caller.getId(), "", "updated")) {
                    owned.addAll(repository.findByProjectId(p.getId()));
                }
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.scenesToJson(owned));
            }
        } catch (BackendDatabaseException e) {
            System.err.println("[SceneServlet] GET error: " + e.getMessage());
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Internal database error\"}");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        UserEntity caller = ServletSupport.requireAuthenticatedUser(req, resp, repository);
        if (caller == null) return;
        try (PrintWriter out = resp.getWriter()) {
            String body = ServletSupport.readBody(req);
            SceneEntity parsed = parseScenePayload(body, caller);
            if (ServletSupport.requireOwnedProject(parsed.getProjectId(), caller, resp, repository) == null) return;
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
        ServletSupport.configureJsonHeaders(resp);
        UserEntity caller = ServletSupport.requireAuthenticatedUser(req, resp, repository);
        if (caller == null) return;
        long id = ServletSupport.parsePositiveId(req.getParameter("id"));
        try (PrintWriter out = resp.getWriter()) {
            if (id <= 0) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                out.write("{\"error\":\"Query parameter 'id' must be a positive integer\"}");
                return;
            }
            SceneEntity existing = repository.findById(id);
            if (existing == null) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                out.write("{\"error\":\"Scene not found\"}");
                return;
            }
            if (ServletSupport.requireOwnedProject(existing.getProjectId(), caller, resp, repository) == null) return;
            String body = ServletSupport.readBody(req);
            SceneEntity parsed = parseScenePayload(body, caller);
            if (ServletSupport.requireOwnedProject(parsed.getProjectId(), caller, resp, repository) == null) return;
            SceneEntity updated = repository.updateScene(id, parsed);
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write(JsonUtil.sceneToJson(updated));
        } catch (IllegalArgumentException | BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        UserEntity caller = ServletSupport.requireAuthenticatedUser(req, resp, repository);
        if (caller == null) return;
        long id = ServletSupport.parsePositiveId(req.getParameter("id"));
        try (PrintWriter out = resp.getWriter()) {
            if (id <= 0) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                out.write("{\"error\":\"Query parameter 'id' must be a positive integer\"}");
                return;
            }
            SceneEntity existing = repository.findById(id);
            if (existing == null) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                out.write("{\"error\":\"Scene not found\"}");
                return;
            }
            if (ServletSupport.requireOwnedProject(existing.getProjectId(), caller, resp, repository) == null) return;
            repository.deleteById(id);
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write("{\"deleted\":true,\"id\":" + id + "}");
        } catch (BackendDatabaseException e) {
            System.err.println("[SceneServlet] DELETE error: " + e.getMessage());
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Internal database error\"}");
        }
    }

    @SuppressWarnings("unchecked")
    private SceneEntity parseScenePayload(String json, UserEntity caller) throws BackendDatabaseException {
        Map<String, Object> root = JsonUtil.parseObject(json);
        String sceneName = JsonUtil.getString(root, "sceneName", "");
        if (sceneName == null || sceneName.isBlank()) {
            throw new IllegalArgumentException("Field 'sceneName' is required");
        }
        long projectId = JsonUtil.getLong(root, "projectId", 0L);
        if (projectId <= 0) {
            List<ProjectEntity> userProjects = repository.listProjectsForUser(caller.getId(), "", "updated");
            if (!userProjects.isEmpty()) {
                projectId = userProjects.get(0).getId();
            } else {
                long now = System.currentTimeMillis();
                ProjectEntity created = repository.saveProject(new ProjectEntity(
                        0, caller.getId(), caller.getDisplayName() + " Project", "",
                        6.0f, 5.0f, 3.0f, "#1e293b", "#334155", "", now, now));
                projectId = created.getId();
            }
        }
        String description = JsonUtil.getString(root, "description", "");
        String platform = JsonUtil.getString(root, "platform", "Web-AR");
        String roomConfigJson = JsonUtil.getString(root, "roomConfigJson", "{}");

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
                String color = ServletSupport.validateHexColor(
                        JsonUtil.getString(o, "materialColor", JsonUtil.getString(o, "material_color", "#38bdf8")),
                        "#38bdf8"
                );
                float roughness = JsonUtil.getFloat(o, "roughness", 0.35f);
                float metalness = JsonUtil.getFloat(o, "metalness", 0.12f);
                float opacity = JsonUtil.getFloat(o, "opacity", 1.0f);
                String preset = JsonUtil.getString(o, "materialPreset", "custom");
                String parentUid = JsonUtil.getString(o, "parentUid", "");
                long assetId = JsonUtil.getLong(o, "assetId", 0L);

                objects.add(new PlacedObjectEntity(
                        0, 0, objectType, objectName,
                        px, py, pz, rx, ry, rz, sx, sy, sz, color,
                        roughness, metalness, opacity, preset, parentUid, assetId
                ));
            }
        }

        long now = System.currentTimeMillis();
        return new SceneEntity(0, projectId, sceneName, description, platform, roomConfigJson, now, now, objects);
    }
}
