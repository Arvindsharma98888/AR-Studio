package com.arstudio.backend.db;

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
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe Singleton Database Manager for the AR Studio Java Servlet backend.
 * Uses SQLite via JDBC when sqlite-jdbc is on the classpath (e.g., Apache Tomcat / Maven),
 * and seamlessly falls back to a synchronized atomic file-backed relational store when
 * executed standalone on pure JDK without external JARs.
 */
public class DatabaseManager implements SceneRepository {

    public static final String CREATE_SCENES_SQL =
            "CREATE TABLE IF NOT EXISTS scenes (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "scene_name TEXT NOT NULL, " +
            "platform TEXT NOT NULL DEFAULT 'Android', " +
            "timestamp INTEGER NOT NULL, " +
            "object_count INTEGER NOT NULL)";

    public static final String CREATE_OBJECTS_SQL =
            "CREATE TABLE IF NOT EXISTS placed_objects (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "scene_id INTEGER NOT NULL, " +
            "object_type TEXT NOT NULL, " +
            "pos_x REAL NOT NULL, " +
            "pos_y REAL NOT NULL, " +
            "pos_z REAL NOT NULL, " +
            "rot_y REAL NOT NULL, " +
            "scale REAL NOT NULL, " +
            "FOREIGN KEY (scene_id) REFERENCES scenes(id) ON DELETE CASCADE)";

    private static volatile DatabaseManager instance;

    private final boolean jdbcAvailable;
    private final String jdbcUrl;
    private final Path fallbackFile;
    private final Map<Long, SceneEntity> memoryStore = new LinkedHashMap<>();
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

