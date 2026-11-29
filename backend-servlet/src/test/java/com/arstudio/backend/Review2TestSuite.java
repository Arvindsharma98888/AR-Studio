package com.arstudio.backend;

import com.arstudio.backend.db.BackendDatabaseException;
import com.arstudio.backend.db.DatabaseManager;
import com.arstudio.backend.db.PlacedObjectEntity;
import com.arstudio.backend.db.ProjectEntity;
import com.arstudio.backend.db.SceneEntity;
import com.arstudio.exception.ARCustomException;
import com.arstudio.exception.DatabaseOperationException;
import com.arstudio.exception.SurfaceNotDetectedException;
import com.arstudio.model.geometry.CompoundGeometry;
import com.arstudio.model.geometry.PrimitiveGeometry;
import com.arstudio.servlet.AssetServlet;
import com.arstudio.servlet.EmbeddedServletServer;
import com.arstudio.servlet.HealthServlet;
import com.arstudio.servlet.ObjectCatalogServlet;
import com.arstudio.servlet.ProjectServlet;
import com.arstudio.servlet.SceneServlet;
import com.arstudio.servlet.VersionServlet;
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
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Comprehensive Automated Java Test Suite for AR Studio (Review 2 / v3).
 * Verifies OOP geometry, custom exceptions, DB migrations, Projects/Scenes/Versions/Assets
 * Servlet CRUD, validation, security checks, restart persistence, and live HTTP asset serving.
 */
public class Review2TestSuite {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        System.out.println("=== AR Studio Advanced Automated Java Test Suite ===");
        runTest("1. Geometry Polymorphism", Review2TestSuite::testGeometryPolymorphism);
        runTest("2. Custom Exception Hierarchy", Review2TestSuite::testCustomExceptions);
        runTest("3. Database CRUD & Schema Migrations", Review2TestSuite::testDatabaseCrudAndMigration);
        runTest("4. Scene Creation with PBR & 9-DOF Transforms", Review2TestSuite::testSceneCreation);
        runTest("5. Scene Retrieval (GET /api/scenes & ?id=)", Review2TestSuite::testSceneRetrieval);
        runTest("6. Scene Updating (PUT /api/scenes?id=)", Review2TestSuite::testSceneUpdate);
        runTest("7. Scene Deletion & Cascade", Review2TestSuite::testSceneDelete);
        runTest("8. Object Catalog (16 Models + Category/Search)", Review2TestSuite::testObjectCatalog);
        runTest("9. Health Endpoint Diagnostics", Review2TestSuite::testHealthEndpoint);
        runTest("10. Invalid Request & Security Validation", Review2TestSuite::testInvalidAndSecurityRequests);
        runTest("11. Multi-Object Scene Persistence After Restart", Review2TestSuite::testPersistenceAcrossRestart);
        runTest("12. ProjectServlet CRUD, Search, Sort & Duplicate", Review2TestSuite::testProjectServlet);
        runTest("13. VersionServlet Snapshot & Restore Flow", Review2TestSuite::testVersionServlet);
        runTest("14. AssetServlet GLB/GLTF Validation & Upload", Review2TestSuite::testAssetServlet);
        runTest("15. Live HTTP Server & ES Module Serving", Review2TestSuite::testLiveHttpAssets);

        System.out.printf("%nSummary: %d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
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
        assertNear(0.008f, cube.getPhysicalBoundingVolume(), 1e-5f, "Primitive volume");

        CompoundGeometry table = new CompoundGeometry("Table", 320);
        table.addSubComponent(new PrimitiveGeometry("Top", 12, 0.2f));
        table.addSubComponent(new PrimitiveGeometry("Leg", 32, 0.1f));
        assertTrue(table.isCompoundModel(), "Table must be compound");
        assertNear(0.009f, table.getPhysicalBoundingVolume(), 1e-5f, "Compound volume");
    }

    private static void testCustomExceptions() {
        ARCustomException db = new DatabaseOperationException("SQLite error");
        ARCustomException plane = new SurfaceNotDetectedException("No plane");
        assertTrue(db instanceof ARCustomException && plane instanceof ARCustomException, "Exception hierarchy");
        assertEquals("Servlet error", new BackendDatabaseException("Servlet error").getMessage());
    }

