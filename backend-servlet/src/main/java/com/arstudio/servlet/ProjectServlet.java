package com.arstudio.servlet;

import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.ProjectEntity;
import com.arstudio.backend.db.SceneRepository;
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
        String idParam = req.getParameter("id");
        try (PrintWriter out = resp.getWriter()) {
            if (idParam != null && !idParam.isBlank()) {
                long id = ServletSupport.parsePositiveId(idParam);
                if (id <= 0) {
                    resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    out.write("{\"error\":\"Invalid project id\"}");
                    return;
                }
                ProjectEntity proj = repository.findProjectById(id);
                if (proj == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    out.write("{\"error\":\"Project not found\"}");
                    return;
                }
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.projectToJson(proj));
            } else {
                String q = req.getParameter("q");
                String sort = req.getParameter("sort");
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.projectsToJson(repository.listProjects(q, sort)));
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
        String action = req.getParameter("action");
        try (PrintWriter out = resp.getWriter()) {
            if ("duplicate".equalsIgnoreCase(action)) {
                long id = ServletSupport.parsePositiveId(req.getParameter("id"));
                if (id <= 0) {
                    resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    out.write("{\"error\":\"Invalid project id for duplication\"}");
                    return;
                }
                ProjectEntity copy = repository.duplicateProject(id);
                if (copy == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    out.write("{\"error\":\"Project not found\"}");
                    return;
                }
                resp.setStatus(HttpServletResponse.SC_CREATED);
                out.write(JsonUtil.projectToJson(copy));
                return;
            }
            String body = ServletSupport.readBody(req);
            ProjectEntity saved = repository.saveProject(parseProjectPayload(body));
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
        long id = ServletSupport.parsePositiveId(req.getParameter("id"));
        try (PrintWriter out = resp.getWriter()) {
            if (id <= 0) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                out.write("{\"error\":\"Query parameter 'id' must be a positive integer\"}");
                return;
            }
            String body = ServletSupport.readBody(req);
            ProjectEntity updated = repository.updateProject(id, parseProjectPayload(body));
            if (updated == null) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                out.write("{\"error\":\"Project not found\"}");
                return;
            }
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
        long id = ServletSupport.parsePositiveId(req.getParameter("id"));
        try (PrintWriter out = resp.getWriter()) {
            if (id <= 0) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                out.write("{\"error\":\"Query parameter 'id' must be a positive integer\"}");
                return;
            }
            if (!repository.deleteProjectById(id)) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                out.write("{\"error\":\"Project not found\"}");
                return;
            }
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write("{\"deleted\":true,\"id\":" + id + "}");
        } catch (BackendDatabaseException e) {
            System.err.println("[ProjectServlet] DELETE error: " + e.getMessage());
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Internal database error\"}");
        }
    }

    private ProjectEntity parseProjectPayload(String json) {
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
        return new ProjectEntity(0, 1L, name, desc, rw, rl, rh, wc, fc, thumb, now, now);
    }
}
