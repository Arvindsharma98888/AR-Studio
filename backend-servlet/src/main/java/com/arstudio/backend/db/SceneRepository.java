package com.arstudio.backend.db;

import java.util.List;

/**
 * Repository contract for AR Studio relational scene, object, and catalog persistence.
 */
public interface SceneRepository {
    SceneEntity saveScene(SceneEntity scene) throws BackendDatabaseException;
    SceneEntity updateScene(long id, SceneEntity scene) throws BackendDatabaseException;
    SceneEntity findById(long id) throws BackendDatabaseException;
    List<SceneEntity> findAll() throws BackendDatabaseException;
    boolean deleteById(long id) throws BackendDatabaseException;
    int count() throws BackendDatabaseException;
    List<CatalogObjectEntity> listCatalog() throws BackendDatabaseException;
    String getStorageEngineName();
}
