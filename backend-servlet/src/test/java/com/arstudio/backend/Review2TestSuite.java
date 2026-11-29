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
 * Automated Java Verification Suite for AR Studio Review 2.
 * Covers all 12 required backend & OOP test scenarios including PUT updates,
 * 9-DOF multi-object scenes, 7-item catalog, and restart persistence.
 */
public class Review2TestSuite {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        System.out.println("=== AR Studio Review 2 Automated Java Test Suite ===");
        runTest("1. Geometry Polymorphism", Review2TestSuite::testGeometryPolymorphism);
        runTest("2. Custom Exception Hierarchy", Review2TestSuite::testCustomExceptions);
        runTest("3. Database CRUD Operations", Review2TestSuite::testDatabaseCrud);
        runTest("4. Scene Creation (POST /api/scenes)", Review2TestSuite::testSceneCreation);
        runTest("5. Scene Retrieval (GET /api/scenes & ?id=)", Review2TestSuite::testSceneRetrieval);
        runTest("6. Scene Updating (PUT /api/scenes?id=)", Review2TestSuite::testSceneUpdate);
        runTest("7. Scene Deletion (DELETE /api/scenes?id=)", Review2TestSuite::testSceneDelete);
        runTest("8. Object Catalog (GET /api/objects - 7 models)", Review2TestSuite::testObjectCatalog);
        runTest("9. Health Endpoint (GET /api/health)", Review2TestSuite::testHealthEndpoint);
        runTest("10. Invalid Request Handling (400 / 404)", Review2TestSuite::testInvalidRequests);
        runTest("11. Multiple Objects & 9-DOF Transforms in One Scene", Review2TestSuite::testMultiObjectScene);
        runTest("12. Scene Persistence After Server Restart", Review2TestSuite::testPersistenceAcrossRestart);
        runTest("13. Live HTTP Server & ES Module Asset Serving", Review2TestSuite::testLiveHttpAssets);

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

