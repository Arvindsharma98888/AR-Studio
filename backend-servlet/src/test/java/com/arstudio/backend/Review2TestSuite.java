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
import com.arstudio.servlet.AuthServlet;
import com.arstudio.servlet.EmbeddedServletServer;
import com.arstudio.servlet.HealthServlet;
import com.arstudio.servlet.JsonUtil;
import com.arstudio.servlet.ObjectCatalogServlet;
import com.arstudio.servlet.ProjectServlet;
import com.arstudio.servlet.SceneServlet;
import com.arstudio.servlet.VersionServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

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
        runTest("16. AuthServlet, PBKDF2 Login, 401 & 403 Ownership Isolation", Review2TestSuite::testAuthAndOwnershipIsolation);
        runTest("17. Concurrent DB Writes, Backup/Recovery & Auth Rate Limit", Review2TestSuite::testConcurrencyBackupAndRateLimit);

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
        assertEquals(3, db.getSchemaVersion(), "Schema version");
        SceneEntity migrated = db.findById(1L);
        assertTrue(migrated != null && "Legacy Room".equals(migrated.getSceneName()), "Legacy scene must migrate");
        assertEquals(1, migrated.getObjectCount(), "Migrated object count");
        assertEquals("#334155", migrated.getObjects().get(0).getMaterialColor());

        // Also test real SQLite binary v1 -> v3 ALTER TABLE migration when sqlite-jdbc is on classpath
        if ("SQLite-JDBC".equals(db.getStorageEngineName())) {
            Path v1Db = tempDir.resolve("v1_sqlite.db");
            try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + v1Db.toAbsolutePath());
                 Statement s = c.createStatement()) {
                s.execute("CREATE TABLE users (id INTEGER PRIMARY KEY, username TEXT UNIQUE, display_name TEXT, role TEXT, created_at INTEGER)");
                s.execute("CREATE TABLE scenes (id INTEGER PRIMARY KEY, scene_name TEXT, description TEXT, platform TEXT, created_at INTEGER, updated_at INTEGER, object_count INTEGER)");
                s.execute("CREATE TABLE scene_objects (id INTEGER PRIMARY KEY, scene_id INTEGER, object_type TEXT, object_name TEXT, position_x REAL, position_y REAL, position_z REAL, rotation_x REAL, rotation_y REAL, rotation_z REAL, scale_x REAL, scale_y REAL, scale_z REAL, material_color TEXT)");
                s.execute("CREATE TABLE object_catalog (id INTEGER PRIMARY KEY, object_name TEXT, object_type TEXT UNIQUE, description TEXT, default_color TEXT, triangles INTEGER, compound INTEGER, bounding_volume_m3 REAL)");
                s.execute("INSERT INTO scenes VALUES (1, 'V1 SQLite Scene', 'Old DB', 'Android', 100, 100, 1)");
                s.execute("INSERT INTO scene_objects VALUES (1, 1, 'CUBE', 'V1 Box', 0,0,0, 0,0,0, 1,1,1, '#0ea5e9')");
                s.execute("PRAGMA user_version = 1");
            }
            DatabaseManager migratedJdbc = new DatabaseManager(v1Db);
            SceneEntity s1 = migratedJdbc.findById(1L);
            assertTrue(s1 != null && "V1 SQLite Scene".equals(s1.getSceneName()) && s1.getObjects().size() == 1,
                    "SQLite binary v1 -> v3 migration must preserve scenes & objects");
        }
    }

    private static void testSceneCreation() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_post").resolve("p.db"));
        String tok = loginDemo(db);
        SceneServlet servlet = new SceneServlet(db);
        MockResponse resp = invoke(servlet, "POST", "/api/scenes", Map.of(),
                "{\"sceneName\":\"Design Lab\",\"objects\":[{\"objectType\":\"SOFA\",\"objectName\":\"Teal Sofa\",\"posX\":1.0,\"posY\":0,\"posZ\":-0.5,\"rotY\":90,\"scaleX\":1.2,\"scaleY\":1.0,\"scaleZ\":1.2,\"materialColor\":\"#0f766e\",\"roughness\":0.65,\"metalness\":0.05,\"opacity\":0.95,\"materialPreset\":\"fabric\"}]}", tok);
        assertEquals(201, resp.status, "POST status");
        assertTrue(resp.body.contains("\"materialPreset\":\"fabric\""), "Material preset persisted");
        assertTrue(resp.body.contains("\"roughness\":0.65"), "Roughness persisted");
    }

    private static void testSceneRetrieval() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_get").resolve("g.db"));
        String tok = loginDemo(db);
        SceneServlet servlet = new SceneServlet(db);
        MockResponse list = invoke(servlet, "GET", "/api/scenes", Map.of(), "", tok);
        assertEquals(200, list.status, "GET list");
        MockResponse single = invoke(servlet, "GET", "/api/scenes", Map.of("id", "1"), "", tok);
        assertEquals(200, single.status, "GET single");
    }

    private static void testSceneUpdate() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_put").resolve("u.db"));
        String tok = loginDemo(db);
        SceneServlet servlet = new SceneServlet(db);
        MockResponse created = invoke(servlet, "POST", "/api/scenes", Map.of(),
                "{\"sceneName\":\"Before\",\"objects\":[{\"objectType\":\"CUBE\",\"materialColor\":\"#0ea5e9\"}]}", tok);
        String id = extractId(created.body);
        MockResponse updated = invoke(servlet, "PUT", "/api/scenes", Map.of("id", id),
                "{\"sceneName\":\"After\",\"objects\":[{\"objectType\":\"BED\",\"objectName\":\"Master Bed\",\"materialColor\":\"#475569\"}]}", tok);
        assertEquals(200, updated.status, "PUT status");
        assertTrue(updated.body.contains("\"sceneName\":\"After\"") && updated.body.contains("\"objectType\":\"BED\""), "PUT body");
    }

    private static void testSceneDelete() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_del").resolve("d.db"));
        String tok = loginDemo(db);
        SceneServlet servlet = new SceneServlet(db);
        MockResponse created = invoke(servlet, "POST", "/api/scenes", Map.of(), "{\"sceneName\":\"Temp\",\"objects\":[]}", tok);
        String id = extractId(created.body);
        assertEquals(200, invoke(servlet, "DELETE", "/api/scenes", Map.of("id", id), "", tok).status, "DELETE");
        assertEquals(404, invoke(servlet, "GET", "/api/scenes", Map.of("id", id), "", tok).status, "GET deleted -> 404");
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
        assertTrue(resp.body.contains("\"schemaVersion\":3") && resp.body.contains("\"catalogObjects\":16"), "Health metadata");
    }

    private static void testInvalidAndSecurityRequests() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_sec").resolve("s.db"));
        String tok = loginDemo(db);
        SceneServlet servlet = new SceneServlet(db);
        assertEquals(400, invoke(servlet, "POST", "/api/scenes", Map.of(), "{\"sceneName\":\"\"}", tok).status, "Blank name -> 400");
        assertEquals(400, invoke(servlet, "POST", "/api/scenes", Map.of(),
                "{\"sceneName\":\"XSS\",\"objects\":[{\"objectType\":\"CUBE\",\"materialColor\":\"red;alert(1)\"}]}", tok).status, "Invalid hex color -> 400");
        assertEquals(400, invoke(servlet, "POST", "/api/scenes", Map.of(),
                "{\"sceneName\":\"Bad\",\"objects\":[{\"objectType\":\"INVALID\"}]}", tok).status, "Invalid object -> 400");
        assertEquals(404, invoke(servlet, "PUT", "/api/scenes", Map.of("id", "99999"), "{\"sceneName\":\"X\"}", tok).status, "Missing PUT -> 404");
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
        String tok = loginDemo(db);
        ProjectServlet ps = new ProjectServlet(db);
        MockResponse created = invoke(ps, "POST", "/api/projects", Map.of(),
                "{\"projectName\":\"Apartment 3B\",\"description\":\"2BHK interior\",\"roomWidth\":7.5,\"roomLength\":6.0}", tok);
        assertEquals(201, created.status, "Project POST 201");
        String id = extractId(created.body);

        MockResponse search = invoke(ps, "GET", "/api/projects", Map.of("q", "Apartment", "sort", "name"), "", tok);
        assertTrue(search.body.contains("Apartment 3B"), "Project search");

        MockResponse dup = invoke(ps, "POST", "/api/projects", Map.of("action", "duplicate", "id", id), "", tok);
        assertEquals(201, dup.status, "Project duplicate 201");
        assertTrue(dup.body.contains("Apartment 3B (Copy)"), "Duplicated name");

        assertEquals(200, invoke(ps, "DELETE", "/api/projects", Map.of("id", id), "", tok).status, "Project DELETE");
    }

    private static void testVersionServlet() throws Exception {
        DatabaseManager db = new DatabaseManager(Files.createTempDirectory("ar_ver").resolve("v.db"));
        String tok = loginDemo(db);
        VersionServlet vs = new VersionServlet(db);
        MockResponse post = invoke(vs, "POST", "/api/versions", Map.of(),
                "{\"projectId\":1,\"label\":\"v1 Layout\",\"snapshotJson\":\"{\\\"objects\\\":[]}\"}", tok);
        assertEquals(201, post.status, "Version POST 201");
        MockResponse list = invoke(vs, "GET", "/api/versions", Map.of("projectId", "1"), "", tok);
        assertTrue(list.body.contains("v1 Layout"), "Version list");
        // Missing FK projectId must fail with 404
        assertEquals(404, invoke(vs, "POST", "/api/versions", Map.of(),
                "{\"projectId\":99999,\"label\":\"Orphan\",\"snapshotJson\":\"{\\\"objects\\\":[]}\"}", tok).status,
                "Missing projectId version must return 404");
    }

    private static void testAssetServlet() throws Exception {
        Path tmp = Files.createTempDirectory("ar_asset");
        DatabaseManager db = new DatabaseManager(tmp.resolve("a.db"));
        String tok = loginDemo(db);
        AssetServlet as = new AssetServlet(db, tmp.resolve("uploads"));

        // Reject invalid GLB magic bytes
        String badB64 = Base64.getEncoder().encodeToString("NOT_GLB_DATA_12345".getBytes(StandardCharsets.UTF_8));
        assertEquals(400, invoke(as, "POST", "/api/assets", Map.of(),
                "{\"projectId\":1,\"assetName\":\"Bad\",\"fileName\":\"../../evil.glb\",\"dataBase64\":\"" + badB64 + "\"}", tok).status,
                "Bad GLB magic must return 400");

        // Reject malformed GLTF JSON syntax
        String badGltf = Base64.getEncoder().encodeToString("{not_valid_json,,,}".getBytes(StandardCharsets.UTF_8));
        assertEquals(400, invoke(as, "POST", "/api/assets", Map.of(),
                "{\"projectId\":1,\"assetName\":\"BadGltf\",\"fileName\":\"broken.gltf\",\"dataBase64\":\"" + badGltf + "\"}", tok).status,
                "Malformed GLTF JSON must return 400");

        // Accept valid near-3MB GLB payload (~2.95 MB binary -> ~3.93 MB Base64 JSON)
        byte[] largeGlb = new byte[2950 * 1024];
        largeGlb[0] = 'g'; largeGlb[1] = 'l'; largeGlb[2] = 'T'; largeGlb[3] = 'F';
        String largeB64 = Base64.getEncoder().encodeToString(largeGlb);
        assertEquals(201, invoke(as, "POST", "/api/assets", Map.of(),
                "{\"projectId\":1,\"assetName\":\"Large Model\",\"fileName\":\"large.glb\",\"dataBase64\":\"" + largeB64 + "\"}", tok).status,
                "2.95MB GLB upload must succeed within 5MB body limit");

        // Valid GLTF JSON upload + both ?downloadId= and ?id= aliases
        String gltfB64 = Base64.getEncoder().encodeToString("{\"asset\":{\"version\":\"2.0\"}}".getBytes(StandardCharsets.UTF_8));
        MockResponse ok = invoke(as, "POST", "/api/assets", Map.of(),
                "{\"projectId\":1,\"assetName\":\"Custom Lamp\",\"fileName\":\"lamp.gltf\",\"dataBase64\":\"" + gltfB64 + "\"}", tok);
        assertEquals(201, ok.status, "Valid GLTF upload 201");
        String assetId = extractId(ok.body);
        MockResponse dl = invoke(as, "GET", "/api/assets", Map.of("downloadId", assetId), "", tok);
        assertEquals(200, dl.status, "Download uploaded GLTF via ?downloadId=");
        MockResponse dlAlias = invoke(as, "GET", "/api/assets", Map.of("id", assetId), "", tok);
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

    private static void testAuthAndOwnershipIsolation() throws Exception {
        Path tmp = Files.createTempDirectory("ar_auth");
        DatabaseManager db = new DatabaseManager(tmp.resolve("auth.db"));
        AuthServlet auth = new AuthServlet(db);
        ProjectServlet ps = new ProjectServlet(db);
        SceneServlet ss = new SceneServlet(db);
        VersionServlet vs = new VersionServlet(db);
        AssetServlet as = new AssetServlet(db, tmp.resolve("uploads"));

        // 1. Unauthenticated requests must receive 401
        assertEquals(401, invoke(auth, "GET", "/api/auth", Map.of(), "").status, "GET /api/auth unauth -> 401");
        assertEquals(401, invoke(ps, "GET", "/api/projects", Map.of(), "").status, "GET /api/projects unauth -> 401");
        assertEquals(401, invoke(ss, "GET", "/api/scenes", Map.of(), "").status, "GET /api/scenes unauth -> 401");
        assertEquals(401, invoke(vs, "GET", "/api/versions", Map.of(), "").status, "GET /api/versions unauth -> 401");
        assertEquals(401, invoke(as, "GET", "/api/assets", Map.of(), "").status, "GET /api/assets unauth -> 401");

        // 2. Demo user login & bad password rejection
        assertEquals(401, invoke(auth, "POST", "/api/auth", Map.of("action", "login"),
                "{\"username\":\"arstudio-team\",\"password\":\"WrongPass\"}").status, "Wrong password -> 401");
        String tokenA = loginDemo(db);
        MockResponse meA = invoke(auth, "GET", "/api/auth", Map.of(), "", tokenA);
        assertEquals(200, meA.status, "Authenticated GET /api/auth -> 200");

        // User A creates a private scene inside project 1
        MockResponse sceneA = invoke(ss, "POST", "/api/scenes", Map.of(),
                "{\"projectId\":1,\"sceneName\":\"Private A\",\"objects\":[]}", tokenA);
        assertEquals(201, sceneA.status, "User A scene create");
        String sceneAId = extractId(sceneA.body);

        // 3. Register User B + duplicate conflict check
        MockResponse regB = invoke(auth, "POST", "/api/auth", Map.of("action", "register"),
                "{\"username\":\"alice-dev\",\"displayName\":\"Alice\",\"password\":\"AlicePass123\"}");
        assertEquals(201, regB.status, "Register User B -> 201");
        String tokenB = JsonUtil.getString(JsonUtil.parseObject(regB.body), "token", "");
        assertTrue(!tokenB.isEmpty(), "User B received session token");

        assertEquals(409, invoke(auth, "POST", "/api/auth", Map.of("action", "register"),
                "{\"username\":\"alice-dev\",\"displayName\":\"Alice\",\"password\":\"AlicePass123\"}").status,
                "Duplicate username -> 409");

        // 4. Cross-user ownership isolation: User B must get 403 on User A's project 1 & sceneAId!
        assertEquals(403, invoke(ps, "GET", "/api/projects", Map.of("id", "1"), "", tokenB).status,
                "User B GET project 1 -> 403");
        assertEquals(403, invoke(ps, "DELETE", "/api/projects", Map.of("id", "1"), "", tokenB).status,
                "User B DELETE project 1 -> 403");
        assertEquals(403, invoke(ss, "GET", "/api/scenes", Map.of("id", sceneAId), "", tokenB).status,
                "User B GET User A scene -> 403");
        assertEquals(403, invoke(ss, "PUT", "/api/scenes", Map.of("id", sceneAId), "{\"sceneName\":\"Hacked\"}", tokenB).status,
                "User B PUT User A scene -> 403");
        assertEquals(403, invoke(vs, "POST", "/api/versions", Map.of(),
                "{\"projectId\":1,\"label\":\"Hacked\",\"snapshotJson\":\"{}\"}", tokenB).status,
                "User B POST version to User A project -> 403");

        // User B listProjects only shows User B's own project (not project 1)
        MockResponse projListB = invoke(ps, "GET", "/api/projects", Map.of(), "", tokenB);
        assertTrue(!projListB.body.contains("Modern Study Workspace") && projListB.body.contains("Alice"),
                "User B projects strictly isolated from User A");

        // 5. Logout revokes session token
        assertEquals(200, invoke(auth, "POST", "/api/auth", Map.of("action", "logout"), "{}", tokenB).status, "Logout -> 200");
        assertEquals(401, invoke(ps, "GET", "/api/projects", Map.of(), "", tokenB).status, "Token revoked -> 401");
    }

    private static void testConcurrencyBackupAndRateLimit() throws Exception {
        Path tmp = Files.createTempDirectory("ar_conc");
        DatabaseManager db = new DatabaseManager(tmp.resolve("conc.db"));
        AuthServlet auth = new AuthServlet(db);

        // Verify HTTPS X-Forwarded-Proto produces Secure Set-Cookie attribute
        MockResponse httpsLogin = invokeWithHeaders(auth, "POST", "/api/auth", Map.of("action", "login"),
                "{\"username\":\"arstudio-team\",\"password\":\"Demo@1234\"}",
                Map.of("X-Forwarded-Proto", "https"));
        assertEquals(200, httpsLogin.status, "HTTPS login -> 200");
        assertTrue(httpsLogin.setCookie.contains("HttpOnly") && httpsLogin.setCookie.contains("Secure"),
                "Set-Cookie under HTTPS must contain HttpOnly & Secure flags");

        // Brute-force login rate limiter: 10 failed attempts -> 401, 11th -> 429
        for (int i = 0; i < 10; i++) {
            assertEquals(401, invoke(auth, "POST", "/api/auth", Map.of("action", "login"),
                    "{\"username\":\"ratelimit_target\",\"password\":\"badpass\"}").status, "Failed attempt < 10 -> 401");
        }
        assertEquals(429, invoke(auth, "POST", "/api/auth", Map.of("action", "login"),
                "{\"username\":\"ratelimit_target\",\"password\":\"badpass\"}").status, "11th attempt -> 429");

        // Concurrent 6-thread database write & read consistency
        int threads = 6;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(threads);
        java.util.List<Throwable> errors = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            pool.submit(() -> {
                try {
                    SceneEntity saved = db.saveScene(new SceneEntity(
                            0, 1L, "Concurrent Room " + idx, "Parallel", "Web-AR", "{}", 1000L, 1000L,
                            List.of(new PlacedObjectEntity(0, 0, "CHAIR", "Chair " + idx,
                                    idx * 0.5f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, "#334155"))
                    ));
                    SceneEntity readBack = db.findById(saved.getId());
                    if (readBack == null || readBack.getObjectCount() != 1) {
                        throw new AssertionError("Concurrent read-back mismatch for " + idx);
                    }
                } catch (Throwable t) {
                    errors.add(t);
                } finally {
                    latch.countDown();
                }
            });
        }
        assertTrue(latch.await(15, java.util.concurrent.TimeUnit.SECONDS), "Concurrent threads timed out");
        pool.shutdownNow();
        assertTrue(errors.isEmpty(), "Concurrent DB errors: " + errors);
        assertTrue(db.count() >= 7, "All 6 concurrent scenes + starter persisted (" + db.count() + ")");

        // Database online backup & recovery into fresh DatabaseManager
        Path backupFile = tmp.resolve("backup_snapshot.db");
        db.createDatabaseBackup(backupFile);
        DatabaseManager recovered = new DatabaseManager(backupFile);
        assertTrue(recovered.count() >= 7, "Recovered DB from backup must preserve scenes (" + recovered.count() + ")");
    }

    private static String loginDemo(DatabaseManager db) throws Exception {
        MockResponse r = invoke(new AuthServlet(db), "POST", "/api/auth", Map.of("action", "login"),
                "{\"username\":\"arstudio-team\",\"password\":\"Demo@1234\"}");
        assertEquals(200, r.status, "Demo login must succeed");
        return JsonUtil.getString(JsonUtil.parseObject(r.body), "token", "");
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
        String setCookie = "";
    }

    private static MockResponse invoke(jakarta.servlet.http.HttpServlet servlet,
                                       String method, String uri, Map<String, String> params, String body) throws Exception {
        return invoke(servlet, method, uri, params, body, null);
    }

    private static MockResponse invoke(jakarta.servlet.http.HttpServlet servlet,
                                       String method, String uri, Map<String, String> params, String body, String bearerToken) throws Exception {
        Map<String, String> headers = (bearerToken != null && !bearerToken.isBlank())
                ? Map.of("Authorization", "Bearer " + bearerToken)
                : Map.of();
        return invokeWithHeaders(servlet, method, uri, params, body, headers);
    }

    private static MockResponse invokeWithHeaders(jakarta.servlet.http.HttpServlet servlet,
                                                  String method, String uri, Map<String, String> params,
                                                  String body, Map<String, String> reqHeaders) throws Exception {
        MockResponse result = new MockResponse();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        PrintWriter writer = new PrintWriter(new OutputStreamWriter(buf, StandardCharsets.UTF_8), true);

        HttpServletRequest req = new HttpServletRequest() {
            @Override public String getMethod() { return method; }
            @Override public String getRequestURI() { return uri; }
            @Override public String getParameter(String name) { return params.get(name); }
            @Override public BufferedReader getReader() { return new BufferedReader(new StringReader(body)); }
            @Override public String getHeader(String name) {
                for (Map.Entry<String, String> e : reqHeaders.entrySet()) {
                    if (e.getKey().equalsIgnoreCase(name)) return e.getValue();
                }
                return null;
            }
        };

        HttpServletResponse resp = new HttpServletResponse() {
            @Override public void setStatus(int sc) { result.status = sc; }
            @Override public void setContentType(String type) {}
            @Override public void setCharacterEncoding(String charset) {}
            @Override public void setHeader(String name, String value) {
                if ("Set-Cookie".equalsIgnoreCase(name)) result.setCookie = value;
            }
            @Override public void addHeader(String name, String value) {
                if ("Set-Cookie".equalsIgnoreCase(name)) result.setCookie = value;
            }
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
