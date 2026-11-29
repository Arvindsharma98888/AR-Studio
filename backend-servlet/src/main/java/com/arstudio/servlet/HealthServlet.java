package com.arstudio.servlet;

import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.SceneRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;

/**
 * Health and diagnostics Servlet reporting service status, storage engine, schema version, and entity counts.
 */
@WebServlet(name = "HealthServlet", urlPatterns = {"/api/health"})
public class HealthServlet extends HttpServlet {

    private final SceneRepository repository;

    public HealthServlet() {
        this(DatabaseManager.getInstance());
    }

    public HealthServlet(SceneRepository repository) {
        this.repository = repository;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        try (PrintWriter out = resp.getWriter()) {
            int scenes = repository.count();
            int projects = repository.countProjects();
            int catalogCount = repository.listCatalog().size();
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write("{\"status\":\"healthy\",\"service\":\"ARStudio-Servlet\",\"storageEngine\":\""
                    + JsonUtil.escape(repository.getStorageEngineName())
                    + "\",\"schemaVersion\":" + repository.getSchemaVersion()
                    + ",\"savedProjects\":" + projects
                    + ",\"savedScenes\":" + scenes
                    + ",\"catalogObjects\":" + catalogCount + "}");
        } catch (BackendDatabaseException e) {
            System.err.println("[HealthServlet] error: " + e.getMessage());
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"status\":\"degraded\"}");
        }
    }
}
