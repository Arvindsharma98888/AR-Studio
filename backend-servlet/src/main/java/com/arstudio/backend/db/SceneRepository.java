package com.arstudio.backend.db;

import java.util.List;

/**
 * Generic repository contract for Servlet backend persistence.
 */
public interface SceneRepository {
    SceneEntity saveScene(SceneEntity scene) throws BackendDatabaseException;
    SceneEntity findById(long id) throws BackendDatabaseException;
    List<SceneEntity> findAll() throws BackendDatabaseException;
    boolean deleteById(long id) throws BackendDatabaseException;
    int count() throws BackendDatabaseException;
    String getStorageEngineName();
}
