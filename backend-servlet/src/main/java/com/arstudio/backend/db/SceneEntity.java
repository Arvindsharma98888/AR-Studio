package com.arstudio.backend.db;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Master entity representing a saved AR Scene with its placed 3D objects.
 */
public class SceneEntity {
    private long id;
    private String sceneName;
    private String platform;
    private long timestamp;
    private final List<PlacedObjectEntity> objects;

    public SceneEntity(long id, String sceneName, String platform, long timestamp, List<PlacedObjectEntity> objects) {
        this.id = id;
        this.sceneName = sceneName;
        this.platform = platform == null || platform.isBlank() ? "Android" : platform;
        this.timestamp = timestamp;
        this.objects = objects == null ? new ArrayList<>() : new ArrayList<>(objects);
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getSceneName() { return sceneName; }
    public String getPlatform() { return platform; }
    public long getTimestamp() { return timestamp; }
    public int getObjectCount() { return objects.size(); }
    public List<PlacedObjectEntity> getObjects() { return Collections.unmodifiableList(objects); }
}
