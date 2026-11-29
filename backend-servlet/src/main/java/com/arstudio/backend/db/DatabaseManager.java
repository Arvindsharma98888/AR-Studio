package com.arstudio.backend.db;

import com.arstudio.model.geometry.ARGeometry;
import com.arstudio.model.geometry.CompoundGeometry;
import com.arstudio.model.geometry.PrimitiveGeometry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe Singleton Database Manager for AR Studio v3.
 * Schema Version 2 (non-destructive migration) with 7 normalized tables:
 *   users -> projects -> scenes -> scene_objects
 *   object_catalog, assets, project_versions
 */
public class DatabaseManager implements SceneRepository {

    public static final int SCHEMA_VERSION = 3;

    public static final Set<String> VALID_OBJECT_TYPES = Set.of(
            "CUBE", "SPHERE", "CYLINDER", "CONE",
            "CHAIR", "TABLE", "BED", "SOFA", "WARDROBE", "CABINET", "SHELF",
            "DOOR", "WINDOW", "RUG", "PLANT", "LAMP",
            "GROUP", "CUSTOM_GLB"
    );

    public static final String CREATE_USERS_SQL =
            "CREATE TABLE IF NOT EXISTS users (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "username TEXT NOT NULL UNIQUE, " +
            "display_name TEXT NOT NULL, " +
            "role TEXT NOT NULL DEFAULT 'Designer', " +
            "password_hash TEXT NOT NULL DEFAULT '', " +
            "created_at INTEGER NOT NULL)";

    public static final String CREATE_SESSIONS_SQL =
            "CREATE TABLE IF NOT EXISTS sessions (" +
            "token_hash TEXT PRIMARY KEY, " +
            "user_id INTEGER NOT NULL, " +
            "expires_at INTEGER NOT NULL, " +
            "created_at INTEGER NOT NULL, " +
            "FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE)";

    public static final String CREATE_PROJECTS_SQL =
            "CREATE TABLE IF NOT EXISTS projects (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "user_id INTEGER NOT NULL DEFAULT 1, " +
            "project_name TEXT NOT NULL, " +
            "description TEXT NOT NULL DEFAULT '', " +
            "room_width REAL NOT NULL DEFAULT 6.0, " +
            "room_length REAL NOT NULL DEFAULT 5.0, " +
            "room_height REAL NOT NULL DEFAULT 3.0, " +
            "wall_color TEXT NOT NULL DEFAULT '#1e293b', " +
            "floor_color TEXT NOT NULL DEFAULT '#334155', " +
            "thumbnail_data TEXT NOT NULL DEFAULT '', " +
            "created_at INTEGER NOT NULL, " +
            "updated_at INTEGER NOT NULL, " +
            "FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE)";

    public static final String CREATE_SCENES_SQL =
            "CREATE TABLE IF NOT EXISTS scenes (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "project_id INTEGER NOT NULL DEFAULT 1, " +
            "scene_name TEXT NOT NULL, " +
            "description TEXT NOT NULL DEFAULT '', " +
            "platform TEXT NOT NULL DEFAULT 'Web-AR', " +
            "room_config_json TEXT NOT NULL DEFAULT '{}', " +
            "created_at INTEGER NOT NULL, " +
            "updated_at INTEGER NOT NULL, " +
            "object_count INTEGER NOT NULL, " +
            "FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE)";

    public static final String CREATE_SCENE_OBJECTS_SQL =
            "CREATE TABLE IF NOT EXISTS scene_objects (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "scene_id INTEGER NOT NULL, " +
            "object_type TEXT NOT NULL, " +
            "object_name TEXT NOT NULL, " +
            "position_x REAL NOT NULL, " +
            "position_y REAL NOT NULL, " +
            "position_z REAL NOT NULL, " +
            "rotation_x REAL NOT NULL, " +
            "rotation_y REAL NOT NULL, " +
            "rotation_z REAL NOT NULL, " +
            "scale_x REAL NOT NULL, " +
            "scale_y REAL NOT NULL, " +
            "scale_z REAL NOT NULL, " +
            "material_color TEXT NOT NULL, " +
            "roughness REAL NOT NULL DEFAULT 0.35, " +
            "metalness REAL NOT NULL DEFAULT 0.12, " +
            "opacity REAL NOT NULL DEFAULT 1.0, " +
            "material_preset TEXT NOT NULL DEFAULT 'custom', " +
            "parent_uid TEXT NOT NULL DEFAULT '', " +
            "asset_id INTEGER NOT NULL DEFAULT 0, " +
            "FOREIGN KEY (scene_id) REFERENCES scenes(id) ON DELETE CASCADE)";

    public static final String CREATE_CATALOG_SQL =
            "CREATE TABLE IF NOT EXISTS object_catalog (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "object_name TEXT NOT NULL, " +
            "object_type TEXT NOT NULL UNIQUE, " +
            "category TEXT NOT NULL DEFAULT 'Primitives', " +
            "description TEXT NOT NULL, " +
            "default_color TEXT NOT NULL, " +
            "triangles INTEGER NOT NULL, " +
            "compound INTEGER NOT NULL, " +
            "bounding_volume_m3 REAL NOT NULL)";

    public static final String CREATE_ASSETS_SQL =
            "CREATE TABLE IF NOT EXISTS assets (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "project_id INTEGER NOT NULL DEFAULT 1, " +
            "asset_name TEXT NOT NULL, " +
            "file_name TEXT NOT NULL, " +
            "mime_type TEXT NOT NULL, " +
            "file_size INTEGER NOT NULL, " +
            "storage_path TEXT NOT NULL, " +
            "created_at INTEGER NOT NULL, " +
            "FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE)";

    public static final String CREATE_VERSIONS_SQL =
            "CREATE TABLE IF NOT EXISTS project_versions (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "project_id INTEGER NOT NULL, " +
            "version_number INTEGER NOT NULL, " +
            "label TEXT NOT NULL, " +
            "snapshot_json TEXT NOT NULL, " +
            "created_at INTEGER NOT NULL, " +
            "FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE)";

    private static volatile DatabaseManager instance;

    private final boolean jdbcAvailable;
    private final String jdbcUrl;
    private final Path fallbackFile;

    private final Map<Long, UserEntity> userStore = new LinkedHashMap<>();
    private final Map<String, long[]> sessionStore = new LinkedHashMap<>(); // tokenHash -> [userId, expiresAt, createdAt]
    private final Map<Long, ProjectEntity> projectStore = new LinkedHashMap<>();
    private final Map<Long, SceneEntity> sceneStore = new LinkedHashMap<>();
    private final Map<Long, ProjectVersionEntity> versionStore = new LinkedHashMap<>();
    private final Map<Long, AssetEntity> assetStore = new LinkedHashMap<>();
    private final List<CatalogObjectEntity> catalogCache = new ArrayList<>();

    private final AtomicLong userSeq = new AtomicLong(2);
    private final AtomicLong projectSeq = new AtomicLong(1);
    private final AtomicLong sceneSeq = new AtomicLong(1);
    private final AtomicLong objectSeq = new AtomicLong(1);
    private final AtomicLong versionSeq = new AtomicLong(1);
    private final AtomicLong assetSeq = new AtomicLong(1);

    public static DatabaseManager getInstance() {
        if (instance == null) {
            synchronized (DatabaseManager.class) {
                if (instance == null) {
                    instance = new DatabaseManager(Path.of("ar_studio_cloud.db"));
                }
            }
        }
        return instance;
    }

    public DatabaseManager(Path dbPath) {
        this.jdbcUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();
        this.fallbackFile = Path.of(dbPath.toString() + ".store");
        boolean hasDriver = false;
        try {
            Class.forName("org.sqlite.JDBC");
            hasDriver = true;
        } catch (ClassNotFoundException ignored) {
            hasDriver = false;
        }
        this.jdbcAvailable = hasDriver;

        seedCatalogCache();
        if (jdbcAvailable) {
            initializeJdbcSchemaWithMigrations();
        } else {
            loadFallbackStore();
            seedDefaultUserIfMissing();
            seedDefaultProjectAndSceneIfEmpty();
        }
    }

