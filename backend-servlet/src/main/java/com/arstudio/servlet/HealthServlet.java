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
 * Health and diagnostics Servlet reporting backend service status,
 * active storage engine, saved scene count, and catalog entry count.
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
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Access-Control-Allow-Origin", "*");

        try (PrintWriter out = resp.getWriter()) {
            int count = repository.count();
            int catalogCount = repository.listCatalog().size();
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write("{\"status\":\"healthy\",\"service\":\"ARStudio-Servlet\",\"storageEngine\":\""
                    + JsonUtil.escape(repository.getStorageEngineName())
                    + "\",\"savedScenes\":" + count
                    + ",\"catalogObjects\":" + catalogCount + "}");
        } catch (BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"status\":\"degraded\",\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }
}
