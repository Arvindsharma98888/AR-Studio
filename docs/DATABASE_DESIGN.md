# Database Design & Connectivity — AR-Studio (Schema v3)

## 1. Relational Schema v3 Overview

`DatabaseManager.java` (`backend-servlet/src/main/java/com/arstudio/backend/db/DatabaseManager.java`) implements an **8-table normalized relational schema** (`PRAGMA foreign_keys = ON`, `PRAGMA user_version = 3`) with `ON DELETE CASCADE` referential integrity, prepared SQL statements, and ACID transactions.

When executing with `sqlite-jdbc-3.45.3.0.jar` (`run-server.ps1` / `run-tests.ps1`), the live `SQLite-JDBC` driver backs all 8 tables (`users`, `sessions`, `projects`, `scenes`, `scene_objects`, `object_catalog`, `assets`, `project_versions`) and auto-imports any pre-existing `.store` data cleanly. In offline fallback mode without JDBC, `FileBacked-RelationalStore` enforces matching foreign-key checks and cascades.

## 2. Entity-Relationship (ER) Diagram

```mermaid
erDiagram
    USERS ||--o{ PROJECTS : owns
    PROJECTS ||--o{ SCENES : contains
    PROJECTS ||--o{ PROJECT_VERSIONS : snapshots
    PROJECTS ||--o{ ASSETS : stores
    SCENES ||--o{ SCENE_OBJECTS : places
    OBJECT_CATALOG ||--o{ SCENE_OBJECTS : classifies

    USERS {
        int id PK
        string username UK
        string display_name
        string role
        int created_at
    }
    PROJECTS {
        int id PK
        int user_id FK
        string project_name
        string description
        real room_width
        real room_length
        real room_height
        string wall_color
        string floor_color
        string thumbnail_data
        int created_at
        int updated_at
    }
    SCENES {
        int id PK
        int project_id FK
        string scene_name
        string description
        string platform
        string room_config_json
        int created_at
        int updated_at
        int object_count
    }
    SCENE_OBJECTS {
        int id PK
        int scene_id FK
        string object_type
        string object_name
        real position_x
        real position_y
        real position_z
        real rotation_x
        real rotation_y
        real rotation_z
        real scale_x
        real scale_y
        real scale_z
        string material_color
        real roughness
        real metalness
        real opacity
        string material_preset
        string parent_uid
        int asset_id
    }
    OBJECT_CATALOG {
        int id PK
        string object_name
        string object_type UK
        string category
        string description
        string default_color
        int triangles
        int compound
        real bounding_volume_m3
    }
    ASSETS {
        int id PK
        int project_id FK
        string asset_name
        string file_name
        string mime_type
        int file_size
        string storage_path
        int created_at
    }
    PROJECT_VERSIONS {
        int id PK
        int project_id FK
        int version_number
        string label
        string snapshot_json
        int created_at
    }
```

## 3. Normalized Table Definitions

### 3.1 `users` & `sessions`
- **`users`:** `id` `INTEGER PRIMARY KEY`, `username` `UNIQUE`, `display_name`, `role`, `password_hash` (PBKDF2WithHmacSHA256), `created_at`
- **`sessions`:** `token_hash` `TEXT PRIMARY KEY` (SHA-256 of session cookie/bearer token), `user_id` (`FK -> users(id) ON DELETE CASCADE`), `expires_at`, `created_at`

### 3.2 `projects`
- `id` `INTEGER PRIMARY KEY AUTOINCREMENT`
- `user_id` `INTEGER NOT NULL DEFAULT 1` (`FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE`)
- `project_name` `TEXT NOT NULL`
- `description` `TEXT NOT NULL DEFAULT ''`
- `room_width` `REAL NOT NULL DEFAULT 6.0`
- `room_length` `REAL NOT NULL DEFAULT 5.0`
- `room_height` `REAL NOT NULL DEFAULT 3.0`
- `wall_color` `TEXT NOT NULL DEFAULT '#1e293b'`
- `floor_color` `TEXT NOT NULL DEFAULT '#334155'`
- `thumbnail_data` `TEXT NOT NULL DEFAULT ''`
- `created_at` `INTEGER NOT NULL`
- `updated_at` `INTEGER NOT NULL`

