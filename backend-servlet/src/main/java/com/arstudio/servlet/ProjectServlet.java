package com.arstudio.servlet;

import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.ProjectEntity;
import com.arstudio.backend.db.SceneRepository;
import com.arstudio.backend.db.UserEntity;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.Map;

/**
 * Servlet managing AR-Studio Design Projects (/api/projects):
 * list/search/sort, create, duplicate, update room/thumbnail, and cascade delete.
 */
@WebServlet(name = "ProjectServlet", urlPatterns = {"/api/projects"})
public class ProjectServlet extends HttpServlet {

    private final SceneRepository repository;

    public ProjectServlet() {
        this(DatabaseManager.getInstance());
    }

    public ProjectServlet(SceneRepository repository) {
        this.repository = repository;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        UserEntity caller = ServletSupport.requireAuthenticatedUser(req, resp, repository);
        if (caller == null) return;
        String idParam = req.getParameter("id");
        try (PrintWriter out = resp.getWriter()) {
            if (idParam != null && !idParam.isBlank()) {
                long id = ServletSupport.parsePositiveId(idParam);
                if (id <= 0) {
                    resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    out.write("{\"error\":\"Invalid project id\"}");
                    return;
                }
                ProjectEntity proj = ServletSupport.requireOwnedProject(id, caller, resp, repository);
                if (proj == null) return;
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.projectToJson(proj));
            } else {
                String q = req.getParameter("q");
                String sort = req.getParameter("sort");
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.projectsToJson(repository.listProjectsForUser(caller.getId(), q, sort)));
            }
        } catch (BackendDatabaseException e) {
            System.err.println("[ProjectServlet] GET error: " + e.getMessage());
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Internal database error\"}");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        UserEntity caller = ServletSupport.requireAuthenticatedUser(req, resp, repository);
        if (caller == null) return;
        String action = req.getParameter("action");
        try (PrintWriter out = resp.getWriter()) {
            if ("duplicate".equalsIgnoreCase(action)) {
                long id = ServletSupport.parsePositiveId(req.getParameter("id"));
                if (id <= 0) {
                    resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    out.write("{\"error\":\"Invalid project id for duplication\"}");
                    return;
                }
                if (ServletSupport.requireOwnedProject(id, caller, resp, repository) == null) return;
                ProjectEntity copy = repository.duplicateProject(id);
                resp.setStatus(HttpServletResponse.SC_CREATED);
                out.write(JsonUtil.projectToJson(copy));
                return;
            }
            String body = ServletSupport.readBody(req);
            ProjectEntity saved = repository.saveProject(parseProjectPayload(body, caller.getId()));
            resp.setStatus(HttpServletResponse.SC_CREATED);
            out.write(JsonUtil.projectToJson(saved));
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
            if (ServletSupport.requireOwnedProject(id, caller, resp, repository) == null) return;
            String body = ServletSupport.readBody(req);
            ProjectEntity updated = repository.updateProject(id, parseProjectPayload(body, caller.getId()));
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write(JsonUtil.projectToJson(updated));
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
            if (ServletSupport.requireOwnedProject(id, caller, resp, repository) == null) return;
            repository.deleteProjectById(id);
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write("{\"deleted\":true,\"id\":" + id + "}");
        } catch (BackendDatabaseException e) {
            System.err.println("[ProjectServlet] DELETE error: " + e.getMessage());
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Internal database error\"}");
        }
    }

    private ProjectEntity parseProjectPayload(String json, long ownerUserId) {
        Map<String, Object> root = JsonUtil.parseObject(json);
        String name = JsonUtil.getString(root, "projectName", "");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Field 'projectName' is required");
        }
        String desc = JsonUtil.getString(root, "description", "");
        float rw = JsonUtil.getFloat(root, "roomWidth", 6.0f);
        float rl = JsonUtil.getFloat(root, "roomLength", 5.0f);
        float rh = JsonUtil.getFloat(root, "roomHeight", 3.0f);
        String wc = ServletSupport.validateHexColor(JsonUtil.getString(root, "wallColor", "#1e293b"), "#1e293b");
        String fc = ServletSupport.validateHexColor(JsonUtil.getString(root, "floorColor", "#334155"), "#334155");
        String thumb = JsonUtil.getString(root, "thumbnailData", "");
        if (thumb.length() > 600_000) {
            throw new IllegalArgumentException("Thumbnail exceeds size limit");
        }
        long now = System.currentTimeMillis();
        return new ProjectEntity(0, ownerUserId, name, desc, rw, rl, rh, wc, fc, thumb, now, now);
    }
}
