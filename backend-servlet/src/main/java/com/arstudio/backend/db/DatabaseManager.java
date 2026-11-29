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
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe Singleton Database Manager for AR Studio Review 2.
 * Implements 3 normalized relational tables:
 *   1. scenes (id, scene_name, description, platform, created_at, updated_at, object_count)
 *   2. scene_objects (id, scene_id FK -> scenes.id ON DELETE CASCADE, object_type, object_name,
 *                     position_x/y/z, rotation_x/y/z, scale_x/y/z, material_color)
 *   3. object_catalog (id, object_name, object_type, description, default_color, triangles, compound, bounding_volume_m3)
 *
 * Uses SQLite via JDBC with prepared statements and ACID transactions when sqlite-jdbc is on the classpath,
 * and falls back to an atomic disk-backed relational store when run standalone on JDK 17+.
 */
public class DatabaseManager implements SceneRepository {

    public static final Set<String> VALID_OBJECT_TYPES = Set.of(
            "CUBE", "SPHERE", "CYLINDER", "CONE", "CHAIR", "TABLE", "PLANT"
    );

    public static final String CREATE_SCENES_SQL =
            "CREATE TABLE IF NOT EXISTS scenes (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "scene_name TEXT NOT NULL, " +
            "description TEXT NOT NULL DEFAULT '', " +
            "platform TEXT NOT NULL DEFAULT 'Web-AR', " +
            "created_at INTEGER NOT NULL, " +
            "updated_at INTEGER NOT NULL, " +
            "object_count INTEGER NOT NULL)";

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
            "FOREIGN KEY (scene_id) REFERENCES scenes(id) ON DELETE CASCADE)";

    public static final String CREATE_CATALOG_SQL =
            "CREATE TABLE IF NOT EXISTS object_catalog (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "object_name TEXT NOT NULL, " +
            "object_type TEXT NOT NULL UNIQUE, " +
            "description TEXT NOT NULL, " +
            "default_color TEXT NOT NULL, " +
            "triangles INTEGER NOT NULL, " +
            "compound INTEGER NOT NULL, " +
            "bounding_volume_m3 REAL NOT NULL)";

    private static volatile DatabaseManager instance;

    private final boolean jdbcAvailable;
    private final String jdbcUrl;
    private final Path fallbackFile;
    private final Map<Long, SceneEntity> memoryStore = new LinkedHashMap<>();
    private final List<CatalogObjectEntity> catalogCache = new ArrayList<>();
    private final AtomicLong sceneSeq = new AtomicLong(1);
    private final AtomicLong objectSeq = new AtomicLong(1);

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