### 3.3 `scenes`
- `id` `INTEGER PRIMARY KEY AUTOINCREMENT`
- `project_id` `INTEGER NOT NULL DEFAULT 1` (`FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE`)
- `scene_name` `TEXT NOT NULL`
- `description` `TEXT NOT NULL DEFAULT ''`
- `platform` `TEXT NOT NULL DEFAULT 'Web-AR'`
- `room_config_json` `TEXT NOT NULL DEFAULT '{}'`
- `created_at` `INTEGER NOT NULL`
- `updated_at` `INTEGER NOT NULL`
- `object_count` `INTEGER NOT NULL`

### 3.4 `scene_objects`
- `id` `INTEGER PRIMARY KEY AUTOINCREMENT`
- `scene_id` `INTEGER NOT NULL` (`FOREIGN KEY (scene_id) REFERENCES scenes(id) ON DELETE CASCADE`)
- `object_type` `TEXT NOT NULL`
- `object_name` `TEXT NOT NULL`
- `position_x`, `position_y`, `position_z` `REAL NOT NULL`
- `rotation_x`, `rotation_y`, `rotation_z` `REAL NOT NULL`
- `scale_x`, `scale_y`, `scale_z` `REAL NOT NULL`
- `material_color` `TEXT NOT NULL`
- `roughness` `REAL NOT NULL DEFAULT 0.35`
- `metalness` `REAL NOT NULL DEFAULT 0.12`
- `opacity` `REAL NOT NULL DEFAULT 1.0`
- `material_preset` `TEXT NOT NULL DEFAULT 'custom'`
- `parent_uid` `TEXT NOT NULL DEFAULT ''`
- `asset_id` `INTEGER NOT NULL DEFAULT 0`

### 3.5 `object_catalog`
- `id` `INTEGER PRIMARY KEY AUTOINCREMENT`
- `object_name` `TEXT NOT NULL`
- `object_type` `TEXT NOT NULL UNIQUE`
- `category` `TEXT NOT NULL DEFAULT 'Primitives'` (`Primitives`, `Furniture`, `Interior`, `Decorations`)
- `description` `TEXT NOT NULL`
- `default_color` `TEXT NOT NULL`
- `triangles` `INTEGER NOT NULL`
- `compound` `INTEGER NOT NULL`
- `bounding_volume_m3` `REAL NOT NULL`

### 3.6 `assets`
- `id` `INTEGER PRIMARY KEY AUTOINCREMENT`
- `project_id` `INTEGER NOT NULL DEFAULT 1` (`FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE`)
- `asset_name`, `file_name`, `mime_type`, `storage_path` `TEXT NOT NULL`
- `file_size`, `created_at` `INTEGER NOT NULL`

### 3.7 `project_versions`
- `id` `INTEGER PRIMARY KEY AUTOINCREMENT`
- `project_id` `INTEGER NOT NULL` (`FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE`)
- `version_number` `INTEGER NOT NULL`
- `label`, `snapshot_json` `TEXT NOT NULL`
- `created_at` `INTEGER NOT NULL`

## 4. Transactional Integrity & Schema Migrations

1. **Idempotent v1 -> v2 Migration**: On startup, `DatabaseManager` inspects `PRAGMA user_version`. Legacy databases with `user_version < 2` have missing columns (`project_id`, `room_config_json`, `roughness`, `metalness`, `opacity`, `material_preset`, `parent_uid`, `asset_id`, `category`) safely added via `ALTER TABLE`, and new tables created without erasing prior Review 1/early Review 2 user scenes.
2. **Atomic Scene Saves & Updates**: `POST /api/scenes` and `PUT /api/scenes?id={id}` execute inside explicit SQL transactions (`setAutoCommit(false)` -> insert/update header -> replace child `scene_objects` -> `commit()`, with `rollback()` on failure).
3. **16 Seeded Catalog Types + Hierarchy/Asset Types**: `CUBE`, `SPHERE`, `CYLINDER`, `CONE`, `CHAIR`, `TABLE`, `BED`, `SOFA`, `WARDROBE`, `CABINET`, `SHELF`, `DOOR`, `WINDOW`, `RUG`, `PLANT`, `LAMP` (plus `GROUP` and `CUSTOM_GLB` for hierarchical grouping and imported 3D assets).
