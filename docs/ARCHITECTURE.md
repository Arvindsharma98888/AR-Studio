# System Architecture — AR-Studio (Review 2)

## 1. High-Level Architectural Overview

**AR-Studio** uses a decoupled, multi-layer client–server architecture built around a **Java Servlet REST Backend**, a **7-table normalized SQLite/Relational Storage engine**, a **Three.js + WebXR interactive 3D CAD/Interior Editor**, and companion **Android (ARCore)** and **iOS (ARKit)** native clients.

```text
+------------------------------------------------------------------------------+
|                        PRESENTATION & 3D ENGINE LAYER                        |
|   backend-servlet/src/main/webapp/                                           |
|   ├── index.html          (3-Column CAD Workspace + Accessible <dialog> UI)  |
|   ├── css/studio.css      (Dark Mode Theme, CSS Grid, Mobile/Tablet Drawers) |
|   ├── js/models.js        (16 PBR 3D Builders, 10 Presets, Dispose Guards)   |
|   ├── js/room.js          (RoomShellBuilder: Inward Cutaway Walls + 5 Kits)  |
|   ├── js/assistant.js     (Offline Rule-Based Spatial & Interior Advisor)    |
|   ├── js/ar.js            (WebXR immersive-ar Hit-Test + Honest Fallback)    |
|   └── js/editor.js        (Orbit/Transform Gizmos, Undo/Redo, GLTF I/O, API) |
+--------------------------------------+---------------------------------------+
                                       | HTTP / JSON / Multipart Binary
                                       v
+------------------------------------------------------------------------------+
|                       JAVA SERVLET & CONTROLLER LAYER                        |
|   backend-servlet/src/main/java/com/arstudio/servlet/                        |
|   ├── EmbeddedServletServer.java  (HTTP/Static + Origin-Checked CORS)        |
|   ├── SceneServlet.java           (GET / POST / PUT / DELETE /api/scenes)    |
|   ├── ProjectServlet.java         (GET / POST / PUT / DELETE + Duplicate)    |
|   ├── VersionServlet.java         (Snapshots & Point-in-Time Restore)        |
|   ├── AssetServlet.java           (GLB Magic-Byte / GLTF Upload Validation)  |
|   ├── ObjectCatalogServlet.java   (16-Model Catalog + Category/Search)       |
|   └── HealthServlet.java          (Diagnostics & Storage Engine Status)      |
+--------------------------------------+---------------------------------------+
                                       | SceneRepository Interface + JDBC/Store
                                       v
+------------------------------------------------------------------------------+
|                        DATABASE & PERSISTENCE LAYER                          |
|   backend-servlet/src/main/java/com/arstudio/backend/db/                     |
|   ├── DatabaseManager.java        (Schema v2 Migrations, ACID Transactions)  |
|   └── Entities: User, Project, Scene, PlacedObject, CatalogObject,           |
|                 Asset, ProjectVersion                                        |
|   Backing Store: SQLite JDBC (ar_studio_backend.db) + Atomic File Fallback   |
+------------------------------------------------------------------------------+
```

## 2. Frontend Module Architecture

- **`js/models.js`**: Builds 16 procedural PBR 3D geometries across 4 categories (`Primitives`: Cube, Sphere, Cylinder, Cone; `Furniture`: Chair, Table, Bed, Sofa, Wardrobe, Cabinet, Shelf; `Interior`: Door, Window, Rug; `Decorations`: Plant, Lamp), plus `GROUP` container nodes and `CUSTOM_GLB` loaded assets. Exposes `10` calibrated `MATERIAL_PRESETS` (`custom`, `wood`, `oak`, `walnut`, `metal`, `aluminum`, `glass`, `fabric`, `ceramic`, `plastic`, `concrete`) and recursive `disposeObject3D()` GPU memory cleanup.
- **`js/room.js`**: Implements `RoomShellBuilder` using single-sided inward-facing `THREE.FrontSide` wall planes so `OrbitControls` never gets occluded by exterior walls, plus 5 one-click architectural room templates (`empty`, `bedroom`, `living_room`, `office`, `kitchen`).
- **`js/editor.js`**: Central `ARStudioEditor` controller coordinating WebGL rendering (`PCFSoftShadowMap`), `PerspectiveCamera` + `OrthographicCamera` presets, `OrbitControls`, `TransformControls` (`W`/`E`/`R`), `BoxHelper`, `Raycaster` multi-selection (`Ctrl+Click`), object Grouping/Ungrouping, floor alignment, vertex-to-vertex spatial measurement (`m`/`cm`/`mm`), 40-state Undo/Redo history, `GLTFLoader`/`GLTFExporter` `.glb`/`.gltf` I/O, JSON export/import, PNG screenshots, Auto-Save, Project Dashboard, and Version History.
- **`js/assistant.js`**: Pure offline spatial layout heuristics (`generateDesignRecommendations`) analyzing room bounds, circulation spacing, wall proximity, lighting balance, and furniture completeness.
- **`js/ar.js`**: Standards-based WebXR `immersive-ar` hit-test controller with clean listener lifecycle and an explicit non-deceptive availability check (`checkAvailability`) displaying actionable diagnostics on unsupported desktop browsers.

## 3. Java Servlet & Entity Layer

- **Interface Separation**: Servlets depend on the `SceneRepository` interface rather than direct SQL strings inside HTTP handlers.
- **Validation & Security (`ServletSupport.java`, `AssetServlet.java`)**:
  - 4 MB JSON payload size guard (`400` / `413`).
  - Strict `#RRGGBB` hex color validation, finite coordinate/scale bounds, and sanitized `SceneEntity` fields.
  - Binary GLB magic header (`glTF`) and GLTF JSON verification with path-traversal protection and 3 MB upload limit.
  - Origin-checked CORS handling restricted to localhost/127.0.0.1 development origins.

## 4. Mobile Companions

- **`app/` (Android Java + ARCore + SQLite)**: Shares the OOP `ARGeometry` hierarchy (`PrimitiveGeometry`, `CompoundGeometry`) and local `AppDatabaseHelper` schema (`scenes`, `scene_objects`) with thread-safe `ARThreadPoolManager` lifecycle fixes.
- **`ios-client/` (Swift + ARKit + SceneKit)**: Implements plane detection, coaching overlay, raycast placement, and session interruption recovery (`ARViewController.swift`).
- **`web-ar/`**: Lightweight Safari Quick Look `.usdz` and standalone WebXR companion launcher.
