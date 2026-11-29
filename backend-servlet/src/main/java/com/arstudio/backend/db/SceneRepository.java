package com.arstudio.backend.db;

import java.util.List;

/**
 * Repository contract for AR Studio relational scene, project, asset, version, and catalog persistence.
 */
public interface SceneRepository {
    // Scenes
    SceneEntity saveScene(SceneEntity scene) throws BackendDatabaseException;
    SceneEntity updateScene(long id, SceneEntity scene) throws BackendDatabaseException;
    SceneEntity findById(long id) throws BackendDatabaseException;
    List<SceneEntity> findAll() throws BackendDatabaseException;
    List<SceneEntity> findByProjectId(long projectId) throws BackendDatabaseException;
    boolean deleteById(long id) throws BackendDatabaseException;
    int count() throws BackendDatabaseException;

    // Users & Sessions
    UserEntity registerUser(String username, String displayName, String passwordHash) throws BackendDatabaseException;
    UserEntity findUserByUsername(String username) throws BackendDatabaseException;
    UserEntity findUserById(long id) throws BackendDatabaseException;
    void createSession(String tokenHash, long userId, long expiresAt) throws BackendDatabaseException;
    UserEntity findUserBySessionTokenHash(String tokenHash) throws BackendDatabaseException;
    void deleteSession(String tokenHash) throws BackendDatabaseException;

    // Projects (with ownership scoping)
    ProjectEntity saveProject(ProjectEntity project) throws BackendDatabaseException;
    ProjectEntity updateProject(long id, ProjectEntity project) throws BackendDatabaseException;
    ProjectEntity findProjectById(long id) throws BackendDatabaseException;
    List<ProjectEntity> listProjects(String query, String sort) throws BackendDatabaseException;
    List<ProjectEntity> listProjectsForUser(long userId, String query, String sort) throws BackendDatabaseException;
    ProjectEntity duplicateProject(long id) throws BackendDatabaseException;
    boolean deleteProjectById(long id) throws BackendDatabaseException;
    int countProjects() throws BackendDatabaseException;

    // Versions
    ProjectVersionEntity saveVersion(long projectId, String label, String snapshotJson) throws BackendDatabaseException;
    List<ProjectVersionEntity> listVersions(long projectId) throws BackendDatabaseException;
    ProjectVersionEntity findVersionById(long id) throws BackendDatabaseException;
    boolean deleteVersionById(long id) throws BackendDatabaseException;

    // Custom 3D Assets
    AssetEntity saveAsset(AssetEntity asset) throws BackendDatabaseException;
    List<AssetEntity> listAssets(long projectId) throws BackendDatabaseException;
    AssetEntity findAssetById(long id) throws BackendDatabaseException;
    boolean deleteAssetById(long id) throws BackendDatabaseException;

    // Catalog & Diagnostics
    List<CatalogObjectEntity> listCatalog() throws BackendDatabaseException;
    int getSchemaVersion();
    String getStorageEngineName();
}
