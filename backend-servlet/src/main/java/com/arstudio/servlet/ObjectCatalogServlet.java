package com.arstudio.servlet;

import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.CatalogObjectEntity;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.SceneRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;
import java.util.Locale;

/**
 * Servlet exposing the database-backed object catalog with category and search filtering.
 */
@WebServlet(name = "ObjectCatalogServlet", urlPatterns = {"/api/objects"})
public class ObjectCatalogServlet extends HttpServlet {

    private final SceneRepository repository;

    public ObjectCatalogServlet() {
        this(DatabaseManager.getInstance());
    }

    public ObjectCatalogServlet(SceneRepository repository) {
        this.repository = repository;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        ServletSupport.configureJsonHeaders(resp);
        String cat = req.getParameter("category");
        String q = req.getParameter("q");

        try (PrintWriter out = resp.getWriter()) {
            List<CatalogObjectEntity> all = repository.listCatalog();
            List<CatalogObjectEntity> filtered = all.stream().filter(c -> {
                boolean catOk = cat == null || cat.isBlank() || "all".equalsIgnoreCase(cat)
                        || c.getCategory().equalsIgnoreCase(cat.trim());
                boolean qOk = q == null || q.isBlank()
                        || c.getObjectName().toLowerCase(Locale.ROOT).contains(q.trim().toLowerCase(Locale.ROOT))
                        || c.getObjectType().toLowerCase(Locale.ROOT).contains(q.trim().toLowerCase(Locale.ROOT));
                return catOk && qOk;
            }).toList();

            resp.setStatus(HttpServletResponse.SC_OK);
            out.write(JsonUtil.catalogToJson(filtered));
        } catch (BackendDatabaseException e) {
            System.err.println("[ObjectCatalogServlet] GET error: " + e.getMessage());
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Internal catalog error\"}");
        }
    }
}
