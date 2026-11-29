package com.arstudio.servlet;

import com.arstudio.model.geometry.ARGeometry;
import com.arstudio.model.geometry.CompoundGeometry;
import com.arstudio.model.geometry.PrimitiveGeometry;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Servlet exposing the 6 procedural 3D AR models and their polymorphic
 * OOP geometry specifications (PrimitiveGeometry vs CompoundGeometry).
 */
@WebServlet(name = "ObjectCatalogServlet", urlPatterns = {"/api/objects"})
public class ObjectCatalogServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Access-Control-Allow-Origin", "*");

        Map<String, ARGeometry> catalog = buildCatalog();
        StringBuilder sb = new StringBuilder();
        sb.append("{\"count\":").append(catalog.size()).append(",\"objects\":[");
        int idx = 0;
        for (Map.Entry<String, ARGeometry> entry : catalog.entrySet()) {
            if (idx++ > 0) sb.append(',');
            ARGeometry g = entry.getValue();
            sb.append('{')
              .append("\"type\":\"").append(entry.getKey()).append("\",")
              .append("\"name\":\"").append(JsonUtil.escape(g.getGeometryName())).append("\",")
              .append("\"triangles\":").append(g.getTriangleCount()).append(',')
              .append("\"compound\":").append(g.isCompoundModel()).append(',')
              .append(String.format(Locale.US, "\"boundingVolumeM3\":%.5f", g.getPhysicalBoundingVolume()))
              .append('}');
        }
        sb.append("]}");

        resp.setStatus(HttpServletResponse.SC_OK);
        try (PrintWriter out = resp.getWriter()) {
            out.write(sb.toString());
        }
    }

    public static Map<String, ARGeometry> buildCatalog() {
        Map<String, ARGeometry> map = new LinkedHashMap<>();
        map.put("CUBE", new PrimitiveGeometry("3D Cube", 12, 0.16f));
        map.put("SPHERE", new PrimitiveGeometry("3D Sphere", 512, 0.20f));
        map.put("CYLINDER", new PrimitiveGeometry("3D Cylinder", 128, 0.18f));

        CompoundGeometry chair = new CompoundGeometry("Modern Chair", 280);
        chair.addSubComponent(new PrimitiveGeometry("Seat", 12, 0.12f));
        chair.addSubComponent(new PrimitiveGeometry("Backrest", 12, 0.11f));
        for (int i = 0; i < 4; i++) {
            chair.addSubComponent(new PrimitiveGeometry("Leg", 32, 0.05f));
        }
        map.put("CHAIR", chair);

        CompoundGeometry table = new CompoundGeometry("Study Table", 320);
        table.addSubComponent(new PrimitiveGeometry("Desktop", 12, 0.18f));
        for (int i = 0; i < 4; i++) {
            table.addSubComponent(new PrimitiveGeometry("Post", 32, 0.06f));
        }
        map.put("TABLE", table);

        CompoundGeometry plant = new CompoundGeometry("Potted Plant", 680);
        plant.addSubComponent(new PrimitiveGeometry("Pot", 64, 0.14f));
        plant.addSubComponent(new PrimitiveGeometry("Soil", 32, 0.08f));
        plant.addSubComponent(new PrimitiveGeometry("Stem", 32, 0.05f));
        plant.addSubComponent(new PrimitiveGeometry("Canopy", 512, 0.18f));
        map.put("PLANT", plant);

        return map;
    }
}
