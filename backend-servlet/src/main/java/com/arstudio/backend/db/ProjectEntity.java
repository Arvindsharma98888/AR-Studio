package com.arstudio.backend.db;

/**
 * Entity representing a user design project (projects table) containing
 * room dimensions, thumbnail preview, and linked scenes/versions.
 */
public class ProjectEntity {
    private long id;
    private long userId;
    private String projectName;
    private String description;
    private float roomWidth;
    private float roomLength;
    private float roomHeight;
    private String wallColor;
    private String floorColor;
    private String thumbnailData;
    private long createdAt;
    private long updatedAt;

    public ProjectEntity(long id, long userId, String projectName, String description,
                         float roomWidth, float roomLength, float roomHeight,
                         String wallColor, String floorColor, String thumbnailData,
                         long createdAt, long updatedAt) {
        this.id = id;
        this.userId = userId > 0 ? userId : 1L;
        this.projectName = projectName;
        this.description = description == null ? "" : description.trim();
        this.roomWidth = roomWidth > 0 ? roomWidth : 6.0f;
        this.roomLength = roomLength > 0 ? roomLength : 5.0f;
        this.roomHeight = roomHeight > 0 ? roomHeight : 3.0f;
        this.wallColor = wallColor == null || wallColor.isBlank() ? "#1e293b" : wallColor.trim();
        this.floorColor = floorColor == null || floorColor.isBlank() ? "#334155" : floorColor.trim();
        this.thumbnailData = thumbnailData == null ? "" : thumbnailData;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt > 0 ? updatedAt : createdAt;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getUserId() { return userId; }
    public String getProjectName() { return projectName; }
    public String getDescription() { return description; }
    public float getRoomWidth() { return roomWidth; }
    public float getRoomLength() { return roomLength; }
    public float getRoomHeight() { return roomHeight; }
    public String getWallColor() { return wallColor; }
    public String getFloorColor() { return floorColor; }
    public String getThumbnailData() { return thumbnailData; }
    public long getCreatedAt() { return createdAt; }
    public long getUpdatedAt() { return updatedAt; }
}
