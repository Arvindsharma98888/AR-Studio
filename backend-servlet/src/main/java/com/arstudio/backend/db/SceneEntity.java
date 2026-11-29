package com.arstudio.backend.db;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Master entity representing a saved 3D/AR Scene (scenes table) and its child scene_objects.
 */
public class SceneEntity {
    private long id;
    private String sceneName;
    private String description;
    private String platform;
    private long createdAt;
    private long updatedAt;
    private final List<PlacedObjectEntity> objects;

    public SceneEntity(long id, String sceneName, String description, String platform,
                       long createdAt, long updatedAt, List<PlacedObjectEntity> objects) {
        this.id = id;
        this.sceneName = sceneName;
        this.description = description == null ? "" : description.trim();
        this.platform = platform == null || platform.isBlank() ? "Web-AR" : platform.trim();
        this.createdAt = createdAt;
        this.updatedAt = updatedAt > 0 ? updatedAt : createdAt;
        this.objects = objects == null ? new ArrayList<>() : new ArrayList<>(objects);
    }

    public SceneEntity(long id, String sceneName, String platform, long timestamp, List<PlacedObjectEntity> objects) {
        this(id, sceneName, "", platform, timestamp, timestamp, objects);
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getSceneName() { return sceneName; }
    public String getDescription() { return description; }
    public String getPlatform() { return platform; }
    public long getCreatedAt() { return createdAt; }
    public long getUpdatedAt() { return updatedAt; }
    public long getTimestamp() { return updatedAt; }
    public int getObjectCount() { return objects.size(); }
    public List<PlacedObjectEntity> getObjects() { return Collections.unmodifiableList(objects); }
}
