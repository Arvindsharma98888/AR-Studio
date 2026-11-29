package com.arstudio.backend.db;

/**
 * Custom checked exception thrown when a database or persistence operation fails
 * in the AR Studio Servlet backend.
 */
public class BackendDatabaseException extends Exception {
    public BackendDatabaseException(String message) {
        super(message);
    }

    public BackendDatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