        if (jdbcAvailable) {
            initializeJdbcSchema();
        } else {
            seedCatalogCache();
            loadFallbackStore();
            seedDefaultSceneIfEmpty();
        }
    }

    private void initializeJdbcSchema() {
        try (Connection conn = openJdbcConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
            stmt.execute(CREATE_SCENES_SQL);
            stmt.execute(CREATE_SCENE_OBJECTS_SQL);
            stmt.execute(CREATE_CATALOG_SQL);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to initialize SQLite schema: " + e.getMessage(), e);
        }
        seedCatalogCache();
        seedCatalogJdbc();
        try {
            if (count() == 0) {
                seedDefaultSceneIfEmpty();
            }
        } catch (BackendDatabaseException ignored) {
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
        catalogCache.add(buildCatalogEntry(1, "CUBE", "3D Cube",
                "Procedural geometric box with PBR surface shading.", "#0ea5e9",
                new PrimitiveGeometry("3D Cube", 12, 0.16f)));
        catalogCache.add(buildCatalogEntry(2, "SPHERE", "3D Sphere",
                "Smooth reflective sphere with specular highlights.", "#e11d48",
                new PrimitiveGeometry("3D Sphere", 512, 0.20f)));
        catalogCache.add(buildCatalogEntry(3, "CYLINDER", "3D Cylinder",
                "Rotational symmetry cylinder with planar end caps.", "#10b981",
                new PrimitiveGeometry("3D Cylinder", 128, 0.18f)));
        catalogCache.add(buildCatalogEntry(4, "CONE", "3D Cone",
                "Tapered geometric cone primitive for directional markers.", "#f59e0b",
                new PrimitiveGeometry("3D Cone", 96, 0.18f)));

        CompoundGeometry chair = new CompoundGeometry("Modern Chair", 280);
        chair.addSubComponent(new PrimitiveGeometry("Seat", 12, 0.12f));
        chair.addSubComponent(new PrimitiveGeometry("Backrest", 12, 0.11f));
        for (int i = 0; i < 4; i++) {
            chair.addSubComponent(new PrimitiveGeometry("Leg", 32, 0.05f));
        }
        catalogCache.add(buildCatalogEntry(5, "CHAIR", "Modern Chair",
                "Grouped 3D furniture with 4 turned legs, seat deck, and backrest.", "#334155", chair));

        CompoundGeometry table = new CompoundGeometry("Study Table", 320);
        table.addSubComponent(new PrimitiveGeometry("Desktop", 12, 0.18f));
        for (int i = 0; i < 4; i++) {
            table.addSubComponent(new PrimitiveGeometry("Post", 32, 0.06f));
        }
        catalogCache.add(buildCatalogEntry(6, "TABLE", "Study Table",
                "Grouped 3D desk with broad tabletop and 4 structural posts.", "#b45309", table));

        CompoundGeometry plant = new CompoundGeometry("Potted Plant", 680);
        plant.addSubComponent(new PrimitiveGeometry("Pot", 64, 0.14f));
        plant.addSubComponent(new PrimitiveGeometry("Soil", 32, 0.08f));
        plant.addSubComponent(new PrimitiveGeometry("Stem", 32, 0.05f));
        plant.addSubComponent(new PrimitiveGeometry("Canopy", 512, 0.18f));
        catalogCache.add(buildCatalogEntry(7, "PLANT", "Potted Plant",
                "Organic grouped model with ceramic pot, stem, and foliage canopy.", "#16a34a", plant));
    }

    private CatalogObjectEntity buildCatalogEntry(long id, String type, String name, String desc,
                                                  String color, ARGeometry geometry) {
        return new CatalogObjectEntity(
                id, name, type, desc, color,
                geometry.getTriangleCount(),
                geometry.isCompoundModel(),
                geometry.getPhysicalBoundingVolume()
        );
    }

    private void seedCatalogJdbc() {
        String sql = "INSERT OR IGNORE INTO object_catalog " +
                "(object_name, object_type, description, default_color, triangles, compound, bounding_volume_m3) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            for (CatalogObjectEntity c : catalogCache) {
                ps.setString(1, c.getObjectName());
                ps.setString(2, c.getObjectType());
                ps.setString(3, c.getDescription());
                ps.setString(4, c.getDefaultColor());
                ps.setInt(5, c.getTriangles());
                ps.setInt(6, c.isCompound() ? 1 : 0);
                ps.setFloat(7, c.getBoundingVolumeM3());
                ps.executeUpdate();
            }
        } catch (SQLException ignored) {
        }
    }

    private void seedDefaultSceneIfEmpty() {
        synchronized (this) {
            if (!jdbcAvailable && !memoryStore.isEmpty()) {
                return;
            }
            List<PlacedObjectEntity> demoObjects = List.of(
                    new PlacedObjectEntity(0, 0, "TABLE", "Study Table", 0.0f, 0.0f, -0.25f, 0f, 0f, 0f, 1.0f, 1.0f, 1.0f, "#b45309"),
                    new PlacedObjectEntity(0, 0, "CHAIR", "Desk Chair", -0.42f, 0.0f, -0.25f, 0f, 35f, 0f, 1.0f, 1.0f, 1.0f, "#334155"),
                    new PlacedObjectEntity(0, 0, "PLANT", "Corner Plant", 0.45f, 0.0f, -0.35f, 0f, 0f, 0f, 0.9f, 0.9f, 0.9f, "#16a34a")
            );
            try {
                long now = System.currentTimeMillis();
                saveScene(new SceneEntity(0, "Demo Study Workspace",
                        "Starter 3D arrangement with Table, Chair, and Plant", "Web-AR", now, now, demoObjects));
            } catch (BackendDatabaseException ignored) {
            }
        }
    }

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

    @Override
    public synchronized SceneEntity saveScene(SceneEntity scene) throws BackendDatabaseException {
        validateSceneInput(scene);
        if (jdbcAvailable) {
            return saveSceneJdbc(scene);
        }
        long id = scene.getId() > 0 ? scene.getId() : sceneSeq.getAndIncrement();
        long now = System.currentTimeMillis();
        long created = scene.getCreatedAt() > 0 ? scene.getCreatedAt() : now;
        List<PlacedObjectEntity> persistedObjects = copyObjectsForScene(id, scene.getObjects());
        SceneEntity persisted = new SceneEntity(
                id, scene.getSceneName().trim(), scene.getDescription(),
                scene.getPlatform(), created, now, persistedObjects
        );
        memoryStore.put(id, persisted);
        persistFallbackStore();
        return persisted;
    }

    @Override
    public synchronized SceneEntity updateScene(long id, SceneEntity scene) throws BackendDatabaseException {
        if (id <= 0) {
            throw new BackendDatabaseException("Invalid scene id");
        }
        validateSceneInput(scene);
        if (jdbcAvailable) {
            return updateSceneJdbc(id, scene);
        }
        SceneEntity existing = memoryStore.get(id);
        if (existing == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        List<PlacedObjectEntity> updatedObjects = copyObjectsForScene(id, scene.getObjects());
        SceneEntity updated = new SceneEntity(
                id, scene.getSceneName().trim(), scene.getDescription(),
                scene.getPlatform(), existing.getCreatedAt(), now, updatedObjects
        );
        memoryStore.put(id, updated);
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
                    obj.getMaterialColor()
            ));
        }
        return list;
    }

    private SceneEntity saveSceneJdbc(SceneEntity scene) throws BackendDatabaseException {
        String insertScene = "INSERT INTO scenes (scene_name, description, platform, created_at, updated_at, object_count) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = openJdbcConnection()) {
            conn.setAutoCommit(false);
            try {
                long now = System.currentTimeMillis();
                long created = scene.getCreatedAt() > 0 ? scene.getCreatedAt() : now;
                long sceneId;
                try (PreparedStatement ps = conn.prepareStatement(insertScene, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, scene.getSceneName().trim());
                    ps.setString(2, scene.getDescription());
                    ps.setString(3, scene.getPlatform());
                    ps.setLong(4, created);
                    ps.setLong(5, now);
                    ps.setInt(6, scene.getObjectCount());
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new BackendDatabaseException("No primary key returned for inserted scene");
                        }
                        sceneId = keys.getLong(1);
                    }
                }
                List<PlacedObjectEntity> savedObjects = insertObjectsJdbc(conn, sceneId, scene.getObjects());
                conn.commit();
                return new SceneEntity(sceneId, scene.getSceneName().trim(), scene.getDescription(),
                        scene.getPlatform(), created, now, savedObjects);
            } catch (SQLException e) {
                conn.rollback();
                throw new BackendDatabaseException("JDBC transaction rolled back: " + e.getMessage(), e);
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Database connection failed: " + e.getMessage(), e);
        }
    }

    private SceneEntity updateSceneJdbc(long sceneId, SceneEntity scene) throws BackendDatabaseException {
        String checkSql = "SELECT created_at FROM scenes WHERE id = ?";
        String updateSql = "UPDATE scenes SET scene_name = ?, description = ?, platform = ?, updated_at = ?, object_count = ? WHERE id = ?";
        String deleteObjsSql = "DELETE FROM scene_objects WHERE scene_id = ?";

        try (Connection conn = openJdbcConnection()) {
            conn.setAutoCommit(false);
            try {
                long createdAt;
                try (PreparedStatement check = conn.prepareStatement(checkSql)) {
                    check.setLong(1, sceneId);
                    try (ResultSet rs = check.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return null;
                        }
                        createdAt = rs.getLong("created_at");
                    }
                }
                long now = System.currentTimeMillis();
                try (PreparedStatement upd = conn.prepareStatement(updateSql)) {
                    upd.setString(1, scene.getSceneName().trim());
                    upd.setString(2, scene.getDescription());
                    upd.setString(3, scene.getPlatform());
                    upd.setLong(4, now);
                    upd.setInt(5, scene.getObjectCount());
                    upd.setLong(6, sceneId);
                    upd.executeUpdate();
                }
                try (PreparedStatement del = conn.prepareStatement(deleteObjsSql)) {
                    del.setLong(1, sceneId);
                    del.executeUpdate();
                }
                List<PlacedObjectEntity> savedObjects = insertObjectsJdbc(conn, sceneId, scene.getObjects());
                conn.commit();
                return new SceneEntity(sceneId, scene.getSceneName().trim(), scene.getDescription(),
                        scene.getPlatform(), createdAt, now, savedObjects);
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
                "rotation_x, rotation_y, rotation_z, scale_x, scale_y, scale_z, material_color) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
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
                ps.executeUpdate();
                try (ResultSet objKeys = ps.getGeneratedKeys()) {
                    long objId = objKeys.next() ? objKeys.getLong(1) : 0;
                    savedObjects.add(new PlacedObjectEntity(
                            objId, sceneId, obj.getObjectType(), obj.getObjectName(),
                            obj.getPosX(), obj.getPosY(), obj.getPosZ(),
                            obj.getRotX(), obj.getRotY(), obj.getRotZ(),
                            obj.getScaleX(), obj.getScaleY(), obj.getScaleZ(),
                            obj.getMaterialColor()
                    ));
                }
            }
        }
        return savedObjects;
    }

    @Override
    public synchronized SceneEntity findById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) {
            return memoryStore.get(id);
        }
        String sql = "SELECT id, scene_name, description, platform, created_at, updated_at FROM scenes WHERE id = ?";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new SceneEntity(
                            rs.getLong("id"),
                            rs.getString("scene_name"),
                            rs.getString("description"),
                            rs.getString("platform"),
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
        if (!jdbcAvailable) {
            List<SceneEntity> list = new ArrayList<>(memoryStore.values());
            list.sort(Comparator.comparingLong(SceneEntity::getUpdatedAt).reversed());
            return list;
        }
        List<SceneEntity> result = new ArrayList<>();
        String sql = "SELECT id, scene_name, description, platform, created_at, updated_at FROM scenes ORDER BY updated_at DESC";
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                long id = rs.getLong("id");
                result.add(new SceneEntity(
                        id,
                        rs.getString("scene_name"),
                        rs.getString("description"),
                        rs.getString("platform"),
                        rs.getLong("created_at"),
                        rs.getLong("updated_at"),
                        fetchObjectsJdbc(conn, id)
                ));
            }
            return result;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to list scenes", e);
        }
    }

    private List<PlacedObjectEntity> fetchObjectsJdbc(Connection conn, long sceneId) throws SQLException {
        List<PlacedObjectEntity> items = new ArrayList<>();
        String sql = "SELECT id, object_type, object_name, position_x, position_y, position_z, " +
                "rotation_x, rotation_y, rotation_z, scale_x, scale_y, scale_z, material_color " +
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
                            rs.getString("material_color")
                    ));
                }
            }
        }
        return items;
    }

    @Override
    public synchronized boolean deleteById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) {
            boolean removed = memoryStore.remove(id) != null;
            if (removed) {
                persistFallbackStore();
            }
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
        if (!jdbcAvailable) {
            return memoryStore.size();
        }
        try (Connection conn = openJdbcConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM scenes")) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to count scenes", e);
        }
    }

    @Override
    public synchronized List<CatalogObjectEntity> listCatalog() throws BackendDatabaseException {
        if (!jdbcAvailable) {
            return new ArrayList<>(catalogCache);
        }
        List<CatalogObjectEntity> items = new ArrayList<>();
        String sql = "SELECT id, object_name, object_type, description, default_color, triangles, compound, bounding_volume_m3 " +
                "FROM object_catalog ORDER BY id ASC";
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                items.add(new CatalogObjectEntity(
                        rs.getLong("id"),
                        rs.getString("object_name"),
                        rs.getString("object_type"),
                        rs.getString("description"),
                        rs.getString("default_color"),
                        rs.getInt("triangles"),
                        rs.getInt("compound") == 1,
                        rs.getFloat("bounding_volume_m3")
                ));
            }
            return items;
        } catch (SQLException e) {
            throw new BackendDatabaseException("Failed to read object catalog", e);
        }
    }

    @Override
    public String getStorageEngineName() {
        return jdbcAvailable ? "SQLite-JDBC" : "FileBacked-RelationalStore";
    }

    private void persistFallbackStore() throws BackendDatabaseException {
        StringBuilder sb = new StringBuilder();
        for (SceneEntity s : memoryStore.values()) {
            sb.append("SCENE2|")
              .append(s.getId()).append('|')
              .append(encodeField(s.getSceneName())).append('|')
              .append(encodeField(s.getDescription())).append('|')
              .append(encodeField(s.getPlatform())).append('|')
              .append(s.getCreatedAt()).append('|')
              .append(s.getUpdatedAt()).append('\n');
            for (PlacedObjectEntity o : s.getObjects()) {
                sb.append("OBJ2|")
                  .append(o.getId()).append('|')
                  .append(s.getId()).append('|')
                  .append(encodeField(o.getObjectType())).append('|')
                  .append(encodeField(o.getObjectName())).append('|')
                  .append(o.getPosX()).append('|')
                  .append(o.getPosY()).append('|')
                  .append(o.getPosZ()).append('|')
                  .append(o.getRotX()).append('|')
                  .append(o.getRotY()).append('|')
                  .append(o.getRotZ()).append('|')
                  .append(o.getScaleX()).append('|')
                  .append(o.getScaleY()).append('|')
                  .append(o.getScaleZ()).append('|')
                  .append(encodeField(o.getMaterialColor())).append('\n');
            }
        }
        try {
            if (fallbackFile.getParent() != null) {
                Files.createDirectories(fallbackFile.getParent());
            }
            Files.writeString(fallbackFile, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new BackendDatabaseException("Unable to persist fallback store", e);
        }
    }

    private void loadFallbackStore() {
        if (!Files.exists(fallbackFile)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(fallbackFile, StandardCharsets.UTF_8);
            Map<Long, List<PlacedObjectEntity>> objMap = new LinkedHashMap<>();
            Map<Long, String[]> sceneMeta = new LinkedHashMap<>();
            long maxSceneId = 0;
            long maxObjId = 0;

            for (String line : lines) {
                if (line.isBlank()) continue;
                String[] parts = line.split("\\|", -1);
                if ("SCENE2".equals(parts[0]) && parts.length >= 7) {
                    long id = Long.parseLong(parts[1]);
                    maxSceneId = Math.max(maxSceneId, id);
                    sceneMeta.put(id, parts);
                    objMap.putIfAbsent(id, new ArrayList<>());
                } else if ("OBJ2".equals(parts[0]) && parts.length >= 15) {
                    long oid = Long.parseLong(parts[1]);
                    long sid = Long.parseLong(parts[2]);
                    maxObjId = Math.max(maxObjId, oid);
                    objMap.computeIfAbsent(sid, k -> new ArrayList<>())
                          .add(new PlacedObjectEntity(
                                  oid, sid,
                                  decodeField(parts[3]),
                                  decodeField(parts[4]),
                                  Float.parseFloat(parts[5]),
                                  Float.parseFloat(parts[6]),
                                  Float.parseFloat(parts[7]),
                                  Float.parseFloat(parts[8]),
                                  Float.parseFloat(parts[9]),
                                  Float.parseFloat(parts[10]),
                                  Float.parseFloat(parts[11]),
                                  Float.parseFloat(parts[12]),
                                  Float.parseFloat(parts[13]),
                                  decodeField(parts[14])
                          ));
                }
            }
            for (Map.Entry<Long, String[]> entry : sceneMeta.entrySet()) {
                long id = entry.getKey();
                String[] p = entry.getValue();
                memoryStore.put(id, new SceneEntity(
                        id, decodeField(p[2]), decodeField(p[3]), decodeField(p[4]),
                        Long.parseLong(p[5]), Long.parseLong(p[6]), objMap.get(id)
                ));
            }
            sceneSeq.set(maxSceneId + 1);
            objectSeq.set(maxObjId + 1);
        } catch (Exception ignored) {
            memoryStore.clear();
        }
    }

    private String encodeField(String value) {
        if (value == null) return "";
        return value.replace("%", "%25").replace("|", "%7C").replace("\n", "%0A").replace("\r", "%0D");
    }

    private String decodeField(String value) {
        if (value == null) return "";
        return value.replace("%0D", "\r").replace("%0A", "\n").replace("%7C", "|").replace("%25", "%");
    }
}
