# AR-Studio — Phase Zero Complete Project Audit

**Audit Date:** 2026-11-29  
**Audited Repository:** `https://github.com/Arvindsharma98888/AR-Studio`  
**Audited Baseline Commit:** `3115c63` (Backup branch created: `backup/pre-master-upgrade-3115c63`)

---

## 1. Existing Architecture Overview

| Module / Directory | Purpose & Observed Implementation |
| :--- | :--- |
| `backend-servlet/src/main/webapp/` | Single-page Three.js (`v0.186.1` vendored) 3D editor (`index.html`, `css/studio.css`, `js/editor.js`, `js/models.js`, `js/ar.js`) using native `<dialog>` modals and local ES module importmaps. |
| `backend-servlet/src/main/java/com/arstudio/servlet/` | Jakarta Servlet 6.0 compatible REST controllers (`SceneServlet`, `ObjectCatalogServlet`, `HealthServlet`), recursive-descent `JsonUtil`, and standalone `EmbeddedServletServer` (`com.sun.net.httpserver.HttpServer`). |
| `backend-servlet/src/main/java/com/arstudio/backend/db/` | Thread-safe `DatabaseManager` implementing 3 tables (`scenes`, `scene_objects`, `object_catalog`) with `SQLite-JDBC` support when `sqlite-jdbc.jar` is on classpath and atomic disk-backed relational fallback (`ar_studio_cloud.db.store`) for standalone JDK runs. |
| `backend-servlet/src/test/java/` | `Review2TestSuite.java` (13 automated Java tests covering OOP geometry, custom exceptions, DB CRUD, GET/POST/PUT/DELETE Servlets, catalog, health, invalid inputs, multi-object scenes, restart persistence, and live HTTP assets). |
| `app/` | Native Android Java + Google ARCore 1.41 + Sceneform 1.23 + SQLite (`AppDatabaseHelper`, `SceneDaoImpl`, `ARThreadPoolManager`) + `ARGeometryAndExceptionTest.java`. |
| `ios-client/` | Native Swift + ARKit + SceneKit source (`ARViewController.swift`, `ARPlaneManager.swift`, `ObjectGeometryFactory.swift`). |
| `web-ar/` | Standalone Node.js + Three.js + USDZ Safari Quick Look server (`server.js`). |
| `docs/screenshots/` | 5 captured screenshots from the Review 2 baseline. |

---

## 2. Independently Verified Working Baseline Features

Baseline tests were re-executed on commit `3115c63`:
- **Java Backend Suite (`backend-servlet\run-tests.ps1`):** **13 passed, 0 failed** (verified on JDK 26.0.1).
- **Working Editor & Backend Capabilities:**
  - 7 procedural 3D models (`CUBE`, `SPHERE`, `CYLINDER`, `CONE`, `CHAIR`, `TABLE`, `PLANT`).
  - `OrbitControls`, `TransformControls` (`getHelper()`), `GridHelper`, `AxesHelper`, `BoxHelper`, `Raycaster` selection.
  - Scene Hierarchy click-selection, Position/Rotation/Scale XYZ inputs, Color picker, Duplicate, Reset Transform, Delete, Undo/Redo (`Ctrl+Z` / `Ctrl+Shift+Z`).
  - `GET/POST/PUT/DELETE /api/scenes`, `GET /api/objects`, `GET /api/health`, JSON export/import.
  - Mobile drawer UI (`390x844`) and honest WebXR `immersive-ar` availability check.

---

## 3. Identified Bugs & Code-Level Defects

1. **WebGL GPU Memory Leak (`js/editor.js`):** `deleteSelected()` and `clearAllObjects()` remove groups from `this.scene` without traversing and calling `geometry.dispose()` / `material.dispose()`.
2. **WebXR Duplicate Select Listener (`js/ar.js`):** `enterAR()` calls `this.renderer.xr.getController(0)` and attaches a new `'select'` event listener plus `this.scene.add(controller)` on every entry without deduplicating or removing on `cleanupSession()`.
3. **Missing Required Keyboard Shortcuts (`js/editor.js`):** `Ctrl+Y` (Redo), `Ctrl+D` (Duplicate), and `Ctrl+S` (Save) are not bound (only `Ctrl+Shift+Z` was bound for Redo).
4. **Standalone SQLite Driver Absence (`backend-servlet/`):** Without `sqlite-jdbc.jar` in `backend-servlet/lib/`, standalone `run-server.ps1` falls back to `FileBacked-RelationalStore` (`.store`) rather than executing real SQLite `PreparedStatement` queries.
5. **No Database Schema Migration Versioning:** `DatabaseManager` uses `CREATE TABLE IF NOT EXISTS` without `PRAGMA user_version` or incremental `ALTER TABLE` migrations, risking schema drift when adding `users`, `projects`, `assets`, and `project_versions`.
6. **Missing `.glb`/`.gltf` Static MIME Mapping (`EmbeddedServletServer.java`):** `resolveMimeType()` does not map `.glb` (`model/gltf-binary`) or `.gltf` (`model/gltf+json`).

---

## 4. Security Issues Identified

