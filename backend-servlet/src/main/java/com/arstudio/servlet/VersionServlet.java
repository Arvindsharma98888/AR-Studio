package com.arstudio.servlet;

import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.ProjectEntity;
import com.arstudio.backend.db.ProjectVersionEntity;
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
 * Servlet managing project version history snapshots (/api/versions).
 */
@WebServlet(name = "VersionServlet", urlPatterns = {"/api/versions"})
public class VersionServlet extends HttpServlet {

    private final SceneRepository repository;

    public VersionServlet() {
        this(DatabaseManager.getInstance());
    }

    public VersionServlet(SceneRepository repository) {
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
                    out.write("{\"error\":\"Invalid version id\"}");
                    return;
                }
                ProjectVersionEntity v = repository.findVersionById(id);
                if (v == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    out.write("{\"error\":\"Version not found\"}");
                    return;
                }
                if (ServletSupport.requireOwnedProject(v.getProjectId(), caller, resp, repository) == null) return;
                resp.setStatus(HttpServletResponse.SC_OK);
                out.write(JsonUtil.versionToJson(v));
            } else {
                long pid = (projParam != null && !projParam.isBlank()) ? ServletSupport.parsePositiveId(projParam) : 0L;
                if (pid > 0) {
                    if (ServletSupport.requireOwnedProject(pid, caller, resp, repository) == null) return;
                    resp.setStatus(HttpServletResponse.SC_OK);
                    out.write(JsonUtil.versionsToJson(repository.listVersions(pid)));
                } else {
                    java.util.List<ProjectVersionEntity> owned = new java.util.ArrayList<>();
                    for (ProjectEntity p : repository.listProjectsForUser(caller.getId(), "", "updated")) {
                        owned.addAll(repository.listVersions(p.getId()));
                    }
                    resp.setStatus(HttpServletResponse.SC_OK);
                    out.write(JsonUtil.versionsToJson(owned));
                }
            }
        } catch (BackendDatabaseException e) {
            System.err.println("[VersionServlet] GET error: " + e.getMessage());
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
            Map<String, Object> root = JsonUtil.parseObject(body);
            long projectId = JsonUtil.getLong(root, "projectId", 1L);
            if (ServletSupport.requireOwnedProject(projectId, caller, resp, repository) == null) return;
            String label = JsonUtil.getString(root, "label", "Saved Snapshot");
            String snapshotJson = JsonUtil.getString(root, "snapshotJson", "");
            if (snapshotJson.isBlank()) {
                throw new IllegalArgumentException("Field 'snapshotJson' is required");
            }
            ProjectVersionEntity saved = repository.saveVersion(projectId, label, snapshotJson);
            resp.setStatus(HttpServletResponse.SC_CREATED);
            out.write(JsonUtil.versionToJson(saved));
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
                out.write("{\"error\":\"Invalid version id\"}");
                return;
            }
            ProjectVersionEntity v = repository.findVersionById(id);
            if (v == null) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                out.write("{\"error\":\"Version not found\"}");
                return;
            }
            if (ServletSupport.requireOwnedProject(v.getProjectId(), caller, resp, repository) == null) return;
            repository.deleteVersionById(id);
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write("{\"deleted\":true,\"id\":" + id + "}");
        } catch (BackendDatabaseException e) {
            System.err.println("[VersionServlet] DELETE error: " + e.getMessage());
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Internal database error\"}");
        }
    }
}