    private void initializeJdbcSchemaWithMigrations() {
        try (Connection conn = openJdbcConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(CREATE_USERS_SQL);
            stmt.execute(CREATE_SESSIONS_SQL);
            stmt.execute(CREATE_PROJECTS_SQL);
            stmt.execute(CREATE_SCENES_SQL);
            stmt.execute(CREATE_SCENE_OBJECTS_SQL);
            stmt.execute(CREATE_CATALOG_SQL);
            stmt.execute(CREATE_ASSETS_SQL);
            stmt.execute(CREATE_VERSIONS_SQL);

            int currentVersion = 0;
            try (ResultSet rs = stmt.executeQuery("PRAGMA user_version")) {
                if (rs.next()) currentVersion = rs.getInt(1);
            }
            if (currentVersion < SCHEMA_VERSION) {
                conn.setAutoCommit(false);
                try {
                    addColumnIfMissing(conn, "users", "password_hash", "TEXT NOT NULL DEFAULT ''");
                    addColumnIfMissing(conn, "scenes", "project_id", "INTEGER NOT NULL DEFAULT 1");
                    addColumnIfMissing(conn, "scenes", "room_config_json", "TEXT NOT NULL DEFAULT '{}'");
                    addColumnIfMissing(conn, "scene_objects", "roughness", "REAL NOT NULL DEFAULT 0.35");
                    addColumnIfMissing(conn, "scene_objects", "metalness", "REAL NOT NULL DEFAULT 0.12");
                    addColumnIfMissing(conn, "scene_objects", "opacity", "REAL NOT NULL DEFAULT 1.0");
                    addColumnIfMissing(conn, "scene_objects", "material_preset", "TEXT NOT NULL DEFAULT 'custom'");
                    addColumnIfMissing(conn, "scene_objects", "parent_uid", "TEXT NOT NULL DEFAULT ''");
                    addColumnIfMissing(conn, "scene_objects", "asset_id", "INTEGER NOT NULL DEFAULT 0");
                    addColumnIfMissing(conn, "object_catalog", "category", "TEXT NOT NULL DEFAULT 'Primitives'");
                    try (Statement vs = conn.createStatement()) {
                        vs.execute("PRAGMA user_version = " + SCHEMA_VERSION);
                    }
                    conn.commit();
                } catch (SQLException migEx) {
                    try { conn.rollback(); } catch (SQLException ignored) {}
                    throw migEx;
                } finally {
                    try { conn.setAutoCommit(true); } catch (SQLException ignored) {}
                }
            }

            stmt.execute("CREATE INDEX IF NOT EXISTS idx_scenes_project ON scenes(project_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_objects_scene ON scene_objects(scene_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_versions_project ON project_versions(project_id)");

            boolean disableDemo = "true".equalsIgnoreCase(System.getenv("ARSTUDIO_DISABLE_DEMO_USER"));
            if (!disableDemo) {
                String demoHash = AuthUtil.hashPassword("Demo@1234");
                try (PreparedStatement ups = conn.prepareStatement(
                        "INSERT OR IGNORE INTO users (id, username, display_name, role, password_hash, created_at) VALUES (1, 'arstudio-team', 'AR Studio Workspace', 'Designer', ?, ?)")) {
                    ups.setString(1, demoHash);
                    ups.setLong(2, System.currentTimeMillis());
                    ups.executeUpdate();
                }
                try (PreparedStatement ups = conn.prepareStatement(
                        "UPDATE users SET password_hash = ? WHERE id = 1 AND (password_hash IS NULL OR password_hash = '')")) {
                    ups.setString(1, demoHash);
                    ups.executeUpdate();
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to initialize SQLite schema: " + e.getMessage(), e);
        }
        seedCatalogJdbc();
        importFallbackStoreIntoJdbcIfNeeded();
        seedDefaultProjectAndSceneIfEmpty();
    }

    private void addColumnIfMissing(Connection conn, String table, String column, String definition) throws SQLException {
        boolean exists = false;
        try (Statement info = conn.createStatement();
             ResultSet rs = info.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    exists = true;
                    break;
                }
            }
        }
        if (!exists) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            }
        }
    }

    /** Creates a consistent online backup copy of the active SQLite database or store file. */
    public synchronized void createDatabaseBackup(Path destFile) throws BackendDatabaseException {
        try {
            if (destFile.getParent() != null) Files.createDirectories(destFile.getParent());
            if (!jdbcAvailable) {
                persistFallbackStore();
                Path storeDest = destFile.toString().endsWith(".store")
                        ? destFile
                        : Path.of(destFile.toAbsolutePath() + ".store");
                Files.copy(fallbackFile, storeDest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return;
            }
            Files.deleteIfExists(destFile);
            String escapedPath = destFile.toAbsolutePath().toString().replace("'", "''");
            try (Connection conn = openJdbcConnection(); Statement stmt = conn.createStatement()) {
                stmt.execute("VACUUM INTO '" + escapedPath + "'");
            }
        } catch (Exception e) {
            throw new BackendDatabaseException("Failed to create database backup: " + e.getMessage(), e);
        }
    }

    private Connection openJdbcConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement pragma = conn.createStatement()) {
            pragma.execute("PRAGMA foreign_keys = ON;");
        }
        return conn;
    }

    private void seedCatalogCache() {
        catalogCache.clear();
        catalogCache.add(entry(1, "CUBE", "3D Cube", "Primitives", "0.32m Geometric Cube", "#0ea5e9", new PrimitiveGeometry("3D Cube", 12, 0.32f)));
        catalogCache.add(entry(2, "SPHERE", "3D Sphere", "Primitives", "Radius 0.18m Specular Sphere", "#e11d48", new PrimitiveGeometry("3D Sphere", 512, 0.36f)));
        catalogCache.add(entry(3, "CYLINDER", "3D Cylinder", "Primitives", "Symmetric Cylinder", "#10b981", new PrimitiveGeometry("3D Cylinder", 128, 0.28f)));
        catalogCache.add(entry(4, "CONE", "3D Cone", "Primitives", "Tapered Geometric Cone", "#f59e0b", new PrimitiveGeometry("3D Cone", 96, 0.28f)));

        catalogCache.add(entry(5, "CHAIR", "Modern Chair", "Furniture", "Seat + Backrest + 4 Turned Legs", "#334155", compound("Chair", 280, 0.38f)));
        catalogCache.add(entry(6, "TABLE", "Study Table", "Furniture", "Desktop + Apron + 4 Posts", "#b45309", compound("Table", 320, 0.50f)));
        catalogCache.add(entry(7, "BED", "Double Bed", "Furniture", "Frame + Mattress + Headboard + Pillows", "#475569", compound("Bed", 420, 1.40f)));
        catalogCache.add(entry(8, "SOFA", "Lounge Sofa", "Furniture", "3-Seater Cushioned Sofa + Armrests", "#0f766e", compound("Sofa", 460, 1.10f)));
        catalogCache.add(entry(9, "WARDROBE", "Wardrobe Closet", "Furniture", "Tall Double-Door Storage Wardrobe", "#78350f", compound("Wardrobe", 240, 1.35f)));
        catalogCache.add(entry(10, "CABINET", "Side Cabinet", "Furniture", "Credenza Cabinet with Doors", "#92400e", compound("Cabinet", 210, 0.65f)));
        catalogCache.add(entry(11, "SHELF", "Book Shelf", "Furniture", "4-Tier Open Shelving Unit", "#a16207", compound("Shelf", 260, 0.72f)));

        catalogCache.add(entry(12, "DOOR", "Room Door", "Interior", "Framed Interior Swing Door", "#854d0e", compound("Door", 180, 0.90f)));
        catalogCache.add(entry(13, "WINDOW", "Glass Window", "Interior", "Framed Transparent Glass Window", "#38bdf8", compound("Window", 160, 0.60f)));
        catalogCache.add(entry(14, "RUG", "Area Rug", "Interior", "Woven Floor Rug Pad", "#6366f1", new PrimitiveGeometry("Area Rug", 12, 0.85f)));

        catalogCache.add(entry(15, "PLANT", "Potted Plant", "Decorations", "Ceramic Planter + Stem + Canopy", "#16a34a", compound("Plant", 680, 0.35f)));
        catalogCache.add(entry(16, "LAMP", "Floor Lamp", "Decorations", "Standing Lamp Base + Pole + Shade", "#fbbf24", compound("Lamp", 300, 0.32f)));
    }

    private CompoundGeometry compound(String name, int tris, float size) {
        CompoundGeometry g = new CompoundGeometry(name, tris);
        g.addSubComponent(new PrimitiveGeometry(name + " Core", tris / 2, size));
        g.addSubComponent(new PrimitiveGeometry(name + " Trim", tris / 2, size * 0.5f));
        return g;
    }

    private CatalogObjectEntity entry(long id, String type, String name, String category, String desc,
                                      String color, ARGeometry geometry) {
        return new CatalogObjectEntity(
                id, name, type, category, desc, color,
                geometry.getTriangleCount(), geometry.isCompoundModel(), geometry.getPhysicalBoundingVolume()
        );
    }

    private void seedCatalogJdbc() {
        String sql = "INSERT OR REPLACE INTO object_catalog " +
                "(id, object_name, object_type, category, description, default_color, triangles, compound, bounding_volume_m3) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            for (CatalogObjectEntity c : catalogCache) {
                ps.setLong(1, c.getId());
                ps.setString(2, c.getObjectName());
                ps.setString(3, c.getObjectType());
                ps.setString(4, c.getCategory());
                ps.setString(5, c.getDescription());
                ps.setString(6, c.getDefaultColor());
                ps.setInt(7, c.getTriangles());
                ps.setInt(8, c.isCompound() ? 1 : 0);
                ps.setFloat(9, c.getBoundingVolumeM3());
                ps.executeUpdate();
            }
        } catch (SQLException ignored) {
        }
    }

    private void seedDefaultProjectAndSceneIfEmpty() {
        synchronized (this) {
            try {
                if (countProjects() == 0) {
                    long now = System.currentTimeMillis();
                    saveProject(new ProjectEntity(
                            0, 1L, "Modern Study Workspace",
                            "Starter furniture & interior design workspace",
                            6.0f, 5.0f, 3.0f, "#1e293b", "#334155", "", now, now
                    ));
                }
                if (count() == 0) {
                    long now = System.currentTimeMillis();
                    List<PlacedObjectEntity> demoObjects = List.of(
                            new PlacedObjectEntity(0, 0, "TABLE", "Study Table", 0.0f, 0.0f, -0.35f, 0f, 0f, 0f, 1.0f, 1.0f, 1.0f, "#b45309"),
                            new PlacedObjectEntity(0, 0, "CHAIR", "Desk Chair", -0.55f, 0.0f, -0.35f, 0f, 35f, 0f, 1.0f, 1.0f, 1.0f, "#334155"),
                            new PlacedObjectEntity(0, 0, "PLANT", "Corner Plant", 0.70f, 0.0f, -0.45f, 0f, 0f, 0f, 0.9f, 0.9f, 0.9f, "#16a34a")
                    );
                    saveScene(new SceneEntity(0, 1L, "Demo Study Workspace",
                            "Starter 3D arrangement with Table, Chair, and Plant", "Web-AR", "{}", now, now, demoObjects));
                }
            } catch (BackendDatabaseException ignored) {
            }
        }
    }

    // ==================== VALIDATION ====================

    private void validateSceneInput(SceneEntity scene) throws BackendDatabaseException {
        if (scene == null || scene.getSceneName() == null || scene.getSceneName().isBlank()) {
            throw new BackendDatabaseException("Scene name must not be empty");
        }
        if (scene.getSceneName().trim().length() > 120) {
            throw new BackendDatabaseException("Scene name must be 120 characters or fewer");
        }
        for (PlacedObjectEntity obj : scene.getObjects()) {
            if (!VALID_OBJECT_TYPES.contains(obj.getObjectType())) {
                throw new BackendDatabaseException("Unsupported objectType: " + obj.getObjectType());
            }
        }
    }

    private void validateProjectInput(ProjectEntity p) throws BackendDatabaseException {
        if (p == null || p.getProjectName() == null || p.getProjectName().isBlank()) {
            throw new BackendDatabaseException("Project name must not be empty");
        }
        if (p.getProjectName().trim().length() > 120) {
            throw new BackendDatabaseException("Project name must be 120 characters or fewer");
        }
    }

    // ==================== SCENES ====================

    @Override
    public synchronized SceneEntity saveScene(SceneEntity scene) throws BackendDatabaseException {
        validateSceneInput(scene);
        if (jdbcAvailable) {
            return saveSceneJdbc(scene);
        }
        long id = scene.getId() > 0 ? scene.getId() : sceneSeq.getAndIncrement();
        long now = System.currentTimeMillis();
        long created = scene.getCreatedAt() > 0 ? scene.getCreatedAt() : now;
        long projectId = scene.getProjectId() > 0 ? scene.getProjectId() : 1L;
        if (!projectStore.containsKey(projectId)) {
            throw new BackendDatabaseException("Referenced project not found: " + projectId);
        }
        List<PlacedObjectEntity> persistedObjects = copyObjectsForScene(id, scene.getObjects());
        SceneEntity persisted = new SceneEntity(
                id, projectId, scene.getSceneName().trim(), scene.getDescription(),
                scene.getPlatform(), scene.getRoomConfigJson(), created, now, persistedObjects
        );
        sceneStore.put(id, persisted);
        persistFallbackStore();
        return persisted;
    }

    @Override
    public synchronized SceneEntity updateScene(long id, SceneEntity scene) throws BackendDatabaseException {
        if (id <= 0) throw new BackendDatabaseException("Invalid scene id");
        validateSceneInput(scene);
        if (jdbcAvailable) {
            return updateSceneJdbc(id, scene);
        }
        SceneEntity existing = sceneStore.get(id);
        if (existing == null) return null;
        long now = System.currentTimeMillis();
        List<PlacedObjectEntity> updatedObjects = copyObjectsForScene(id, scene.getObjects());
        SceneEntity updated = new SceneEntity(
                id,
                scene.getProjectId() > 0 ? scene.getProjectId() : existing.getProjectId(),
                scene.getSceneName().trim(),
                scene.getDescription(),
                scene.getPlatform(),
                scene.getRoomConfigJson(),
                existing.getCreatedAt(),
                now,
                updatedObjects
        );
        sceneStore.put(id, updated);
        persistFallbackStore();
        return updated;
    }

    private List<PlacedObjectEntity> copyObjectsForScene(long sceneId, List<PlacedObjectEntity> objects) {
        List<PlacedObjectEntity> list = new ArrayList<>();
        for (PlacedObjectEntity obj : objects) {
            long objId = objectSeq.getAndIncrement();
            list.add(new PlacedObjectEntity(
                    objId, sceneId, obj.getObjectType(), obj.getObjectName(),
                    obj.getPosX(), obj.getPosY(), obj.getPosZ(),
                    obj.getRotX(), obj.getRotY(), obj.getRotZ(),
                    obj.getScaleX(), obj.getScaleY(), obj.getScaleZ(),
                    obj.getMaterialColor(), obj.getRoughness(), obj.getMetalness(),
                    obj.getOpacity(), obj.getMaterialPreset(), obj.getParentUid(), obj.getAssetId()
            ));
        }
        return list;
    }

    private SceneEntity saveSceneJdbc(SceneEntity scene) throws BackendDatabaseException {
        String insertScene = "INSERT INTO scenes (project_id, scene_name, description, platform, room_config_json, created_at, updated_at, object_count) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = openJdbcConnection()) {
            conn.setAutoCommit(false);
            try {
                long now = System.currentTimeMillis();
                long created = scene.getCreatedAt() > 0 ? scene.getCreatedAt() : now;
                long sceneId;
                try (PreparedStatement ps = conn.prepareStatement(insertScene, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, scene.getProjectId());
                    ps.setString(2, scene.getSceneName().trim());
                    ps.setString(3, scene.getDescription());
                    ps.setString(4, scene.getPlatform());
                    ps.setString(5, scene.getRoomConfigJson());
                    ps.setLong(6, created);
                    ps.setLong(7, now);
                    ps.setInt(8, scene.getObjectCount());
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) throw new BackendDatabaseException("No primary key returned for inserted scene");
                        sceneId = keys.getLong(1);
                    }
                }
                List<PlacedObjectEntity> savedObjects = insertObjectsJdbc(conn, sceneId, scene.getObjects());
                conn.commit();
                return new SceneEntity(sceneId, scene.getProjectId(), scene.getSceneName().trim(), scene.getDescription(),
                        scene.getPlatform(), scene.getRoomConfigJson(), created, now, savedObjects);
            } catch (SQLException e) {
                conn.rollback();
                throw new BackendDatabaseException("JDBC transaction rolled back: " + e.getMessage(), e);
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Database connection failed: " + e.getMessage(), e);
        }
    }

    private SceneEntity updateSceneJdbc(long sceneId, SceneEntity scene) throws BackendDatabaseException {
        String checkSql = "SELECT created_at, project_id FROM scenes WHERE id = ?";
        String updateSql = "UPDATE scenes SET project_id = ?, scene_name = ?, description = ?, platform = ?, room_config_json = ?, updated_at = ?, object_count = ? WHERE id = ?";
        String deleteObjsSql = "DELETE FROM scene_objects WHERE scene_id = ?";

        try (Connection conn = openJdbcConnection()) {
            conn.setAutoCommit(false);
            try {
                long createdAt;
                long existingProjId;
                try (PreparedStatement check = conn.prepareStatement(checkSql)) {
                    check.setLong(1, sceneId);
                    try (ResultSet rs = check.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return null;
                        }
                        createdAt = rs.getLong("created_at");
                        existingProjId = rs.getLong("project_id");
                    }
                }
                long now = System.currentTimeMillis();
                long projId = scene.getProjectId() > 0 ? scene.getProjectId() : existingProjId;
                try (PreparedStatement upd = conn.prepareStatement(updateSql)) {
                    upd.setLong(1, projId);
                    upd.setString(2, scene.getSceneName().trim());
                    upd.setString(3, scene.getDescription());
                    upd.setString(4, scene.getPlatform());
                    upd.setString(5, scene.getRoomConfigJson());
                    upd.setLong(6, now);
                    upd.setInt(7, scene.getObjectCount());
                    upd.setLong(8, sceneId);
                    upd.executeUpdate();
                }
                try (PreparedStatement del = conn.prepareStatement(deleteObjsSql)) {
                    del.setLong(1, sceneId);
                    del.executeUpdate();
                }
                List<PlacedObjectEntity> savedObjects = insertObjectsJdbc(conn, sceneId, scene.getObjects());
                conn.commit();
                return new SceneEntity(sceneId, projId, scene.getSceneName().trim(), scene.getDescription(),
                        scene.getPlatform(), scene.getRoomConfigJson(), createdAt, now, savedObjects);
            } catch (SQLException e) {
                conn.rollback();
                throw new BackendDatabaseException("JDBC update rolled back: " + e.getMessage(), e);
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Database connection failed: " + e.getMessage(), e);
        }
    }

    private List<PlacedObjectEntity> insertObjectsJdbc(Connection conn, long sceneId,
                                                     List<PlacedObjectEntity> objects) throws SQLException {
        String insertObj = "INSERT INTO scene_objects " +
                "(scene_id, object_type, object_name, position_x, position_y, position_z, " +
                "rotation_x, rotation_y, rotation_z, scale_x, scale_y, scale_z, material_color, " +
                "roughness, metalness, opacity, material_preset, parent_uid, asset_id) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        List<PlacedObjectEntity> savedObjects = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(insertObj, Statement.RETURN_GENERATED_KEYS)) {
            for (PlacedObjectEntity obj : objects) {
                ps.setLong(1, sceneId);
                ps.setString(2, obj.getObjectType());
                ps.setString(3, obj.getObjectName());
                ps.setFloat(4, obj.getPosX());
                ps.setFloat(5, obj.getPosY());
                ps.setFloat(6, obj.getPosZ());
                ps.setFloat(7, obj.getRotX());
                ps.setFloat(8, obj.getRotY());
                ps.setFloat(9, obj.getRotZ());
                ps.setFloat(10, obj.getScaleX());
                ps.setFloat(11, obj.getScaleY());
                ps.setFloat(12, obj.getScaleZ());
                ps.setString(13, obj.getMaterialColor());
                ps.setFloat(14, obj.getRoughness());
                ps.setFloat(15, obj.getMetalness());
                ps.setFloat(16, obj.getOpacity());
                ps.setString(17, obj.getMaterialPreset());
                ps.setString(18, obj.getParentUid());
                ps.setLong(19, obj.getAssetId());
                ps.executeUpdate();
                try (ResultSet objKeys = ps.getGeneratedKeys()) {
                    long objId = objKeys.next() ? objKeys.getLong(1) : 0;
                    savedObjects.add(new PlacedObjectEntity(
                            objId, sceneId, obj.getObjectType(), obj.getObjectName(),
                            obj.getPosX(), obj.getPosY(), obj.getPosZ(),
                            obj.getRotX(), obj.getRotY(), obj.getRotZ(),
                            obj.getScaleX(), obj.getScaleY(), obj.getScaleZ(),
                            obj.getMaterialColor(), obj.getRoughness(), obj.getMetalness(),
                            obj.getOpacity(), obj.getMaterialPreset(), obj.getParentUid(), obj.getAssetId()
                    ));
                }
            }
        }
        return savedObjects;
    }

    @Override
    public synchronized SceneEntity findById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) {
            return sceneStore.get(id);
        }
        String sql = "SELECT id, project_id, scene_name, description, platform, room_config_json, created_at, updated_at FROM scenes WHERE id = ?";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new SceneEntity(
                            rs.getLong("id"),
                            rs.getLong("project_id"),
                            rs.getString("scene_name"),
                            rs.getString("description"),
                            rs.getString("platform"),
                            rs.getString("room_config_json"),
                            rs.getLong("created_at"),
                            rs.getLong("updated_at"),
                            fetchObjectsJdbc(conn, id)
                    );
                }
                return null;
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to fetch scene " + id, e);
        }
    }

    @Override
    public synchronized List<SceneEntity> findAll() throws BackendDatabaseException {
        return findByProjectId(0);
    }

    @Override
    public synchronized List<SceneEntity> findByProjectId(long projectId) throws BackendDatabaseException {
        if (!jdbcAvailable) {
            List<SceneEntity> list = new ArrayList<>();
            for (SceneEntity s : sceneStore.values()) {
                if (projectId <= 0 || s.getProjectId() == projectId) list.add(s);
            }
            list.sort(Comparator.comparingLong(SceneEntity::getUpdatedAt).reversed());
            return list;
        }
        List<SceneEntity> result = new ArrayList<>();
        String sql = projectId > 0
                ? "SELECT id, project_id, scene_name, description, platform, room_config_json, created_at, updated_at FROM scenes WHERE project_id = ? ORDER BY updated_at DESC"
                : "SELECT id, project_id, scene_name, description, platform, room_config_json, created_at, updated_at FROM scenes ORDER BY updated_at DESC";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (projectId > 0) ps.setLong(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long id = rs.getLong("id");
                    result.add(new SceneEntity(
                            id,
                            rs.getLong("project_id"),
                            rs.getString("scene_name"),
                            rs.getString("description"),
                            rs.getString("platform"),
                            rs.getString("room_config_json"),
                            rs.getLong("created_at"),
                            rs.getLong("updated_at"),
                            fetchObjectsJdbc(conn, id)
                    ));
                }
            }
            return result;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to list scenes", e);
        }
    }

    private List<PlacedObjectEntity> fetchObjectsJdbc(Connection conn, long sceneId) throws SQLException {
        List<PlacedObjectEntity> items = new ArrayList<>();
        String sql = "SELECT id, object_type, object_name, position_x, position_y, position_z, " +
                "rotation_x, rotation_y, rotation_z, scale_x, scale_y, scale_z, material_color, " +
                "roughness, metalness, opacity, material_preset, parent_uid, asset_id " +
                "FROM scene_objects WHERE scene_id = ? ORDER BY id ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, sceneId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(new PlacedObjectEntity(
                            rs.getLong("id"),
                            sceneId,
                            rs.getString("object_type"),
                            rs.getString("object_name"),
                            rs.getFloat("position_x"),
                            rs.getFloat("position_y"),
                            rs.getFloat("position_z"),
                            rs.getFloat("rotation_x"),
                            rs.getFloat("rotation_y"),
                            rs.getFloat("rotation_z"),
                            rs.getFloat("scale_x"),
                            rs.getFloat("scale_y"),
                            rs.getFloat("scale_z"),
                            rs.getString("material_color"),
                            rs.getFloat("roughness"),
                            rs.getFloat("metalness"),
                            rs.getFloat("opacity"),
                            rs.getString("material_preset"),
                            rs.getString("parent_uid"),
                            rs.getLong("asset_id")
                    ));
                }
            }
        }
        return items;
    }

    @Override
    public synchronized boolean deleteById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) {
            boolean removed = sceneStore.remove(id) != null;
            if (removed) persistFallbackStore();
            return removed;
        }
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM scenes WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to delete scene " + id, e);
        }
    }

    @Override
    public synchronized int count() throws BackendDatabaseException {
        if (!jdbcAvailable) return sceneStore.size();
        try (Connection conn = openJdbcConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM scenes")) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to count scenes", e);
        }
    }

    // ==================== PROJECTS ====================

    @Override
    public synchronized ProjectEntity saveProject(ProjectEntity p) throws BackendDatabaseException {
        validateProjectInput(p);
        long now = System.currentTimeMillis();
        long created = p.getCreatedAt() > 0 ? p.getCreatedAt() : now;
        if (!jdbcAvailable) {
            long id = p.getId() > 0 ? p.getId() : projectSeq.getAndIncrement();
            ProjectEntity saved = new ProjectEntity(
                    id, p.getUserId(), p.getProjectName().trim(), p.getDescription(),
                    p.getRoomWidth(), p.getRoomLength(), p.getRoomHeight(),
                    p.getWallColor(), p.getFloorColor(), p.getThumbnailData(), created, now
            );
            projectStore.put(id, saved);
            persistFallbackStore();
            return saved;
        }
        String sql = "INSERT INTO projects (user_id, project_name, description, room_width, room_length, room_height, wall_color, floor_color, thumbnail_data, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, p.getUserId());
            ps.setString(2, p.getProjectName().trim());
            ps.setString(3, p.getDescription());
            ps.setFloat(4, p.getRoomWidth());
            ps.setFloat(5, p.getRoomLength());
            ps.setFloat(6, p.getRoomHeight());
            ps.setString(7, p.getWallColor());
            ps.setString(8, p.getFloorColor());
            ps.setString(9, p.getThumbnailData());
            ps.setLong(10, created);
            ps.setLong(11, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                long id = keys.next() ? keys.getLong(1) : 1L;
                return new ProjectEntity(id, p.getUserId(), p.getProjectName().trim(), p.getDescription(),
                        p.getRoomWidth(), p.getRoomLength(), p.getRoomHeight(),
                        p.getWallColor(), p.getFloorColor(), p.getThumbnailData(), created, now);
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to save project", e);
        }
    }

    @Override
    public synchronized ProjectEntity updateProject(long id, ProjectEntity p) throws BackendDatabaseException {
        if (id <= 0) throw new BackendDatabaseException("Invalid project id");
        validateProjectInput(p);
        long now = System.currentTimeMillis();
        if (!jdbcAvailable) {
            ProjectEntity existing = projectStore.get(id);
            if (existing == null) return null;
            String thumb = p.getThumbnailData().isBlank() ? existing.getThumbnailData() : p.getThumbnailData();
            ProjectEntity updated = new ProjectEntity(
                    id, existing.getUserId(), p.getProjectName().trim(), p.getDescription(),
                    p.getRoomWidth(), p.getRoomLength(), p.getRoomHeight(),
                    p.getWallColor(), p.getFloorColor(), thumb, existing.getCreatedAt(), now
            );
            projectStore.put(id, updated);
            persistFallbackStore();
            return updated;
        }
        ProjectEntity existing = findProjectById(id);
        if (existing == null) return null;
        String thumb = p.getThumbnailData().isBlank() ? existing.getThumbnailData() : p.getThumbnailData();
        String sql = "UPDATE projects SET project_name=?, description=?, room_width=?, room_length=?, room_height=?, wall_color=?, floor_color=?, thumbnail_data=?, updated_at=? WHERE id=?";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, p.getProjectName().trim());
            ps.setString(2, p.getDescription());
            ps.setFloat(3, p.getRoomWidth());
            ps.setFloat(4, p.getRoomLength());
            ps.setFloat(5, p.getRoomHeight());
            ps.setString(6, p.getWallColor());
            ps.setString(7, p.getFloorColor());
            ps.setString(8, thumb);
            ps.setLong(9, now);
            ps.setLong(10, id);
            ps.executeUpdate();
            return findProjectById(id);
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to update project " + id, e);
        }
    }

    @Override
    public synchronized ProjectEntity findProjectById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) return projectStore.get(id);
        String sql = "SELECT * FROM projects WHERE id = ?";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapProjectRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to find project " + id, e);
        }
    }

    @Override
    public synchronized List<ProjectEntity> listProjects(String query, String sort) throws BackendDatabaseException {
        return listProjectsForUser(0L, query, sort);
    }

    @Override
    public synchronized List<ProjectEntity> listProjectsForUser(long userId, String query, String sort) throws BackendDatabaseException {
        List<ProjectEntity> list = new ArrayList<>();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (!jdbcAvailable) {
            for (ProjectEntity p : projectStore.values()) {
                if (userId > 0 && p.getUserId() != userId) continue;
                if (q.isEmpty() || p.getProjectName().toLowerCase(Locale.ROOT).contains(q)
                        || p.getDescription().toLowerCase(Locale.ROOT).contains(q)) {
                    list.add(p);
                }
            }
        } else {
            String sql = userId > 0 ? "SELECT * FROM projects WHERE user_id = ?" : "SELECT * FROM projects";
            try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
                if (userId > 0) ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ProjectEntity p = mapProjectRow(rs);
                        if (q.isEmpty() || p.getProjectName().toLowerCase(Locale.ROOT).contains(q)
                                || p.getDescription().toLowerCase(Locale.ROOT).contains(q)) {
                            list.add(p);
                        }
                    }
                }
            } catch (SQLException e) {
                throw new BackendDatabaseException("Failed to list projects", e);
            }
        }
        if ("name".equalsIgnoreCase(sort)) {
            list.sort(Comparator.comparing(p -> p.getProjectName().toLowerCase(Locale.ROOT)));
        } else {
            list.sort(Comparator.comparingLong(ProjectEntity::getUpdatedAt).reversed());
        }
        return list;
    }

    // ==================== USERS & SESSIONS ====================

    private void seedDefaultUserIfMissing() {
        if (!userStore.containsKey(1L)) {
            long now = System.currentTimeMillis();
            userStore.put(1L, new UserEntity(1L, "arstudio-team", "AR Studio Workspace", "Designer",
                    AuthUtil.hashPassword("Demo@1234"), now));
            try { persistFallbackStore(); } catch (BackendDatabaseException ignored) {}
        }
    }

    @Override
    public synchronized UserEntity registerUser(String username, String displayName, String passwordHash) throws BackendDatabaseException {
        String cleanUser = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (!cleanUser.matches("^[a-z0-9._-]{3,40}$")) {
            throw new BackendDatabaseException("Username must be 3-40 chars (letters, digits, ., _, -)");
        }
        String cleanDisplay = (displayName == null || displayName.isBlank()) ? cleanUser : displayName.trim();
        if (findUserByUsername(cleanUser) != null) {
            throw new BackendDatabaseException("Username already exists: " + cleanUser);
        }
        long now = System.currentTimeMillis();
        UserEntity created;
        if (!jdbcAvailable) {
            long id = userSeq.getAndIncrement();
            created = new UserEntity(id, cleanUser, cleanDisplay, "Designer", passwordHash, now);
            userStore.put(id, created);
            persistFallbackStore();
        } else {
            String sql = "INSERT INTO users (username, display_name, role, password_hash, created_at) VALUES (?, ?, 'Designer', ?, ?)";
            try (Connection conn = openJdbcConnection();
                 PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, cleanUser);
                ps.setString(2, cleanDisplay);
                ps.setString(3, passwordHash);
                ps.setLong(4, now);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    long id = keys.next() ? keys.getLong(1) : 2L;
                    created = new UserEntity(id, cleanUser, cleanDisplay, "Designer", passwordHash, now);
                }
            } catch (SQLException e) {
                throw new BackendDatabaseException("Failed to register user: " + e.getMessage(), e);
            }
        }
        // Provision an empty starter workspace project for newly registered users
        saveProject(new ProjectEntity(0, created.getId(), cleanDisplay + "'s Workspace",
                "Starter 3D workspace", 6.0f, 5.0f, 3.0f, "#1e293b", "#334155", "", now, now));
        return created;
    }

    @Override
    public synchronized UserEntity findUserByUsername(String username) throws BackendDatabaseException {
        if (username == null || username.isBlank()) return null;
        String clean = username.trim().toLowerCase(Locale.ROOT);
        if (!jdbcAvailable) {
            return userStore.values().stream()
                    .filter(u -> u.getUsername().equalsIgnoreCase(clean))
                    .findFirst().orElse(null);
        }
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM users WHERE LOWER(username) = ?")) {
            ps.setString(1, clean);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapUserRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to lookup user", e);
        }
    }

    @Override
    public synchronized UserEntity findUserById(long id) throws BackendDatabaseException {
        if (id <= 0) return null;
        if (!jdbcAvailable) return userStore.get(id);
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM users WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapUserRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to find user by id", e);
        }
    }

    @Override
    public synchronized void createSession(String tokenHash, long userId, long expiresAt) throws BackendDatabaseException {
        long now = System.currentTimeMillis();
        if (!jdbcAvailable) {
            sessionStore.put(tokenHash, new long[]{userId, expiresAt, now});
            persistFallbackStore();
            return;
        }
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT OR REPLACE INTO sessions (token_hash, user_id, expires_at, created_at) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, tokenHash);
            ps.setLong(2, userId);
            ps.setLong(3, expiresAt);
            ps.setLong(4, now);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to create session", e);
        }
    }

    @Override
    public synchronized UserEntity findUserBySessionTokenHash(String tokenHash) throws BackendDatabaseException {
        if (tokenHash == null || tokenHash.isBlank()) return null;
        long now = System.currentTimeMillis();
        if (!jdbcAvailable) {
            long[] meta = sessionStore.get(tokenHash);
            if (meta == null || meta[1] <= now) {
                if (meta != null) {
                    sessionStore.remove(tokenHash);
                    persistFallbackStore();
                }
                return null;
            }
            return userStore.get(meta[0]);
        }
        String sql = "SELECT u.*, s.expires_at FROM sessions s JOIN users u ON u.id = s.user_id WHERE s.token_hash = ?";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tokenHash);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                if (rs.getLong("expires_at") <= now) {
                    deleteSession(tokenHash);
                    return null;
                }
                return mapUserRow(rs);
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to verify session", e);
        }
    }

    @Override
    public synchronized void deleteSession(String tokenHash) throws BackendDatabaseException {
        if (tokenHash == null || tokenHash.isBlank()) return;
        if (!jdbcAvailable) {
            if (sessionStore.remove(tokenHash) != null) persistFallbackStore();
            return;
        }
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM sessions WHERE token_hash = ?")) {
            ps.setString(1, tokenHash);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to delete session", e);
        }
    }

    private UserEntity mapUserRow(ResultSet rs) throws SQLException {
        return new UserEntity(
                rs.getLong("id"), rs.getString("username"), rs.getString("display_name"),
                rs.getString("role"), rs.getString("password_hash"), rs.getLong("created_at")
        );
    }

    @Override
    public synchronized ProjectEntity duplicateProject(long id) throws BackendDatabaseException {
        ProjectEntity src = findProjectById(id);
        if (src == null) return null;
        long now = System.currentTimeMillis();
        ProjectEntity copy = saveProject(new ProjectEntity(
                0, src.getUserId(), src.getProjectName() + " (Copy)", src.getDescription(),
                src.getRoomWidth(), src.getRoomLength(), src.getRoomHeight(),
                src.getWallColor(), src.getFloorColor(), src.getThumbnailData(), now, now
        ));
        for (SceneEntity s : findByProjectId(id)) {
            saveScene(new SceneEntity(
                    0, copy.getId(), s.getSceneName(), s.getDescription(),
                    s.getPlatform(), s.getRoomConfigJson(), now, now, s.getObjects()
            ));
        }
        return copy;
    }

    @Override
    public synchronized boolean deleteProjectById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) {
            boolean removed = projectStore.remove(id) != null;
            if (removed) {
                sceneStore.values().removeIf(s -> s.getProjectId() == id);
                versionStore.values().removeIf(v -> v.getProjectId() == id);
                assetStore.values().removeIf(a -> a.getProjectId() == id);
                persistFallbackStore();
            }
            return removed;
        }
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM projects WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to delete project " + id, e);
        }
    }

    @Override
    public synchronized int countProjects() throws BackendDatabaseException {
        if (!jdbcAvailable) return projectStore.size();
        try (Connection conn = openJdbcConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM projects")) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to count projects", e);
        }
    }

    private ProjectEntity mapProjectRow(ResultSet rs) throws SQLException {
        return new ProjectEntity(
                rs.getLong("id"),
                rs.getLong("user_id"),
                rs.getString("project_name"),
                rs.getString("description"),
                rs.getFloat("room_width"),
                rs.getFloat("room_length"),
                rs.getFloat("room_height"),
                rs.getString("wall_color"),
                rs.getString("floor_color"),
                rs.getString("thumbnail_data"),
                rs.getLong("created_at"),
                rs.getLong("updated_at")
        );
    }

    // ==================== PROJECT VERSIONS ====================

    @Override
    public synchronized ProjectVersionEntity saveVersion(long projectId, String label, String snapshotJson)
            throws BackendDatabaseException {
        if (projectId <= 0) throw new BackendDatabaseException("Invalid projectId");
        if (snapshotJson == null || snapshotJson.isBlank()) {
            throw new BackendDatabaseException("Snapshot JSON cannot be empty");
        }
        int nextVer = listVersions(projectId).stream()
                .mapToInt(ProjectVersionEntity::getVersionNumber)
                .max().orElse(0) + 1;
        long now = System.currentTimeMillis();

        if (!jdbcAvailable) {
            if (!projectStore.containsKey(projectId)) {
                throw new BackendDatabaseException("Referenced project not found: " + projectId);
            }
            long id = versionSeq.getAndIncrement();
            ProjectVersionEntity v = new ProjectVersionEntity(id, projectId, nextVer, label, snapshotJson, now);
            versionStore.put(id, v);
            persistFallbackStore();
            return v;
        }
        String sql = "INSERT INTO project_versions (project_id, version_number, label, snapshot_json, created_at) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, projectId);
            ps.setInt(2, nextVer);
            ps.setString(3, label == null || label.isBlank() ? "Snapshot v" + nextVer : label.trim());
            ps.setString(4, snapshotJson);
            ps.setLong(5, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                long id = keys.next() ? keys.getLong(1) : 1L;
                return new ProjectVersionEntity(id, projectId, nextVer, label, snapshotJson, now);
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to save project version", e);
        }
    }

    @Override
    public synchronized List<ProjectVersionEntity> listVersions(long projectId) throws BackendDatabaseException {
        List<ProjectVersionEntity> out = new ArrayList<>();
        if (!jdbcAvailable) {
            for (ProjectVersionEntity v : versionStore.values()) {
                if (projectId <= 0 || v.getProjectId() == projectId) out.add(v);
            }
            out.sort(Comparator.comparingInt(ProjectVersionEntity::getVersionNumber).reversed());
            return out;
        }
        String sql = projectId > 0
                ? "SELECT * FROM project_versions WHERE project_id = ? ORDER BY version_number DESC"
                : "SELECT * FROM project_versions ORDER BY created_at DESC";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (projectId > 0) ps.setLong(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new ProjectVersionEntity(
                            rs.getLong("id"), rs.getLong("project_id"),
                            rs.getInt("version_number"), rs.getString("label"),
                            rs.getString("snapshot_json"), rs.getLong("created_at")
                    ));
                }
            }
            return out;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to list versions", e);
        }
    }

    @Override
    public synchronized ProjectVersionEntity findVersionById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) return versionStore.get(id);
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM project_versions WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new ProjectVersionEntity(
                            rs.getLong("id"), rs.getLong("project_id"),
                            rs.getInt("version_number"), rs.getString("label"),
                            rs.getString("snapshot_json"), rs.getLong("created_at")
                    );
                }
                return null;
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to fetch version", e);
        }
    }

    @Override
    public synchronized boolean deleteVersionById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) {
            boolean removed = versionStore.remove(id) != null;
            if (removed) persistFallbackStore();
            return removed;
        }
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM project_versions WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to delete version", e);
        }
    }

    // ==================== ASSETS ====================

    @Override
    public synchronized AssetEntity saveAsset(AssetEntity asset) throws BackendDatabaseException {
        if (asset == null || asset.getAssetName() == null || asset.getAssetName().isBlank()) {
            throw new BackendDatabaseException("Asset name is required");
        }
        long now = asset.getCreatedAt() > 0 ? asset.getCreatedAt() : System.currentTimeMillis();
        if (!jdbcAvailable) {
            long pid = asset.getProjectId() > 0 ? asset.getProjectId() : 1L;
            if (!projectStore.containsKey(pid)) {
                throw new BackendDatabaseException("Referenced project not found: " + pid);
            }
            long id = assetSeq.getAndIncrement();
            AssetEntity saved = new AssetEntity(
                    id, pid, asset.getAssetName().trim(),
                    asset.getFileName(), asset.getMimeType(), asset.getFileSize(),
                    asset.getStoragePath(), now
            );
            assetStore.put(id, saved);
            persistFallbackStore();
            return saved;
        }
        String sql = "INSERT INTO assets (project_id, asset_name, file_name, mime_type, file_size, storage_path, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, asset.getProjectId());
            ps.setString(2, asset.getAssetName().trim());
            ps.setString(3, asset.getFileName());
            ps.setString(4, asset.getMimeType());
            ps.setLong(5, asset.getFileSize());
            ps.setString(6, asset.getStoragePath());
            ps.setLong(7, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                long id = keys.next() ? keys.getLong(1) : 1L;
                return new AssetEntity(id, asset.getProjectId(), asset.getAssetName().trim(),
                        asset.getFileName(), asset.getMimeType(), asset.getFileSize(), asset.getStoragePath(), now);
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to save asset", e);
        }
    }

    @Override
    public synchronized List<AssetEntity> listAssets(long projectId) throws BackendDatabaseException {
        List<AssetEntity> out = new ArrayList<>();
        if (!jdbcAvailable) {
            for (AssetEntity a : assetStore.values()) {
                if (projectId <= 0 || a.getProjectId() == projectId) out.add(a);
            }
            out.sort(Comparator.comparingLong(AssetEntity::getCreatedAt).reversed());
            return out;
        }
        String sql = projectId > 0
                ? "SELECT * FROM assets WHERE project_id = ? ORDER BY created_at DESC"
                : "SELECT * FROM assets ORDER BY created_at DESC";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (projectId > 0) ps.setLong(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new AssetEntity(
                            rs.getLong("id"), rs.getLong("project_id"),
                            rs.getString("asset_name"), rs.getString("file_name"),
                            rs.getString("mime_type"), rs.getLong("file_size"),
                            rs.getString("storage_path"), rs.getLong("created_at")
                    ));
                }
            }
            return out;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to list assets", e);
        }
    }

    @Override
    public synchronized AssetEntity findAssetById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) return assetStore.get(id);
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM assets WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new AssetEntity(
                            rs.getLong("id"), rs.getLong("project_id"),
                            rs.getString("asset_name"), rs.getString("file_name"),
                            rs.getString("mime_type"), rs.getLong("file_size"),
                            rs.getString("storage_path"), rs.getLong("created_at")
                    );
                }
                return null;
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to fetch asset", e);
        }
    }

    @Override
    public synchronized boolean deleteAssetById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) {
            boolean removed = assetStore.remove(id) != null;
            if (removed) persistFallbackStore();
            return removed;
        }
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM assets WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to delete asset", e);
        }
    }

    // ==================== CATALOG & DIAGNOSTICS ====================

    @Override
    public synchronized List<CatalogObjectEntity> listCatalog() throws BackendDatabaseException {
        if (!jdbcAvailable) return new ArrayList<>(catalogCache);
        List<CatalogObjectEntity> items = new ArrayList<>();
        String sql = "SELECT id, object_name, object_type, category, description, default_color, triangles, compound, bounding_volume_m3 FROM object_catalog ORDER BY id ASC";
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                items.add(new CatalogObjectEntity(
                        rs.getLong("id"), rs.getString("object_name"),
                        rs.getString("object_type"), rs.getString("category"),
                        rs.getString("description"), rs.getString("default_color"),
                        rs.getInt("triangles"), rs.getInt("compound") == 1,
                        rs.getFloat("bounding_volume_m3")
                ));
            }
            return items;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to read object catalog", e);
        }
    }

    @Override
    public int getSchemaVersion() {
        return SCHEMA_VERSION;
    }

    @Override
    public String getStorageEngineName() {
        return jdbcAvailable ? "SQLite-JDBC" : "FileBacked-RelationalStore";
    }

    // ==================== FALLBACK STORE MIGRATION & PERSISTENCE ====================

    private void importFallbackStoreIntoJdbcIfNeeded() {
        try {
            if (!Files.exists(fallbackFile) || count() > 0) return;
            loadFallbackStore();
            if (sceneStore.isEmpty() && projectStore.isEmpty()) return;
            seedDefaultUserIfMissing();
            try (Connection conn = openJdbcConnection()) {
                for (UserEntity u : userStore.values()) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT OR IGNORE INTO users (id, username, display_name, role, password_hash, created_at) VALUES (?, ?, ?, ?, ?, ?)")) {
                        ps.setLong(1, u.getId()); ps.setString(2, u.getUsername());
                        ps.setString(3, u.getDisplayName()); ps.setString(4, u.getRole());
                        ps.setString(5, u.getPasswordHash()); ps.setLong(6, u.getCreatedAt());
                        ps.executeUpdate();
                    }
                }
            }
            if (countProjects() == 0) {
                long now = System.currentTimeMillis();
                saveProject(new ProjectEntity(1L, 1L, "Modern Study Workspace",
                        "Imported legacy workspace", 6.0f, 5.0f, 3.0f, "#1e293b", "#334155", "", now, now));
            }
            for (ProjectEntity p : projectStore.values()) {
                if (findProjectById(p.getId()) == null) saveProject(p);
            }
            for (SceneEntity s : sceneStore.values()) {
                saveSceneJdbc(s);
            }
            for (ProjectVersionEntity v : versionStore.values()) {
                saveVersion(v.getProjectId(), v.getLabel(), v.getSnapshotJson());
            }
            for (AssetEntity a : assetStore.values()) {
                saveAsset(a);
            }
        } catch (Exception ignored) {
        } finally {
            userStore.clear();
            sessionStore.clear();
            projectStore.clear();
            sceneStore.clear();
            versionStore.clear();
            assetStore.clear();
        }
    }

    private void persistFallbackStore() throws BackendDatabaseException {
        StringBuilder sb = new StringBuilder();
        for (UserEntity u : userStore.values()) {
            sb.append("USER|").append(u.getId()).append('|').append(enc(u.getUsername())).append('|')
              .append(enc(u.getDisplayName())).append('|').append(enc(u.getRole())).append('|')
              .append(enc(u.getPasswordHash())).append('|').append(u.getCreatedAt()).append('\n');
        }
        for (Map.Entry<String, long[]> se : sessionStore.entrySet()) {
            long[] v = se.getValue();
            sb.append("SESS|").append(enc(se.getKey())).append('|').append(v[0]).append('|')
              .append(v[1]).append('|').append(v[2]).append('\n');
        }
        for (ProjectEntity p : projectStore.values()) {
            sb.append("PROJ|").append(p.getId()).append('|').append(p.getUserId()).append('|')
              .append(enc(p.getProjectName())).append('|').append(enc(p.getDescription())).append('|')
              .append(p.getRoomWidth()).append('|').append(p.getRoomLength()).append('|').append(p.getRoomHeight()).append('|')
              .append(enc(p.getWallColor())).append('|').append(enc(p.getFloorColor())).append('|')
              .append(enc(p.getThumbnailData())).append('|').append(p.getCreatedAt()).append('|').append(p.getUpdatedAt()).append('\n');
        }
        for (SceneEntity s : sceneStore.values()) {
            sb.append("SCENE3|").append(s.getId()).append('|').append(s.getProjectId()).append('|')
              .append(enc(s.getSceneName())).append('|').append(enc(s.getDescription())).append('|')
              .append(enc(s.getPlatform())).append('|').append(enc(s.getRoomConfigJson())).append('|')
              .append(s.getCreatedAt()).append('|').append(s.getUpdatedAt()).append('\n');
            for (PlacedObjectEntity o : s.getObjects()) {
                sb.append("OBJ3|").append(o.getId()).append('|').append(s.getId()).append('|')
                  .append(enc(o.getObjectType())).append('|').append(enc(o.getObjectName())).append('|')
                  .append(o.getPosX()).append('|').append(o.getPosY()).append('|').append(o.getPosZ()).append('|')
                  .append(o.getRotX()).append('|').append(o.getRotY()).append('|').append(o.getRotZ()).append('|')
                  .append(o.getScaleX()).append('|').append(o.getScaleY()).append('|').append(o.getScaleZ()).append('|')
                  .append(enc(o.getMaterialColor())).append('|')
                  .append(o.getRoughness()).append('|').append(o.getMetalness()).append('|').append(o.getOpacity()).append('|')
                  .append(enc(o.getMaterialPreset())).append('|').append(enc(o.getParentUid())).append('|').append(o.getAssetId()).append('\n');
            }
        }
        for (ProjectVersionEntity v : versionStore.values()) {
            sb.append("VER|").append(v.getId()).append('|').append(v.getProjectId()).append('|')
              .append(v.getVersionNumber()).append('|').append(enc(v.getLabel())).append('|')
              .append(enc(v.getSnapshotJson())).append('|').append(v.getCreatedAt()).append('\n');
        }
        for (AssetEntity a : assetStore.values()) {
            sb.append("ASSET|").append(a.getId()).append('|').append(a.getProjectId()).append('|')
              .append(enc(a.getAssetName())).append('|').append(enc(a.getFileName())).append('|')
              .append(enc(a.getMimeType())).append('|').append(a.getFileSize()).append('|')
              .append(enc(a.getStoragePath())).append('|').append(a.getCreatedAt()).append('\n');
        }
        try {
            if (fallbackFile.getParent() != null) Files.createDirectories(fallbackFile.getParent());
            Files.writeString(fallbackFile, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new BackendDatabaseException("Unable to persist fallback store", e);
        }
    }

    private void loadFallbackStore() {
        if (!Files.exists(fallbackFile)) return;
        try {
            List<String> lines = Files.readAllLines(fallbackFile, StandardCharsets.UTF_8);
            Map<Long, List<PlacedObjectEntity>> objMap = new LinkedHashMap<>();
            Map<Long, String[]> sceneMeta = new LinkedHashMap<>();
            Map<Long, Boolean> sceneIsV3 = new LinkedHashMap<>();
            long maxUser = 1, maxProj = 0, maxScene = 0, maxObj = 0, maxVer = 0, maxAsset = 0;

            for (String line : lines) {
                if (line.isBlank()) continue;
                String[] p = line.split("\\|", -1);
                if ("USER".equals(p[0]) && p.length >= 7) {
                    long uid = Long.parseLong(p[1]);
                    maxUser = Math.max(maxUser, uid);
                    userStore.put(uid, new UserEntity(uid, dec(p[2]), dec(p[3]), dec(p[4]), dec(p[5]), Long.parseLong(p[6])));
                } else if ("SESS".equals(p[0]) && p.length >= 5) {
                    sessionStore.put(dec(p[1]), new long[]{Long.parseLong(p[2]), Long.parseLong(p[3]), Long.parseLong(p[4])});
                } else if ("PROJ".equals(p[0]) && p.length >= 13) {
                    long id = Long.parseLong(p[1]);
                    maxProj = Math.max(maxProj, id);
                    projectStore.put(id, new ProjectEntity(
                            id, Long.parseLong(p[2]), dec(p[3]), dec(p[4]),
                            Float.parseFloat(p[5]), Float.parseFloat(p[6]), Float.parseFloat(p[7]),
                            dec(p[8]), dec(p[9]), dec(p[10]), Long.parseLong(p[11]), Long.parseLong(p[12])
                    ));
                } else if ("SCENE3".equals(p[0]) && p.length >= 9) {
                    long id = Long.parseLong(p[1]);
                    maxScene = Math.max(maxScene, id);
                    sceneMeta.put(id, p);
                    sceneIsV3.put(id, true);
                    objMap.putIfAbsent(id, new ArrayList<>());
                } else if ("SCENE2".equals(p[0]) && p.length >= 7) {
                    long id = Long.parseLong(p[1]);
                    maxScene = Math.max(maxScene, id);
                    sceneMeta.put(id, p);
                    sceneIsV3.put(id, false);
                    objMap.putIfAbsent(id, new ArrayList<>());
                } else if ("OBJ3".equals(p[0]) && p.length >= 21) {
                    long oid = Long.parseLong(p[1]);
                    long sid = Long.parseLong(p[2]);
                    maxObj = Math.max(maxObj, oid);
                    objMap.computeIfAbsent(sid, k -> new ArrayList<>()).add(new PlacedObjectEntity(
                            oid, sid, dec(p[3]), dec(p[4]),
                            Float.parseFloat(p[5]), Float.parseFloat(p[6]), Float.parseFloat(p[7]),
                            Float.parseFloat(p[8]), Float.parseFloat(p[9]), Float.parseFloat(p[10]),
                            Float.parseFloat(p[11]), Float.parseFloat(p[12]), Float.parseFloat(p[13]),
                            dec(p[14]), Float.parseFloat(p[15]), Float.parseFloat(p[16]), Float.parseFloat(p[17]),
                            dec(p[18]), dec(p[19]), Long.parseLong(p[20])
                    ));
                } else if ("OBJ2".equals(p[0]) && p.length >= 15) {
                    long oid = Long.parseLong(p[1]);
                    long sid = Long.parseLong(p[2]);
                    maxObj = Math.max(maxObj, oid);
                    objMap.computeIfAbsent(sid, k -> new ArrayList<>()).add(new PlacedObjectEntity(
                            oid, sid, dec(p[3]), dec(p[4]),
                            Float.parseFloat(p[5]), Float.parseFloat(p[6]), Float.parseFloat(p[7]),
                            Float.parseFloat(p[8]), Float.parseFloat(p[9]), Float.parseFloat(p[10]),
                            Float.parseFloat(p[11]), Float.parseFloat(p[12]), Float.parseFloat(p[13]),
                            dec(p[14])
                    ));
                } else if ("VER".equals(p[0]) && p.length >= 7) {
                    long vid = Long.parseLong(p[1]);
                    maxVer = Math.max(maxVer, vid);
                    versionStore.put(vid, new ProjectVersionEntity(
                            vid, Long.parseLong(p[2]), Integer.parseInt(p[3]),
                            dec(p[4]), dec(p[5]), Long.parseLong(p[6])
                    ));
                } else if ("ASSET".equals(p[0]) && p.length >= 9) {
                    long aid = Long.parseLong(p[1]);
                    maxAsset = Math.max(maxAsset, aid);
                    assetStore.put(aid, new AssetEntity(
                            aid, Long.parseLong(p[2]), dec(p[3]), dec(p[4]),
                            dec(p[5]), Long.parseLong(p[6]), dec(p[7]), Long.parseLong(p[8])
                    ));
                }
            }
            for (Map.Entry<Long, String[]> e : sceneMeta.entrySet()) {
                long id = e.getKey();
                String[] p = e.getValue();
                if (Boolean.TRUE.equals(sceneIsV3.get(id))) {
                    sceneStore.put(id, new SceneEntity(
                            id, Long.parseLong(p[2]), dec(p[3]), dec(p[4]), dec(p[5]), dec(p[6]),
                            Long.parseLong(p[7]), Long.parseLong(p[8]), objMap.get(id)
                    ));
                } else {
                    sceneStore.put(id, new SceneEntity(
                            id, 1L, dec(p[2]), dec(p[3]), dec(p[4]), "{}",
                            Long.parseLong(p[5]), Long.parseLong(p[6]), objMap.get(id)
                    ));
                }
            }
            userSeq.set(maxUser + 1);
            projectSeq.set(maxProj + 1);
            sceneSeq.set(maxScene + 1);
            objectSeq.set(maxObj + 1);
            versionSeq.set(maxVer + 1);
            assetSeq.set(maxAsset + 1);
        } catch (Exception ignored) {
            sceneStore.clear();
        }
    }

    private String enc(String value) {
        if (value == null) return "";
        return value.replace("%", "%25").replace("|", "%7C").replace("\n", "%0A").replace("\r", "%0D");
    }

    private String dec(String value) {
        if (value == null) return "";
        return value.replace("%0D", "\r").replace("%0A", "\n").replace("%7C", "|").replace("%25", "%");
    }
}