    /**
     * Package/test constructor supporting isolated storage paths during unit testing.
     */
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
            loadFallbackStore();
            seedDefaultSceneIfEmpty();
        }
    }

    private void initializeJdbcSchema() {
        try (Connection conn = openJdbcConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
            stmt.execute(CREATE_SCENES_SQL);
            stmt.execute(CREATE_OBJECTS_SQL);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to initialize SQLite schema: " + e.getMessage(), e);
        }
        try {
            if (count() == 0) {
                seedDefaultSceneIfEmpty();
            }
        } catch (BackendDatabaseException ignored) {
        }
    }

    private Connection openJdbcConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }

    private void seedDefaultSceneIfEmpty() {
        synchronized (this) {
            if (!jdbcAvailable && !memoryStore.isEmpty()) {
                return;
            }
            List<PlacedObjectEntity> demoObjects = new ArrayList<>();
            demoObjects.add(new PlacedObjectEntity(0, 0, "CHAIR", -0.35f, 0f, -0.8f, 15f, 1.0f));
            demoObjects.add(new PlacedObjectEntity(0, 0, "TABLE", 0.15f, 0f, -0.85f, 0f, 1.0f));
            demoObjects.add(new PlacedObjectEntity(0, 0, "PLANT", 0.25f, 0.28f, -0.85f, 0f, 0.85f));
            try {
                saveScene(new SceneEntity(0, "Demo Living Room AR", "Cross-Platform", System.currentTimeMillis(), demoObjects));
            } catch (BackendDatabaseException ignored) {
            }
        }
    }

    @Override
    public synchronized SceneEntity saveScene(SceneEntity scene) throws BackendDatabaseException {
        if (scene == null || scene.getSceneName() == null || scene.getSceneName().isBlank()) {
            throw new BackendDatabaseException("Scene name must not be empty");
        }
        if (jdbcAvailable) {
            return saveSceneJdbc(scene);
        }
        long id = scene.getId() > 0 ? scene.getId() : sceneSeq.getAndIncrement();
        List<PlacedObjectEntity> persistedObjects = new ArrayList<>();
        for (PlacedObjectEntity obj : scene.getObjects()) {
            long objId = obj.getId() > 0 ? obj.getId() : objectSeq.getAndIncrement();
            persistedObjects.add(new PlacedObjectEntity(
                    objId, id, obj.getObjectType(),
                    obj.getPosX(), obj.getPosY(), obj.getPosZ(), obj.getRotY(), obj.getScale()
            ));
        }
        SceneEntity persisted = new SceneEntity(id, scene.getSceneName().trim(), scene.getPlatform(),
                scene.getTimestamp() > 0 ? scene.getTimestamp() : System.currentTimeMillis(), persistedObjects);
        memoryStore.put(id, persisted);
        persistFallbackStore();
        return persisted;
    }

    private SceneEntity saveSceneJdbc(SceneEntity scene) throws BackendDatabaseException {
        String insertScene = "INSERT INTO scenes (scene_name, platform, timestamp, object_count) VALUES (?, ?, ?, ?)";
        String insertObj = "INSERT INTO placed_objects (scene_id, object_type, pos_x, pos_y, pos_z, rot_y, scale) VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = openJdbcConnection()) {
            conn.setAutoCommit(false);
            try {
                long ts = scene.getTimestamp() > 0 ? scene.getTimestamp() : System.currentTimeMillis();
                long sceneId;
                try (PreparedStatement ps = conn.prepareStatement(insertScene, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, scene.getSceneName().trim());
                    ps.setString(2, scene.getPlatform());
                    ps.setLong(3, ts);
                    ps.setInt(4, scene.getObjectCount());
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new BackendDatabaseException("No primary key returned for inserted scene");
                        }
                        sceneId = keys.getLong(1);
                    }
                }

                List<PlacedObjectEntity> savedObjects = new ArrayList<>();
                try (PreparedStatement psObj = conn.prepareStatement(insertObj, Statement.RETURN_GENERATED_KEYS)) {
                    for (PlacedObjectEntity obj : scene.getObjects()) {
                        psObj.setLong(1, sceneId);
                        psObj.setString(2, obj.getObjectType());
                        psObj.setFloat(3, obj.getPosX());
                        psObj.setFloat(4, obj.getPosY());
                        psObj.setFloat(5, obj.getPosZ());
                        psObj.setFloat(6, obj.getRotY());
                        psObj.setFloat(7, obj.getScale());
                        psObj.executeUpdate();
                        try (ResultSet objKeys = psObj.getGeneratedKeys()) {
                            long objId = objKeys.next() ? objKeys.getLong(1) : 0;
                            savedObjects.add(new PlacedObjectEntity(
                                    objId, sceneId, obj.getObjectType(),
                                    obj.getPosX(), obj.getPosY(), obj.getPosZ(), obj.getRotY(), obj.getScale()
                            ));
                        }
                    }
                }
                conn.commit();
                return new SceneEntity(sceneId, scene.getSceneName().trim(), scene.getPlatform(), ts, savedObjects);
            } catch (SQLException e) {
                conn.rollback();
                throw new BackendDatabaseException("JDBC transaction rolled back: " + e.getMessage(), e);
            }
        } catch (SQLException e) {
            throw new BackendDatabaseException("Database connection failed: " + e.getMessage(), e);
        }
    }

    @Override
    public synchronized SceneEntity findById(long id) throws BackendDatabaseException {
        if (!jdbcAvailable) {
            return memoryStore.get(id);
        }
        String sql = "SELECT id, scene_name, platform, timestamp FROM scenes WHERE id = ?";
        try (Connection conn = openJdbcConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new SceneEntity(
                            rs.getLong("id"),
                            rs.getString("scene_name"),
                            rs.getString("platform"),
                            rs.getLong("timestamp"),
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
            list.sort(Comparator.comparingLong(SceneEntity::getTimestamp).reversed());
            return list;
        }
        List<SceneEntity> result = new ArrayList<>();
        String sql = "SELECT id, scene_name, platform, timestamp FROM scenes ORDER BY timestamp DESC";
        try (Connection conn = openJdbcConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                long id = rs.getLong("id");
                result.add(new SceneEntity(
                        id,
                        rs.getString("scene_name"),
                        rs.getString("platform"),
                        rs.getLong("timestamp"),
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
        String sql = "SELECT id, object_type, pos_x, pos_y, pos_z, rot_y, scale FROM placed_objects WHERE scene_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, sceneId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(new PlacedObjectEntity(
                            rs.getLong("id"),
                            sceneId,
                            rs.getString("object_type"),
                            rs.getFloat("pos_x"),
                            rs.getFloat("pos_y"),
                            rs.getFloat("pos_z"),
                            rs.getFloat("rot_y"),
                            rs.getFloat("scale")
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
             Statement pragma = conn.createStatement();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM scenes WHERE id = ?")) {
            pragma.execute("PRAGMA foreign_keys = ON;");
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
    public String getStorageEngineName() {
        return jdbcAvailable ? "SQLite-JDBC" : "FileBacked-RelationalStore";
    }

    private void persistFallbackStore() throws BackendDatabaseException {
        StringBuilder sb = new StringBuilder();
        for (SceneEntity s : memoryStore.values()) {
            sb.append("SCENE|")
              .append(s.getId()).append('|')
              .append(sanitize(s.getSceneName())).append('|')
              .append(sanitize(s.getPlatform())).append('|')
              .append(s.getTimestamp()).append('\n');
            for (PlacedObjectEntity o : s.getObjects()) {
                sb.append("OBJ|")
                  .append(o.getId()).append('|')
                  .append(s.getId()).append('|')
                  .append(sanitize(o.getObjectType())).append('|')
                  .append(o.getPosX()).append('|')
                  .append(o.getPosY()).append('|')
                  .append(o.getPosZ()).append('|')
                  .append(o.getRotY()).append('|')
                  .append(o.getScale()).append('\n');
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
                String[] parts = line.split("\\|");
                if ("SCENE".equals(parts[0]) && parts.length >= 5) {
                    long id = Long.parseLong(parts[1]);
                    maxSceneId = Math.max(maxSceneId, id);
                    sceneMeta.put(id, parts);
                    objMap.putIfAbsent(id, new ArrayList<>());
                } else if ("OBJ".equals(parts[0]) && parts.length >= 9) {
                    long oid = Long.parseLong(parts[1]);
                    long sid = Long.parseLong(parts[2]);
                    maxObjId = Math.max(maxObjId, oid);
                    objMap.computeIfAbsent(sid, k -> new ArrayList<>())
                          .add(new PlacedObjectEntity(
                                  oid, sid, parts[3],
                                  Float.parseFloat(parts[4]),
                                  Float.parseFloat(parts[5]),
                                  Float.parseFloat(parts[6]),
                                  Float.parseFloat(parts[7]),
                                  Float.parseFloat(parts[8])
                          ));
                }
            }
            for (Map.Entry<Long, String[]> entry : sceneMeta.entrySet()) {
                long id = entry.getKey();
                String[] p = entry.getValue();
                memoryStore.put(id, new SceneEntity(id, p[2], p[3], Long.parseLong(p[4]), objMap.get(id)));
            }
            sceneSeq.set(maxSceneId + 1);
            objectSeq.set(maxObjId + 1);
        } catch (Exception ignored) {
            memoryStore.clear();
        }
    }

    private String sanitize(String value) {
        return value == null ? "" : value.replace("|", "/").replace("\n", " ").replace("\r", " ");
    }
}