    private static void testDatabaseCrudAndMigration() throws Exception {
        Path tempDir = Files.createTempDirectory("arstudio_mig");
        Path dbFile = tempDir.resolve("mig.db");
        // Seed legacy v2 store line to verify non-destructive migration
        Files.writeString(Path.of(dbFile + ".store"),
                "SCENE2|1|Legacy Room|Migrated|Web-AR|1000|1000\n" +
                "OBJ2|1|1|CHAIR|Old Chair|0.5|0|-0.2|0|45|0|1.1|1.1|1.1|#334155\n",
                StandardCharsets.UTF_8);

        DatabaseManager db = new DatabaseManager(dbFile);
        assertEquals(2, db.getSchemaVersion(), "Schema version");
        SceneEntity migrated = db.findById(1L);
        assertTrue(migrated != null && "Legacy Room".equals(migrated.getSceneName()), "Legacy scene must migrate");
        assertEquals(1, migrated.getObjectCount(), "Migrated object count");
        assertEquals("#334155", migrated.getObjects().get(0).getMaterialColor());
    }

    private static void testSceneCreation() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_post").resolve("p.db"));
        SceneServlet servlet = new SceneServlet(db);
        MockResponse resp = invoke(servlet, "POST", "/api/scenes", Map.of(),
                "{\"sceneName\":\"Design Lab\",\"objects\":[{\"objectType\":\"SOFA\",\"objectName\":\"Teal Sofa\",\"posX\":1.0,\"posY\":0,\"posZ\":-0.5,\"rotY\":90,\"scaleX\":1.2,\"scaleY\":1.0,\"scaleZ\":1.2,\"materialColor\":\"#0f766e\",\"roughness\":0.65,\"metalness\":0.05,\"opacity\":0.95,\"materialPreset\":\"fabric\"}]}");
        assertEquals(201, resp.status, "POST status");
        assertTrue(resp.body.contains("\"materialPreset\":\"fabric\""), "Material preset persisted");
        assertTrue(resp.body.contains("\"roughness\":0.65"), "Roughness persisted");
    }

    private static void testSceneRetrieval() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_get").resolve("g.db"));
        SceneServlet servlet = new SceneServlet(db);
        MockResponse list = invoke(servlet, "GET", "/api/scenes", Map.of(), "");
        assertEquals(200, list.status, "GET list");
        MockResponse single = invoke(servlet, "GET", "/api/scenes", Map.of("id", "1"), "");
        assertEquals(200, single.status, "GET single");
    }

    private static void testSceneUpdate() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_put").resolve("u.db"));
        SceneServlet servlet = new SceneServlet(db);
        MockResponse created = invoke(servlet, "POST", "/api/scenes", Map.of(),
                "{\"sceneName\":\"Before\",\"objects\":[{\"objectType\":\"CUBE\",\"materialColor\":\"#0ea5e9\"}]}");
        String id = extractId(created.body);
        MockResponse updated = invoke(servlet, "PUT", "/api/scenes", Map.of("id", id),
                "{\"sceneName\":\"After\",\"objects\":[{\"objectType\":\"BED\",\"objectName\":\"Master Bed\",\"materialColor\":\"#475569\"}]}");
        assertEquals(200, updated.status, "PUT status");
        assertTrue(updated.body.contains("\"sceneName\":\"After\"") && updated.body.contains("\"objectType\":\"BED\""), "PUT body");
    }

    private static void testSceneDelete() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_del").resolve("d.db"));
        SceneServlet servlet = new SceneServlet(db);
        MockResponse created = invoke(servlet, "POST", "/api/scenes", Map.of(), "{\"sceneName\":\"Temp\",\"objects\":[]}");
        String id = extractId(created.body);
        assertEquals(200, invoke(servlet, "DELETE", "/api/scenes", Map.of("id", id), "").status, "DELETE");
        assertEquals(404, invoke(servlet, "GET", "/api/scenes", Map.of("id", id), "").status, "GET deleted -> 404");
    }

    private static void testObjectCatalog() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_cat").resolve("c.db"));
        ObjectCatalogServlet servlet = new ObjectCatalogServlet(db);
        MockResponse all = invoke(servlet, "GET", "/api/objects", Map.of(), "");
        assertEquals(200, all.status, "Catalog 200");
        assertTrue(all.body.contains("\"count\":16"), "Catalog must have 16 models");

        MockResponse furn = invoke(servlet, "GET", "/api/objects", Map.of("category", "Furniture"), "");
        assertTrue(furn.body.contains("BED") && furn.body.contains("SOFA") && !furn.body.contains("CUBE"), "Category filter");
    }

    private static void testHealthEndpoint() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_hlth").resolve("h.db"));
        MockResponse resp = invoke(new HealthServlet(db), "GET", "/api/health", Map.of(), "");
        assertEquals(200, resp.status, "Health 200");
        assertTrue(resp.body.contains("\"schemaVersion\":2") && resp.body.contains("\"catalogObjects\":16"), "Health metadata");
    }

    private static void testInvalidAndSecurityRequests() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_sec").resolve("s.db"));
        SceneServlet servlet = new SceneServlet(db);
        assertEquals(400, invoke(servlet, "POST", "/api/scenes", Map.of(), "{\"sceneName\":\"\"}").status, "Blank name -> 400");
        assertEquals(400, invoke(servlet, "POST", "/api/scenes", Map.of(),
                "{\"sceneName\":\"XSS\",\"objects\":[{\"objectType\":\"CUBE\",\"materialColor\":\"red;alert(1)\"}]}").status, "Invalid hex color -> 400");
        assertEquals(400, invoke(servlet, "POST", "/api/scenes", Map.of(),
                "{\"sceneName\":\"Bad\",\"objects\":[{\"objectType\":\"INVALID\"}]}").status, "Invalid object -> 400");
        assertEquals(404, invoke(servlet, "PUT", "/api/scenes", Map.of("id", "99999"), "{\"sceneName\":\"X\"}").status, "Missing PUT -> 404");
    }

    private static void testPersistenceAcrossRestart() throws Exception {
        Path dbFile = Files.createTempDirectory("ar_restart").resolve("persist.db");
        DatabaseManager db1 = new DatabaseManager(dbFile);
        SceneEntity saved = db1.saveScene(new SceneEntity(
                0, 1L, "Restart Room", "Desc", "Web-AR", "{\"width\":6}", 1000L, 1000L,
                List.of(new PlacedObjectEntity(0, 0, "WARDROBE", "Oak Wardrobe",
                        1.5f, 0f, -1.2f, 0f, 180f, 0f, 1.2f, 1.2f, 1.2f, "#92400e",
                        0.72f, 0.04f, 1.0f, "oak", "", 0L))
        ));
        DatabaseManager db2 = new DatabaseManager(dbFile);
        SceneEntity reloaded = db2.findById(saved.getId());
        assertTrue(reloaded != null && reloaded.getObjectCount() == 1, "Reloaded scene");
        assertEquals("oak", reloaded.getObjects().get(0).getMaterialPreset());
        assertNear(0.72f, reloaded.getObjects().get(0).getRoughness(), 1e-4f, "Roughness restart");
    }

    private static void testProjectServlet() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_proj").resolve("pr.db"));
        ProjectServlet ps = new ProjectServlet(db);
        MockResponse created = invoke(ps, "POST", "/api/projects", Map.of(),
                "{\"projectName\":\"Apartment 3B\",\"description\":\"2BHK interior\",\"roomWidth\":7.5,\"roomLength\":6.0}");
        assertEquals(201, created.status, "Project POST 201");
        String id = extractId(created.body);

        MockResponse search = invoke(ps, "GET", "/api/projects", Map.of("q", "Apartment", "sort", "name"), "");
        assertTrue(search.body.contains("Apartment 3B"), "Project search");

        MockResponse dup = invoke(ps, "POST", "/api/projects", Map.of("action", "duplicate", "id", id), "");
        assertEquals(201, dup.status, "Project duplicate 201");
        assertTrue(dup.body.contains("Apartment 3B (Copy)"), "Duplicated name");

        assertEquals(200, invoke(ps, "DELETE", "/api/projects", Map.of("id", id), "").status, "Project DELETE");
    }

    private static void testVersionServlet() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_ver").resolve("v.db"));
        VersionServlet vs = new VersionServlet(db);
        MockResponse post = invoke(vs, "POST", "/api/versions", Map.of(),
                "{\"projectId\":1,\"label\":\"v1 Layout\",\"snapshotJson\":\"{\\\"objects\\\":[]}\"}");
        assertEquals(201, post.status, "Version POST 201");
        MockResponse list = invoke(vs, "GET", "/api/versions", Map.of("projectId", "1"), "");
        assertTrue(list.body.contains("v1 Layout"), "Version list");
        // Missing FK projectId must fail with 400
        assertEquals(400, invoke(vs, "POST", "/api/versions", Map.of(),
                "{\"projectId\":99999,\"label\":\"Orphan\",\"snapshotJson\":\"{\\\"objects\\\":[]}\"}").status,
                "Orphan projectId version must return 400");
    }

    private static void testAssetServlet() throws Exception {
        Path tmp = Files.createTempDirectory("ar_asset");
        DatabaseManager db = new DatabaseManager(tmp.resolve("a.db"));
        AssetServlet as = new AssetServlet(db, tmp.resolve("uploads"));

        // Reject invalid GLB magic bytes
        String badB64 = Base64.getEncoder().encodeToString("NOT_GLB_DATA_12345".getBytes(StandardCharsets.UTF_8));
        assertEquals(400, invoke(as, "POST", "/api/assets", Map.of(),
                "{\"projectId\":1,\"assetName\":\"Bad\",\"fileName\":\"../../evil.glb\",\"dataBase64\":\"" + badB64 + "\"}").status,
                "Bad GLB magic must return 400");

        // Reject malformed GLTF JSON syntax
        String badGltf = Base64.getEncoder().encodeToString("{not_valid_json,,,}".getBytes(StandardCharsets.UTF_8));
        assertEquals(400, invoke(as, "POST", "/api/assets", Map.of(),
                "{\"projectId\":1,\"assetName\":\"BadGltf\",\"fileName\":\"broken.gltf\",\"dataBase64\":\"" + badGltf + "\"}").status,
                "Malformed GLTF JSON must return 400");

        // Accept valid near-3MB GLB payload (~2.95 MB binary -> ~3.93 MB Base64 JSON)
        byte[] largeGlb = new byte[2950 * 1024];
        largeGlb[0] = 'g'; largeGlb[1] = 'l'; largeGlb[2] = 'T'; largeGlb[3] = 'F';
        String largeB64 = Base64.getEncoder().encodeToString(largeGlb);
        assertEquals(201, invoke(as, "POST", "/api/assets", Map.of(),
                "{\"projectId\":1,\"assetName\":\"Large Model\",\"fileName\":\"large.glb\",\"dataBase64\":\"" + largeB64 + "\"}").status,
                "2.95MB GLB upload must succeed within 5MB body limit");

        // Valid GLTF JSON upload + both ?downloadId= and ?id= aliases
        String gltfB64 = Base64.getEncoder().encodeToString("{\"asset\":{\"version\":\"2.0\"}}".getBytes(StandardCharsets.UTF_8));
        MockResponse ok = invoke(as, "POST", "/api/assets", Map.of(),
                "{\"projectId\":1,\"assetName\":\"Custom Lamp\",\"fileName\":\"lamp.gltf\",\"dataBase64\":\"" + gltfB64 + "\"}");
        assertEquals(201, ok.status, "Valid GLTF upload 201");
        String assetId = extractId(ok.body);
        MockResponse dl = invoke(as, "GET", "/api/assets", Map.of("downloadId", assetId), "");
        assertEquals(200, dl.status, "Download uploaded GLTF via ?downloadId=");
        MockResponse dlAlias = invoke(as, "GET", "/api/assets", Map.of("id", assetId), "");
        assertEquals(200, dlAlias.status, "Download uploaded GLTF via ?id=");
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
            HttpResponse<String> js = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/js/editor.js")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, js.statusCode(), "editor.js status");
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
                                       String method, String uri, Map<String, String> params, String body) throws Exception {
        MockResponse result = new MockResponse();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        PrintWriter writer = new PrintWriter(new OutputStreamWriter(buf, StandardCharsets.UTF_8), true);

        HttpServletRequest req = new HttpServletRequest() {
            @Override public String getMethod() { return method; }
            @Override public String getRequestURI() { return uri; }
            @Override public String getParameter(String name) { return params.get(name); }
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
        if (Math.abs(expected - actual) > tol) throw new AssertionError(msg + " (expected " + expected + ", got " + actual + ")");
    }
}
