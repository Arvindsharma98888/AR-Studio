package com.arstudio.backend.db;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Master entity representing a saved 3D/AR Scene (scenes table) and its child scene_objects.
 */
public class SceneEntity {
    private long id;
    private long projectId;
    private String sceneName;
    private String description;
    private String platform;
    private String roomConfigJson;
    private long createdAt;
    private long updatedAt;
    private final List<PlacedObjectEntity> objects;

    public SceneEntity(long id, long projectId, String sceneName, String description, String platform,
                       String roomConfigJson, long createdAt, long updatedAt, List<PlacedObjectEntity> objects) {
        this.id = id;
        this.projectId = projectId > 0 ? projectId : 1L;
        this.sceneName = sceneName;
        this.description = description == null ? "" : description.trim();
        this.platform = platform == null || platform.isBlank() ? "Web-AR" : platform.trim();
        this.roomConfigJson = roomConfigJson == null || roomConfigJson.isBlank() ? "{}" : roomConfigJson;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt > 0 ? updatedAt : createdAt;
        this.objects = objects == null ? new ArrayList<>() : new ArrayList<>(objects);
    }

    public SceneEntity(long id, String sceneName, String description, String platform,
                       long createdAt, long updatedAt, List<PlacedObjectEntity> objects) {
        this(id, 1L, sceneName, description, platform, "{}", createdAt, updatedAt, objects);
    }

    public SceneEntity(long id, String sceneName, String platform, long timestamp, List<PlacedObjectEntity> objects) {
        this(id, 1L, sceneName, "", platform, "{}", timestamp, timestamp, objects);
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
    public String getSceneName() { return sceneName; }
    public String getDescription() { return description; }
    public String getPlatform() { return platform; }
    public String getRoomConfigJson() { return roomConfigJson; }
    public long getCreatedAt() { return createdAt; }
    public long getUpdatedAt() { return updatedAt; }
    public long getTimestamp() { return updatedAt; }
    public int getObjectCount() { return objects.size(); }
    public List<PlacedObjectEntity> getObjects() { return Collections.unmodifiableList(objects); }
}