        CompoundGeometry table = new CompoundGeometry("Table", 320);
        table.addSubComponent(new PrimitiveGeometry("Top", 12, 0.2f));
        table.addSubComponent(new PrimitiveGeometry("Leg", 32, 0.1f));
        assertTrue(table.isCompoundModel(), "Table must be compound");
        assertNear(0.009f, table.getPhysicalBoundingVolume(), 1e-5f, "Compound volume mismatch");
    }

    private static void testCustomExceptions() {
        ARCustomException db = new DatabaseOperationException("SQLite error");
        ARCustomException plane = new SurfaceNotDetectedException("No horizontal plane");
        BackendDatabaseException be = new BackendDatabaseException("Servlet DB error");
        assertTrue(db instanceof ARCustomException, "DatabaseOperationException extends ARCustomException");
        assertTrue(plane instanceof ARCustomException, "SurfaceNotDetectedException extends ARCustomException");
        assertEquals("Servlet DB error", be.getMessage());
    }

    private static void testDatabaseCrud() throws Exception {
        Path tempDir = Files.createTempDirectory("arstudio_crud");
        DatabaseManager db = new DatabaseManager(tempDir.resolve("crud.db"));
        assertTrue(db.count() >= 1, "Seeded scene should exist");

        SceneEntity created = db.saveScene(new SceneEntity(
                0, "CRUD Room", "Test description", "Web-AR", 1000L, 1000L,
                List.of(new PlacedObjectEntity(0, 0, "CONE", "Traffic Cone",
                        0.5f, 0f, -0.4f, 5f, 45f, 0f, 1.2f, 1.5f, 1.2f, "#f59e0b"))
        ));
        assertTrue(created.getId() > 0, "Inserted ID must be positive");
        SceneEntity fetched = db.findById(created.getId());
        assertTrue(fetched != null && "CRUD Room".equals(fetched.getSceneName()), "Fetched scene must match");
        assertEquals("#f59e0b", fetched.getObjects().get(0).getMaterialColor());
        assertTrue(db.deleteById(created.getId()), "Delete must succeed");
        assertTrue(db.findById(created.getId()) == null, "Deleted scene must be absent");
    }

    private static void testSceneCreation() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("arstudio_post").resolve("post.db"));
        SceneServlet servlet = new SceneServlet(db);
        MockResponse resp = invoke(servlet, "POST", "/api/scenes", null,
                "{\"sceneName\":\"Design Lab\",\"description\":\"Created via POST\",\"objects\":[{\"objectType\":\"CUBE\",\"objectName\":\"Blue Cube\",\"posX\":1.1,\"posY\":0,\"posZ\":-0.5,\"rotY\":30,\"scaleX\":1.5,\"scaleY\":1.5,\"scaleZ\":1.5,\"materialColor\":\"#22d3ee\"}]}");
        assertEquals(201, resp.status, "POST status");
        assertTrue(resp.body.contains("\"sceneName\":\"Design Lab\""), "Created sceneName missing");
        assertTrue(resp.body.contains("\"materialColor\":\"#22d3ee\""), "Created color missing");
    }

    private static void testSceneRetrieval() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("arstudio_get").resolve("get.db"));
        SceneServlet servlet = new SceneServlet(db);
        MockResponse list = invoke(servlet, "GET", "/api/scenes", null, "");
        assertEquals(200, list.status, "GET list status");
        assertTrue(list.body.contains("\"scenes\":["), "List JSON missing scenes array");

        MockResponse single = invoke(servlet, "GET", "/api/scenes", "1", "");
        assertEquals(200, single.status, "GET by id status");
        assertTrue(single.body.contains("\"id\":1"), "Single scene id mismatch");
    }

    private static void testSceneUpdate() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("arstudio_put").resolve("put.db"));
        SceneServlet servlet = new SceneServlet(db);

        MockResponse created = invoke(servlet, "POST", "/api/scenes", null,
                "{\"sceneName\":\"Before Edit\",\"objects\":[{\"objectType\":\"CUBE\",\"materialColor\":\"#0ea5e9\"}]}");
        assertEquals(201, created.status, "Setup POST status");
        String idStr = extractId(created.body);

        MockResponse updated = invoke(servlet, "PUT", "/api/scenes", idStr,
                "{\"sceneName\":\"After Edit\",\"description\":\"Updated via PUT\",\"objects\":[{\"objectType\":\"CHAIR\",\"objectName\":\"Red Chair\",\"posX\":0.8,\"posY\":0,\"posZ\":0.2,\"rotX\":10,\"rotY\":90,\"rotZ\":0,\"scaleX\":1.4,\"scaleY\":1.4,\"scaleZ\":1.4,\"materialColor\":\"#ef4444\"}]}");
        assertEquals(200, updated.status, "PUT status");
        assertTrue(updated.body.contains("\"sceneName\":\"After Edit\""), "Updated sceneName missing");
        assertTrue(updated.body.contains("\"objectType\":\"CHAIR\""), "Updated object missing");
        assertTrue(updated.body.contains("\"materialColor\":\"#ef4444\""), "Updated color missing");
    }

    private static void testSceneDelete() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("arstudio_del").resolve("del.db"));
        SceneServlet servlet = new SceneServlet(db);

        MockResponse created = invoke(servlet, "POST", "/api/scenes", null,
                "{\"sceneName\":\"Temp Delete\",\"objects\":[{\"objectType\":\"SPHERE\"}]}");
        String idStr = extractId(created.body);

        MockResponse del = invoke(servlet, "DELETE", "/api/scenes", idStr, "");
        assertEquals(200, del.status, "DELETE status");
        assertTrue(del.body.contains("\"deleted\":true"), "DELETE body missing confirmation");

        MockResponse after = invoke(servlet, "GET", "/api/scenes", idStr, "");
        assertEquals(404, after.status, "Deleted scene must return 404");
    }

    private static void testObjectCatalog() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("arstudio_cat").resolve("cat.db"));
        MockResponse resp = invoke(new ObjectCatalogServlet(db), "GET", "/api/objects", null, "");
        assertEquals(200, resp.status, "Catalog status");
        assertTrue(resp.body.contains("\"count\":7"), "Catalog must contain 7 models");
        for (String t : List.of("CUBE", "SPHERE", "CYLINDER", "CONE", "CHAIR", "TABLE", "PLANT")) {
            assertTrue(resp.body.contains("\"" + t + "\""), "Catalog missing " + t);
        }
    }

    private static void testHealthEndpoint() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("arstudio_hlth").resolve("hlth.db"));
        MockResponse resp = invoke(new HealthServlet(db), "GET", "/api/health", null, "");
        assertEquals(200, resp.status, "Health status");
        assertTrue(resp.body.contains("\"status\":\"healthy\""), "Health must be healthy");
        assertTrue(resp.body.contains("\"catalogObjects\":7"), "Health must report 7 catalog objects");
    }

    private static void testInvalidRequests() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("arstudio_inv").resolve("inv.db"));
        SceneServlet servlet = new SceneServlet(db);

        assertEquals(400, invoke(servlet, "POST", "/api/scenes", null, "{\"sceneName\":\"\"}").status, "Blank sceneName -> 400");
        assertEquals(400, invoke(servlet, "POST", "/api/scenes", null, "{bad json").status, "Malformed JSON -> 400");
        assertEquals(400, invoke(servlet, "POST", "/api/scenes", null,
                "{\"sceneName\":\"Bad\",\"objects\":[{\"objectType\":\"SPACESHIP\"}]}").status, "Invalid objectType -> 400");
        assertEquals(400, invoke(servlet, "GET", "/api/scenes", "abc", "").status, "Non-numeric id -> 400");
        assertEquals(404, invoke(servlet, "GET", "/api/scenes", "99999", "").status, "Missing id GET -> 404");
        assertEquals(404, invoke(servlet, "PUT", "/api/scenes", "99999", "{\"sceneName\":\"X\"}").status, "Missing id PUT -> 404");
        assertEquals(404, invoke(servlet, "DELETE", "/api/scenes", "99999", "").status, "Missing id DELETE -> 404");
    }

    private static void testMultiObjectScene() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("arstudio_multi").resolve("multi.db"));
        SceneServlet servlet = new SceneServlet(db);

        String payload = "{\"sceneName\":\"Full Office\",\"objects\":[" +
                "{\"objectType\":\"CUBE\",\"objectName\":\"Accent Cube\",\"posX\":-1.0,\"posY\":0.2,\"posZ\":0.5,\"rotX\":15,\"rotY\":45,\"rotZ\":5,\"scaleX\":1.2,\"scaleY\":1.2,\"scaleZ\":1.2,\"materialColor\":\"#22d3ee\"}," +
                "{\"objectType\":\"CHAIR\",\"objectName\":\"Office Chair\",\"posX\":0.0,\"posY\":0.0,\"posZ\":0.0,\"rotX\":0,\"rotY\":120,\"rotZ\":0,\"scaleX\":1.1,\"scaleY\":1.1,\"scaleZ\":1.1,\"materialColor\":\"#ec4899\"}," +
                "{\"objectType\":\"TABLE\",\"objectName\":\"Main Desk\",\"posX\":0.9,\"posY\":0.0,\"posZ\":-0.4,\"rotX\":0,\"rotY\":0,\"rotZ\":0,\"scaleX\":1.3,\"scaleY\":1.0,\"scaleZ\":1.3,\"materialColor\":\"#f59e0b\"}," +
                "{\"objectType\":\"PLANT\",\"objectName\":\"Fern\",\"posX\":1.3,\"posY\":0.0,\"posZ\":0.4,\"rotX\":0,\"rotY\":30,\"rotZ\":0,\"scaleX\":0.8,\"scaleY\":0.9,\"scaleZ\":0.8,\"materialColor\":\"#10b981\"}" +
                "]}";
        MockResponse post = invoke(servlet, "POST", "/api/scenes", null, payload);
        assertEquals(201, post.status, "Multi-object POST status");
        assertTrue(post.body.contains("\"objectCount\":4"), "Expected 4 objects");

        MockResponse fetched = invoke(servlet, "GET", "/api/scenes", extractId(post.body), "");
        assertTrue(fetched.body.contains("Accent Cube") && fetched.body.contains("#ec4899") && fetched.body.contains("Main Desk"),
                "All 4 objects and custom colors must persist");
    }

    private static void testPersistenceAcrossRestart() throws Exception {
        Path dbFile = Files.createTempDirectory("arstudio_restart").resolve("persist.db");

        // Instance 1 (simulates server session #1)
        DatabaseManager db1 = new DatabaseManager(dbFile);
        SceneEntity saved = db1.saveScene(new SceneEntity(
                0, "Survives Restart", "Persistence check", "Web-AR", 2000L, 2000L,
                List.of(new PlacedObjectEntity(0, 0, "CHAIR", "Saved Chair",
                        1.25f, 0f, -0.75f, 0f, 75f, 0f, 1.4f, 1.4f, 1.4f, "#10b981"))
        ));

        // Instance 2 (simulates fresh server restart reading the same storage file)
        DatabaseManager db2 = new DatabaseManager(dbFile);
        SceneEntity reloaded = db2.findById(saved.getId());
        assertTrue(reloaded != null, "Scene must exist after restart");
        assertEquals("Survives Restart", reloaded.getSceneName());
        assertEquals(1, reloaded.getObjectCount(), "Object count must survive restart");
        PlacedObjectEntity obj = reloaded.getObjects().get(0);
        assertNear(1.25f, obj.getPosX(), 1e-4f, "posX after restart");
        assertNear(75f, obj.getRotY(), 1e-4f, "rotY after restart");
        assertNear(1.4f, obj.getScaleX(), 1e-4f, "scaleX after restart");
        assertEquals("#10b981", obj.getMaterialColor());
    }

    private static void testLiveHttpAssets() throws Exception {
        Path webRoot = Path.of("C:/Users/sharm/.gemini/antigravity/scratch/ARStudio/backend-servlet/src/main/webapp");
        EmbeddedServletServer server = new EmbeddedServletServer(0, webRoot);
        server.start();
        try {
            int port = server.getPort();
            HttpClient client = HttpClient.newHttpClient();

            HttpResponse<String> html = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, html.statusCode(), "HTML status");
            assertTrue(html.body().contains("AR Studio 3D Editor"), "HTML editor title");

            HttpResponse<String> js = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/js/editor.js")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, js.statusCode(), "editor.js status");
            assertTrue(js.headers().firstValue("Content-Type").orElse("").contains("javascript"),
                    "editor.js must be served with javascript MIME type");

            HttpResponse<String> three = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/vendor/three/TransformControls.js")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, three.statusCode(), "Vendored TransformControls.js must be served");
        } finally {
            server.stop();
        }
    }

    private static String extractId(String json) {
        int idx = json.indexOf("\"id\":");
        int start = idx + 5;
        int end = start;
        while (end < json.length() && Character.isDigit(json.charAt(end))) end++;
        return json.substring(start, end);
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

    private static void assertEquals(String expected, String actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected '" + expected + "', got '" + actual + "'");
    }

    private static void assertNear(float expected, float actual, float tol, String msg) {
        if (Math.abs(expected - actual) > tol) {
            throw new AssertionError(msg + " (expected " + expected + ", got " + actual + ")");
        }
    }
}
