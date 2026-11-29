package com.arstudio.backend.db;

/**
 * Entity representing a validated custom GLB/GLTF 3D asset (assets table).
 */
public class AssetEntity {
    private long id;
    private long projectId;
    private String assetName;
    private String fileName;
    private String mimeType;
    private long fileSize;
    private String storagePath;
    private long createdAt;

    public AssetEntity(long id, long projectId, String assetName, String fileName,
                       String mimeType, long fileSize, String storagePath, long createdAt) {
        this.id = id;
        this.projectId = projectId > 0 ? projectId : 1L;
        this.assetName = assetName;
        this.fileName = fileName;
        this.mimeType = mimeType;
        this.fileSize = fileSize;
        this.storagePath = storagePath;
        this.createdAt = createdAt;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getProjectId() { return projectId; }
    public String getAssetName() { return assetName; }
    public String getFileName() { return fileName; }
    public String getMimeType() { return mimeType; }
    public long getFileSize() { return fileSize; }
    public String getStoragePath() { return storagePath; }
    public long getCreatedAt() { return createdAt; }
}
