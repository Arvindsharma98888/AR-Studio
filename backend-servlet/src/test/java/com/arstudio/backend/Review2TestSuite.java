package com.arstudio.backend;

import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.PlacedObjectEntity;
import com.arstudio.backend.db.SceneEntity;
import com.arstudio.exception.ARCustomException;
import com.arstudio.exception.DatabaseOperationException;
import com.arstudio.exception.SurfaceNotDetectedException;
import com.arstudio.model.geometry.CompoundGeometry;
import com.arstudio.model.geometry.PrimitiveGeometry;
import com.arstudio.servlet.EmbeddedServletServer;
import com.arstudio.servlet.HealthServlet;
import com.arstudio.servlet.ObjectCatalogServlet;
import com.arstudio.servlet.SceneServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Automated Verification & Unit Test Suite for AR Studio Review 2.
 * Covers Database Connectivity, Servlet CRUD (GET/POST/DELETE),
 * OOP Geometry Polymorphism, Exception Hierarchy, and Live HTTP Server Execution.
 */
public class Review2TestSuite {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        System.out.println("=== AR Studio Review 2 Automated Test Suite ===");
        runTest("OOP Geometry Polymorphism", Review2TestSuite::testGeometryPolymorphism);
        runTest("Custom Exception Hierarchy", Review2TestSuite::testCustomExceptions);
        runTest("DatabaseManager CRUD & Validation", Review2TestSuite::testDatabaseCrud);
        runTest("SceneServlet GET/POST/DELETE", Review2TestSuite::testSceneServlet);
        runTest("ObjectCatalogServlet & HealthServlet", Review2TestSuite::testCatalogAndHealthServlets);
        runTest("Live EmbeddedServletServer HTTP E2E", Review2TestSuite::testLiveHttpEndToEnd);

