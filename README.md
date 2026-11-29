# AR Studio — Interactive 3D Scene Editor, Java Servlet Backend & Cross-Platform AR Suite

[![Java](https://img.shields.io/badge/Backend-Java_17%2B_%2F_Jakarta_Servlet_6.0-orange.svg)](https://jakarta.ee/)
[![Three.js](https://img.shields.io/badge/3D_Engine-Three.js_WebGL_%2B_WebXR-cyan.svg)](https://threejs.org/)
[![Android](https://img.shields.io/badge/Android-ARCore_%2B_SQLite-green.svg)](https://developer.android.com/)
[![iOS](https://img.shields.io/badge/iOS-ARKit_6_%2B_SceneKit-lightgrey.svg)](https://developer.apple.com/augmented-reality/)

---

## 1. Project Introduction
**AR Studio** is a full-stack B.Tech Review 2 engineering project combining a **Three.js WebGL 3D Scene Editor**, a **Java Servlet REST Backend** with relational database persistence, **WebXR spatial AR**, and native **Android (ARCore)** / **iOS (ARKit)** client implementations. Users can construct multi-object 3D environments (Cube, Sphere, Cylinder, Cone, Chair, Table, Plant), transform objects in 3D space with interactive gizmos or numeric inspectors, customize PBR material colors, save complete scenes to the database, reload them across server restarts, and export/import JSON scene layouts.

## 2. Problem Statement
Conventional student AR/3D prototypes often fail in two ways:
1. They display static pages or mockups where "Save" only stores a scene name without preserving placed objects, coordinates, rotations, scales, or colors.
2. Native AR clients crash on missing AR services, permission races, or unhandled multi-touch conflicts.

## 3. Project Objectives & Proposed Solution
- Provide a **real, working Three.js 3D editor** with `OrbitControls`, `TransformControls`, `Raycaster` selection, `BoxHelper` outlines, Undo/Redo, keyboard shortcuts, and an inspector panel.
- Implement **genuine Java Servlets** (`GET`, `POST`, `PUT`, `DELETE`) backed by a normalized **3-table relational schema** (`scenes`, `scene_objects`, `object_catalog`) with foreign keys, prepared statements, and ACID transactions.
- Ensure **complete round-trip persistence** where saved scenes survive server restarts and restore exact 9-DOF object transforms and colors.
- Deliver **responsive desktop and mobile UI/UX** plus standards-based **WebXR `immersive-ar`** hit-testing (with an honest compatibility fallback rather than fake surface detection).

## 4. Technology Stack
| Layer | Technologies |
| :--- | :--- |
| **Frontend 3D Editor** | HTML5, Modern CSS3 (`color-scheme: dark`, CSS Grid, `<dialog>`), ES Modules, Three.js (`WebGLRenderer`, `OrbitControls`, `TransformControls`, `Raycaster`, `BoxHelper`), WebXR Device API |
| **Java Backend** | Java 17+ / JDK 26, Jakarta Servlet 6.0 (`HttpServlet`), `EmbeddedServletServer` (`com.sun.net.httpserver.HttpServer`), Maven WAR (`pom.xml`, `WEB-INF/web.xml`) |
| **Database** | SQLite JDBC (`org.xerial:sqlite-jdbc`) + zero-dependency atomic disk-backed relational fallback (`DatabaseManager`), Android `SQLiteOpenHelper` (`AppDatabaseHelper`) |
| **Native Mobile** | Android (Java, Google ARCore, Sceneform, `ARThreadPoolManager`), iOS (Swift, ARKit, SceneKit) |
| **Testing & QA** | Automated Java Test Suite (`Review2TestSuite`), Android JUnit 4 (`ARGeometryAndExceptionTest`), Headless Chrome Playwright E2E Suite |

## 5. Complete Folder Structure
```text
ARStudio/
├── backend-servlet/                  # Java Servlet Backend, DB & Interactive 3D Editor
│   ├── pom.xml                       # Maven WAR build (Jakarta Servlet 6.0 + SQLite JDBC)
│   ├── run-server.ps1                # Compile & start Servlet server on http://localhost:8080
│   ├── run-tests.ps1                 # Compile & run 13 automated Java tests
│   ├── servlet-api-compat/           # Standalone Jakarta Servlet compile-time bridge
│   └── src/
│       ├── main/java/com/arstudio/
│       │   ├── backend/db/           # DatabaseManager, SceneRepository, SceneEntity, PlacedObjectEntity, CatalogObjectEntity
│       │   └── servlet/              # SceneServlet, ObjectCatalogServlet, HealthServlet, JsonUtil, EmbeddedServletServer
│       ├── main/webapp/
│       │   ├── index.html            # 4-zone CAD/3D Editor + native <dialog> modals
│       │   ├── css/studio.css        # Responsive dark UI + mobile drawer styles
│       │   ├── js/                   # editor.js, models.js (7 3D builders), ar.js (WebXR hit-test)
│       │   ├── vendor/three/         # Local vendored Three.js ES modules (offline-safe)
│       │   └── WEB-INF/web.xml       # Servlet deployment descriptor
│       └── test/java/com/arstudio/backend/Review2TestSuite.java
├── app/                              # Android Java + ARCore + SQLite client
├── ios-client/                       # iOS Swift + ARKit + SceneKit client
├── web-ar/                           # Standalone Three.js + USDZ Safari Quick Look server
├── docs/screenshots/                 # Verified Review 2 application screenshots
├── TEAM_CONTRIBUTIONS.md             # Team roles, integration matrix & Git workflow
├── ARStudio_Review2_Presentation.pptx# 14-slide Review 2 presentation
└── README.md
```

## 6. Architecture Explanation
1. **Left Sidebar:** Category-filtered 7-object library (`All`, `Primitives`, `Grouped 3D`) and live **Scene Hierarchy** tree synced with the 3D scene graph.
2. **Center 3D Viewport:** `PerspectiveCamera`, `GridHelper`, `AxesHelper`, shadow-casting lighting, `OrbitControls`, `TransformControls` gizmos (`W`/`E`/`R`), and `Raycaster` click selection.
3. **Right Inspector:** Live two-way binding for Object Name, Position `(X, Y, Z)`, Rotation `(X, Y, Z)` in degrees, Scale `(X, Y, Z)`, PBR Material Color picker, Duplicate, Reset Transform, and Delete.
4. **Java Servlet & Database Layer:** `SceneServlet` validates JSON payloads via recursive-descent `JsonUtil` and delegates atomic transactional reads/writes to `DatabaseManager`.

## 7. Database Schema
```sql
CREATE TABLE IF NOT EXISTS scenes (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  scene_name TEXT NOT NULL,
  description TEXT NOT NULL DEFAULT '',
  platform TEXT NOT NULL DEFAULT 'Web-AR',
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  object_count INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS scene_objects (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  scene_id INTEGER NOT NULL,
  object_type TEXT NOT NULL,
  object_name TEXT NOT NULL,
  position_x REAL NOT NULL, position_y REAL NOT NULL, position_z REAL NOT NULL,
  rotation_x REAL NOT NULL, rotation_y REAL NOT NULL, rotation_z REAL NOT NULL,
  scale_x REAL NOT NULL,    scale_y REAL NOT NULL,    scale_z REAL NOT NULL,
  material_color TEXT NOT NULL,
  FOREIGN KEY (scene_id) REFERENCES scenes(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS object_catalog (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  object_name TEXT NOT NULL,
  object_type TEXT NOT NULL UNIQUE,
  description TEXT NOT NULL,
  default_color TEXT NOT NULL,
  triangles INTEGER NOT NULL,
  compound INTEGER NOT NULL,
  bounding_volume_m3 REAL NOT NULL
);
```

## 8. Database Connectivity
- **`DatabaseManager` (Servlet Backend):** Thread-safe Singleton enabling `PRAGMA foreign_keys = ON;`, using `PreparedStatement` and `conn.setAutoCommit(false)` / `commit()` / `rollback()` when `org.sqlite.JDBC` is on the classpath (Maven/Tomcat), and automatically persisting to an atomic disk-backed relational store (`ar_studio_cloud.db.store`) when run standalone on JDK 17+.
- **`AppDatabaseHelper` & `SceneDaoImpl` (Android):** Enables `setForeignKeyConstraintsEnabled(true)` in `onConfigure()`, executes multi-object saves inside `beginTransaction()` / `setTransactionSuccessful()`, and dispatches DB I/O asynchronously via `ARThreadPoolManager`.

## 9. Servlet API Documentation
| Method & Endpoint | Behavior | Status Codes |
| :--- | :--- | :--- |
| `GET /api/health` | Returns service health, active storage engine, saved scene count, catalog count | `200`, `500` |
| `GET /api/objects` | Returns all 7 objects from `object_catalog` with OOP triangle & volume metrics | `200`, `500` |
| `GET /api/scenes` | Lists all saved scenes ordered by `updated_at DESC` | `200`, `500` |
| `GET /api/scenes?id={id}` | Returns complete scene metadata and all child `scene_objects` | `200`, `400`, `404` |
| `POST /api/scenes` | Validates & creates a new scene with all placed objects transactionally | `201`, `400` |
| `PUT /api/scenes?id={id}` | Replaces scene metadata and `scene_objects` transactionally | `200`, `400`, `404` |
| `DELETE /api/scenes?id={id}` | Deletes scene and cascades removal to child `scene_objects` | `200`, `400`, `404` |

## 10. Installation Requirements
- **Required:** JDK 17 or newer (`javac` and `java` available in terminal) + modern browser (Chrome, Edge, Firefox, Safari).
- **Optional:** Apache Maven 3.9+ / Apache Tomcat 10.1+ (for `.war` deployment), Android Studio (for Android `.apk` rebuild), Xcode 15+ on macOS (for iOS build).

## 11. Step-by-Step Setup
```powershell
git clone https://github.com/Arvindsharma98888/AR-Studio.git
cd AR-Studio\backend-servlet
```

## 12. Commands to Run the Backend
```powershell
.\run-server.ps1
```
Output confirms: `AR Studio Servlet Server running at http://localhost:8080`.

## 13. How to Open the Web Application
1. Keep `.\run-server.ps1` running.
2. Open **http://localhost:8080** in Google Chrome, Microsoft Edge, or mobile Chrome (on the same network or via ADB port forwarding `adb reverse tcp:8080 tcp:8080` for WebXR).

## 14. How to Test APIs
```powershell
# Health & Object Catalog
Invoke-RestMethod http://localhost:8080/api/health
Invoke-RestMethod http://localhost:8080/api/objects

# Create -> Retrieve -> Update -> Delete
$body = '{"sceneName":"API Test","objects":[{"objectType":"CHAIR","posX":0.5,"rotY":45,"materialColor":"#ef4444"}]}'
$created = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/scenes -ContentType "application/json" -Body $body
Invoke-RestMethod "http://localhost:8080/api/scenes?id=$($created.id)"
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/api/scenes?id=$($created.id)" -ContentType "application/json" -Body '{"sceneName":"API Updated","objects":[]}'
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/api/scenes?id=$($created.id)"
```

## 15. How to Run Automated Tests
```powershell
cd backend-servlet
.\run-tests.ps1
```
Executes all **13 automated Java tests** (OOP polymorphism, custom exceptions, DB CRUD, POST/GET/PUT/DELETE Servlets, catalog, health, invalid inputs, multi-object 9-DOF scenes, restart persistence, and live HTTP ES-module serving).

## 16. Known Limitations
- **WebXR AR on Desktop:** Desktop Windows/macOS browsers typically lack `immersive-ar` hardware/runtime support; clicking **AR Mode** on desktop presents an honest compatibility dialog rather than faking spatial tracking with a plain webcam. Full WebXR hit-test AR requires an ARCore-capable Android device over **HTTPS** or `localhost` (via `adb reverse`).
- **Android/iOS Native Compilation:** Native Gradle APK rebuilds and Xcode `.ipa` builds require local Android SDK / macOS Xcode toolchains.

## 17. Screenshots
Screenshots captured directly from the running Review 2 application (`http://localhost:8080`):
- [Desktop 3D Editor](docs/screenshots/01_desktop_3d_editor.png)
- [Saved Scenes Load/Delete Modal](docs/screenshots/02_saved_scenes_dialog.png)
- [Honest WebXR AR Fallback Dialog](docs/screenshots/03_ar_honest_fallback.png)
- [Mobile 3D Viewport (390x844)](docs/screenshots/04_mobile_viewport.png)
- [Mobile Transform Inspector](docs/screenshots/05_mobile_inspector.png)
