package com.arstudio.backend.db;

/**
 * Entity representing a 3D object placed inside a persistent AR Scene (scene_objects table).
 * Stores full 9-DOF transformation, PBR material properties, hierarchy parent reference,
 * and optional custom asset ID.
 */
public class PlacedObjectEntity {
    private long id;
    private long sceneId;
    private String objectType;
    private String objectName;
    private float posX;
    private float posY;
    private float posZ;
    private float rotX;
    private float rotY;
    private float rotZ;
    private float scaleX;
    private float scaleY;
    private float scaleZ;
    private String materialColor;
    private float roughness;
    private float metalness;
    private float opacity;
    private String materialPreset;
    private String parentUid;
    private long assetId;

    public PlacedObjectEntity(long id, long sceneId, String objectType, String objectName,
                              float posX, float posY, float posZ,
                              float rotX, float rotY, float rotZ,
                              float scaleX, float scaleY, float scaleZ,
                              String materialColor,
                              float roughness, float metalness, float opacity,
                              String materialPreset, String parentUid, long assetId) {
        this.id = id;
        this.sceneId = sceneId;
        this.objectType = objectType == null || objectType.isBlank() ? "CUBE" : objectType.trim().toUpperCase();
        this.objectName = objectName == null || objectName.isBlank() ? this.objectType : objectName.trim();
        this.posX = posX;
        this.posY = posY;
        this.posZ = posZ;
        this.rotX = rotX;
        this.rotY = rotY;
        this.rotZ = rotZ;
        this.scaleX = scaleX > 0 ? scaleX : 1.0f;
        this.scaleY = scaleY > 0 ? scaleY : 1.0f;
        this.scaleZ = scaleZ > 0 ? scaleZ : 1.0f;
        this.materialColor = materialColor == null || materialColor.isBlank() ? "#38bdf8" : materialColor.trim();
        this.roughness = clamp01(roughness, 0.35f);
        this.metalness = clamp01(metalness, 0.12f);
        this.opacity = clamp01(opacity, 1.0f);
        this.materialPreset = materialPreset == null || materialPreset.isBlank() ? "custom" : materialPreset.trim();
        this.parentUid = parentUid == null ? "" : parentUid.trim();
        this.assetId = Math.max(0L, assetId);
    }

    public PlacedObjectEntity(long id, long sceneId, String objectType, String objectName,
                              float posX, float posY, float posZ,
                              float rotX, float rotY, float rotZ,
                              float scaleX, float scaleY, float scaleZ,
                              String materialColor) {
        this(id, sceneId, objectType, objectName, posX, posY, posZ, rotX, rotY, rotZ,
                scaleX, scaleY, scaleZ, materialColor, 0.35f, 0.12f, 1.0f, "custom", "", 0L);
    }

    public PlacedObjectEntity(long id, long sceneId, String objectType,
                              float posX, float posY, float posZ, float rotY, float scale) {
        this(id, sceneId, objectType, objectType, posX, posY, posZ, 0f, rotY, 0f, scale, scale, scale, "#38bdf8");
    }

    private float clamp01(float val, float fallback) {
        if (Float.isNaN(val) || val < 0f || val > 1f) return fallback;
        return val;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getSceneId() { return sceneId; }
    public void setSceneId(long sceneId) { this.sceneId = sceneId; }
    public String getObjectType() { return objectType; }
    public String getObjectName() { return objectName; }
    public float getPosX() { return posX; }
    public float getPosY() { return posY; }
    public float getPosZ() { return posZ; }
    public float getRotX() { return rotX; }
    public float getRotY() { return rotY; }
    public float getRotZ() { return rotZ; }
    public float getScaleX() { return scaleX; }
    public float getScaleY() { return scaleY; }
    public float getScaleZ() { return scaleZ; }
    public float getScale() { return scaleX; }
    public String getMaterialColor() { return materialColor; }
    public float getRoughness() { return roughness; }
    public float getMetalness() { return metalness; }
    public float getOpacity() { return opacity; }
    public String getMaterialPreset() { return materialPreset; }
    public String getParentUid() { return parentUid; }
    public long getAssetId() { return assetId; }
}