        System.out.printf("%nSummary: %d passed, %d failed%n", passed, failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    @FunctionalInterface
    interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static void runTest(String name, ThrowingRunnable test) {
        try {
            test.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable t) {
            failed++;
            System.err.println("[FAIL] " + name + " -> " + t.getMessage());
            t.printStackTrace(System.err);
        }
    }

    private static void testGeometryPolymorphism() {
        PrimitiveGeometry cube = new PrimitiveGeometry("Cube", 12, 0.2f);
        assertTrue(!cube.isCompoundModel(), "Cube must be primitive");
        assertNear(0.008f, cube.getPhysicalBoundingVolume(), 1e-5f, "Primitive volume mismatch");

        CompoundGeometry table = new CompoundGeometry("Table", 300);
        table.addSubComponent(new PrimitiveGeometry("Top", 12, 0.2f));
        table.addSubComponent(new PrimitiveGeometry("Leg", 32, 0.1f));
        assertTrue(table.isCompoundModel(), "Table must be compound");
        assertNear(0.009f, table.getPhysicalBoundingVolume(), 1e-5f, "Compound volume mismatch");
    }

    private static void testCustomExceptions() {
        ARCustomException db = new DatabaseOperationException("DB error");
        ARCustomException plane = new SurfaceNotDetectedException("No surface");
        assertTrue(db instanceof ARCustomException, "DatabaseOperationException hierarchy check");
        assertTrue(plane instanceof ARCustomException, "SurfaceNotDetectedException hierarchy check");
    }

    private static void testDatabaseCrud() throws Exception {
        Path tempDir = Files.createTempDirectory("arstudio_db_test");
        DatabaseManager db = new DatabaseManager(tempDir.resolve("test.db"));
        int initialCount = db.count();
        assertTrue(initialCount >= 1, "Default seeded scene should exist");

        SceneEntity created = db.saveScene(new SceneEntity(
                0, "Lab Demo", "Android", System.currentTimeMillis(),
                List.of(new PlacedObjectEntity(0, 0, "CHAIR", 0.1f, 0f, -0.5f, 30f, 1.2f))
        ));
        assertTrue(created.getId() > 0, "Saved scene ID must be positive");
        assertTrue(db.findById(created.getId()) != null, "Saved scene must be retrievable");
        assertTrue(db.deleteById(created.getId()), "Delete should return true");
        assertTrue(db.findById(created.getId()) == null, "Deleted scene must be gone");

        boolean threw = false;
        try {
            db.saveScene(new SceneEntity(0, "   ", "Android", 0L, List.of()));
        } catch (BackendDatabaseException expected) {
            threw = true;
        }
        assertTrue(threw, "Blank sceneName must throw BackendDatabaseException");
    }

    private static void testSceneServlet() throws Exception {
        Path tempDir = Files.createTempDirectory("arstudio_servlet_test");
        DatabaseManager db = new DatabaseManager(tempDir.resolve("srv.db"));
        SceneServlet servlet = new SceneServlet(db);

        // POST valid scene -> 201
        MockResponse postResp = invoke(servlet, "POST", "/api/scenes", null,
                "{\"sceneName\":\"Room Alpha\",\"platform\":\"iOS\",\"objects\":[{\"objectType\":\"PLANT\",\"posX\":0.2,\"posY\":0,\"posZ\":-0.7,\"rotY\":10,\"scale\":1.1}]}");
        assertEquals(201, postResp.status, "POST /api/scenes status");
        assertTrue(postResp.body.contains("Room Alpha"), "POST response must include sceneName");

        // POST blank sceneName -> 400
        MockResponse badPost = invoke(servlet, "POST", "/api/scenes", null, "{\"sceneName\":\"\"}");
        assertEquals(400, badPost.status, "Blank sceneName should return 400");

        // GET list -> 200
        MockResponse listResp = invoke(servlet, "GET", "/api/scenes", null, "");
        assertEquals(200, listResp.status, "GET /api/scenes status");
        assertTrue(listResp.body.contains("Room Alpha"), "GET list must include created scene");

        // GET missing -> 404
        MockResponse missingResp = invoke(servlet, "GET", "/api/scenes", "99999", "");
        assertEquals(404, missingResp.status, "GET missing scene should return 404");

        // DELETE missing -> 404
        MockResponse delMissing = invoke(servlet, "DELETE", "/api/scenes", "99999", "");
        assertEquals(404, delMissing.status, "DELETE missing scene should return 404");
    }

    private static void testCatalogAndHealthServlets() throws Exception {
        Path tempDir = Files.createTempDirectory("arstudio_health_test");
        DatabaseManager db = new DatabaseManager(tempDir.resolve("health.db"));

        MockResponse catalog = invoke(new ObjectCatalogServlet(), "GET", "/api/objects", null, "");
        assertEquals(200, catalog.status, "Catalog status");
        assertTrue(catalog.body.contains("\"count\":6"), "Catalog must expose all 6 3D objects");

        MockResponse health = invoke(new HealthServlet(db), "GET", "/api/health", null, "");
        assertEquals(200, health.status, "Health status");
        assertTrue(health.body.contains("\"status\":\"healthy\""), "Health must be healthy");
    }

    private static void testLiveHttpEndToEnd() throws Exception {
        Path webRoot = Path.of("C:/Users/sharm/.gemini/antigravity/scratch/ARStudio/backend-servlet/src/main/webapp");
        EmbeddedServletServer server = new EmbeddedServletServer(0, webRoot);
        server.start();
        try {
            int port = server.getPort();
            HttpClient client = HttpClient.newHttpClient();

            HttpResponse<String> htmlResp = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, htmlResp.statusCode(), "Dashboard HTML status");
            assertTrue(htmlResp.body().contains("Java Servlet Scene Console"), "Dashboard HTML content check");

            HttpResponse<String> objectsResp = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/objects")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, objectsResp.statusCode(), "Live /api/objects status");
            assertTrue(objectsResp.body().contains("CHAIR"), "Live /api/objects contains CHAIR");
        } finally {
            server.stop();
        }
    }

    private static class MockResponse {
        int status = 200;
        String body = "";
    }

    private static MockResponse invoke(jakarta.servlet.http.HttpServlet servlet,
                                       String method, String uri, String idParam, String body) throws Exception {
        MockResponse result = new MockResponse();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        PrintWriter writer = new PrintWriter(new OutputStreamWriter(buf, StandardCharsets.UTF_8), true);

        HttpServletRequest req = new HttpServletRequest() {
            @Override public String getMethod() { return method; }
            @Override public String getRequestURI() { return uri; }
            @Override public String getParameter(String name) { return "id".equals(name) ? idParam : null; }
            @Override public BufferedReader getReader() { return new BufferedReader(new StringReader(body)); }
        };

        HttpServletResponse resp = new HttpServletResponse() {
            @Override public void setStatus(int sc) { result.status = sc; }
            @Override public void setContentType(String type) {}
            @Override public void setCharacterEncoding(String charset) {}
            @Override public void setHeader(String name, String value) {}
            @Override public PrintWriter getWriter() { return writer; }
        };

        servlet.service(req, resp);
        writer.flush();
        result.body = buf.toString(StandardCharsets.UTF_8);
        return result;
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static void assertEquals(int expected, int actual, String msg) {
        if (expected != actual) throw new AssertionError(msg + " (expected " + expected + ", got " + actual + ")");
    }

    private static void assertNear(float expected, float actual, float tol, String msg) {
        if (Math.abs(expected - actual) > tol) {
            throw new AssertionError(msg + " (expected " + expected + ", got " + actual + ")");
        }
    }
}
