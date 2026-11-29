package com.arstudio.backend.db;

/**
 * Authenticated user entity stored in the Schema v3 `users` table.
 */
public class UserEntity {

    private final long id;
    private final String username;
    private final String displayName;
    private final String role;
    private final String passwordHash;
    private final long createdAt;

    public UserEntity(long id, String username, String displayName, String role, String passwordHash, long createdAt) {
        this.id = id;
        this.username = username != null ? username : "";
        this.displayName = displayName != null ? displayName : "";
        this.role = role != null ? role : "Designer";
        this.passwordHash = passwordHash != null ? passwordHash : "";
        this.createdAt = createdAt;
    }

    public long getId() { return id; }
    public String getUsername() { return username; }
    public String getDisplayName() { return displayName; }
    public String getRole() { return role; }
    public String getPasswordHash() { return passwordHash; }
    public long getCreatedAt() { return createdAt; }
}