1. **Unbounded Request Body Read (`SceneServlet.readBody`):** `BufferedReader.readLine()` reads indefinitely without a payload size limit, risking memory exhaustion on oversized `POST`/`PUT` requests.
2. **Unvalidated `materialColor` on Server (`SceneServlet.java`):** Backend accepts arbitrary strings for `materialColor` instead of validating `#RRGGBB` hex format.
3. **Internal Error Leakage (`SceneServlet.java` / `HealthServlet.java`):** `500` responses echo raw `e.getMessage()`, which can expose local file paths or SQL exception details.
4. **Overly Permissive CORS (`*`):** `Access-Control-Allow-Origin: *` is applied indiscriminately; should be configurable/restricted to local/allowed origins with explicit headers.
5. **Untrusted File Import Hardening Needed:** Upcoming GLB/GLTF/JSON imports require file size caps, extension/magic-byte validation, and strict JSON schema checks.

---

## 5. Missing Features vs. Target Master Specification

1. **Project Dashboard & Multi-Project Persistence:** Missing `projects`, `users` (optional/local workspace profile), `assets`, and `project_versions` tables, plus `ProjectServlet`, `AssetServlet`, `VersionServlet`, search/sort/duplicate/thumbnail cards.
2. **Advanced 3D Editor Capabilities:**
   - Multi-object selection, Group/Ungroup, Parent-Child hierarchy, Grid snapping, Alignment tools.
   - PBR Material Editor (Roughness, Metalness, Opacity/Transparency, presets: Wood, Dark Wood, Oak, Walnut, Metal, Glass, Plastic, Concrete, Fabric).
   - Lighting & Environment controls (Ambient/Directional/Point toggles & intensity, background color, ground/grid/axes visibility toggles).
   - Camera presets (Front, Back, Top, Side) and Perspective/Orthographic camera toggle.
   - Measurement System (Width/Height/Depth readout, Distance measurement tool, `mm`/`cm`/`m` unit conversion, dimension labels).
   - GLB/GLTF Import & Export + Screenshot PNG export.
3. **Furniture & Room Planner:** Room width/length/height, walls/floor configuration, doors/windows, expanded furniture catalog (Bed, Sofa, Wardrobe, Cabinet, Shelf, Rug, Lamp), and room templates (Bedroom, Living Room, Office, Kitchen, Empty Room).
4. **Productivity Features:** Auto-save, manual save, project version history & restore, scene duplication, optional rule-based local AI layout assistant (no external paid APIs/keys).
5. **Documentation & Verification Matrix:** Missing `docs/ARCHITECTURE.md`, `docs/DATABASE_DESIGN.md`, `docs/API_DOCUMENTATION.md`, `docs/TESTING_REPORT.md`, `docs/USER_GUIDE.md`, and multi-viewport Playwright checks at `390x844`, `768x1024`, `1366x768`, `1920x1080`.

---

## 6. Technical Limitations in Current Environment

- **No Physical ARCore Android Device Attached:** WebXR `immersive-ar` hit-testing cannot be physically executed on a Windows desktop; desktop environments will honestly report WebXR unavailability while keeping full WebXR code ready for Android Chrome over HTTPS/localhost.
- **No Internet-Free Maven Central JAR Fetch in Sandbox:** `sqlite-jdbc.jar` must either be checked locally or run with `DatabaseManager`'s JDBC + atomic relational fallback cleanly preserved; if Maven/Gradle runs offline without cached JARs, standalone JDK compilation remains guaranteed.
- **No Android/macOS Native Build Verification Here:** `app/` (Android) and `ios-client/` (Xcode) cannot be compiled on this Windows sandbox without SDK/macOS.

---

## 7. Recommended Phased Implementation Order

1. **Phase 1 — Baseline Hardening & Bug Fixes:** Fix GPU `.dispose()` leaks, WebXR duplicate controller listener, keyboard shortcuts (`Ctrl+Y`, `Ctrl+D`, `Ctrl+S`), backend body size limits, hex color validation, safe error messages, and verify baseline passing.
2. **Phase 2 — Database Schema Evolution & Java Servlets:** Add migrations (`PRAGMA user_version` / JSON store v3) for `projects`, `project_versions`, `assets` alongside `scenes`, `scene_objects`, `object_catalog`; implement `ProjectServlet`, `AssetServlet`, `VersionServlet` + `docs/API_DOCUMENTATION.md`.
3. **Phase 3 — Professional 3D Editor & GLTF/Measurement Upgrades:** Vendor `GLTFLoader.js` & `GLTFExporter.js`, add multi-select, group/ungroup, grid snap, alignment, PBR material sliders/presets, lighting/camera presets (Ortho/Perspective), measurement tool (`mm`/`cm`/`m`), and PNG screenshot export.
4. **Phase 4 — WebXR AR Refinements:** Clean AR session lifecycle, loading state, move/rotate/scale placed objects inside AR overlay, honest desktop fallback.
5. **Phase 5 — Project Dashboard, Furniture Room Planner & Productivity:** Build Dashboard view (search, sort, thumbnails, duplicate, delete, open), Room Planner (walls, floor, doors, windows, templates), expanded furniture catalog, auto-save, version history restore, and offline Design Assistant.
6. **Phase 6 — Security, Performance & Comprehensive Testing:** Expand `Review2TestSuite` + multi-viewport Playwright E2E suite (`390x844`, `768x1024`, `1366x768`, `1920x1080`) + capture fresh real screenshots.
7. **Phase 7 — Documentation & 14-Slide Presentation:** Complete all `docs/*.md`, `README.md`, `TEAM_CONTRIBUTIONS.md`, generate the 14-slide presentation under `AR_Studio_College_Submission/`, and push verified commits to GitHub.
