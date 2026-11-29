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

/**
 * Servlet exposing the database-backed 7-item 3D object catalog (Cube, Sphere,
 * Cylinder, Cone, Chair, Table, Plant) with OOP geometry specs.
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
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Access-Control-Allow-Origin", "*");

        try (PrintWriter out = resp.getWriter()) {
            List<CatalogObjectEntity> catalog = repository.listCatalog();
            resp.setStatus(HttpServletResponse.SC_OK);
            out.write(JsonUtil.catalogToJson(catalog));
        } catch (BackendDatabaseException e) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"" + JsonUtil.escape(e.getMessage()) + "\"}");
        }
    }
}
