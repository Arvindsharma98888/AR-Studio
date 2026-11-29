package com.arstudio.backend.db;

/**
 * Entity representing a versioned snapshot of a project (project_versions table).
 */
public class ProjectVersionEntity {
    private long id;
    private long projectId;
    private int versionNumber;
    private String label;
    private String snapshotJson;
    private long createdAt;

    public ProjectVersionEntity(long id, long projectId, int versionNumber, String label,
                                String snapshotJson, long createdAt) {
        this.id = id;
        this.projectId = projectId;
        this.versionNumber = versionNumber;
        this.label = label == null || label.isBlank() ? "Auto Snapshot" : label.trim();
        this.snapshotJson = snapshotJson == null ? "{}" : snapshotJson;
        this.createdAt = createdAt;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getProjectId() { return projectId; }
    public int getVersionNumber() { return versionNumber; }
    public String getLabel() { return label; }
    public String getSnapshotJson() { return snapshotJson; }
    public long getCreatedAt() { return createdAt; }
}
