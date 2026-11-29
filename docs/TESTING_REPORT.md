# Testing & Verification Report — AR-Studio (Review 2)

This report records **exact executed test runs** against the final verified Review 2 codebase (`backend-servlet/`).

## 1. Automated Java Backend, DB & Servlet Suite (`Review2TestSuite.java`)

- **Command Executed:** `powershell -NoProfile -ExecutionPolicy Bypass -File backend-servlet\run-tests.ps1` (with JDK 26.0.1)
- **Result:** **`Summary: 15 passed, 0 failed`** (exit code `0`)

| # | Test Case | Status | Verified Scope |
| :--- | :--- | :---: | :--- |
| 1 | Geometry Polymorphism | PASS | `PrimitiveGeometry`, `CompoundGeometry`, triangle count & volume metrics |
| 2 | Custom Exception Hierarchy | PASS | Validation & persistence exception handling |
| 3 | Database CRUD & Schema Migrations | PASS | Schema v2 initialization, v1-to-v2 upgrade preservation |
| 4 | Scene Creation with PBR & 9-DOF Transforms | PASS | Positional, rotational, scale & material property storage |
| 5 | Scene Retrieval (`GET /api/scenes` & `?id=`) | PASS | Multi-object list and single-scene payload accuracy |
| 6 | Scene Updating (`PUT /api/scenes?id=`) | PASS | Atomic transactional object replacement |
| 7 | Scene Deletion & Cascade | PASS | `DELETE` cascade cleanup verification |
| 8 | Object Catalog (16 Models + Category/Search) | PASS | `ObjectCatalogServlet` filtering across 4 categories |
| 9 | Health Endpoint Diagnostics | PASS | `HealthServlet` JSON payload and counters |
| 10 | Invalid Request & Security Validation | PASS | Oversized body, bad hex, traversal, malformed JSON rejection |
| 11 | Multi-Object Scene Persistence After Restart | PASS | Clean reload across fresh `DatabaseManager` lifecycle |
| 12 | `ProjectServlet` CRUD, Search, Sort & Duplicate | PASS | Project lifecycle and deep duplication |
| 13 | `VersionServlet` Snapshot & Restore Flow | PASS | Numbered snapshot persistence and scene restore |
| 14 | `AssetServlet` GLB/GLTF Validation & Upload | PASS | Magic-byte check, storage, download & delete |
| 15 | Live HTTP Server & ES Module Serving | PASS | End-to-end static MIME types + Servlet dispatch on live port |

## 2. Automated Browser Playwright E2E Suite (`e2e_v3_suite.mjs`)

- **Browser:** Headless Google Chrome (`playwright-core`, WebGL enabled via SwiftShader ANGLE) against live `EmbeddedServletServer` on `http://127.0.0.1:18080`
- **Result:** **`ALL E2E CHECKS PASSED: 15`** (exit code `0`)

| ID | Verification Scenario | Status | Observed Evidence |
| :--- | :--- | :---: | :--- |
| T1 | Initial Load & 16-Model Catalog | PASS | Canvas `845x816`, all 16 catalog cards rendered |
| T2 | Catalog Search & Category Filter | PASS | `search('lamp') = 1`, `Furniture = 7` |
| T3 | Add 3D Models & Inspector Readout | PASS | Hierarchy count `3`, live dimension readout (`0.48 x 1.60 x 0.48 m`) |
| T4 | PBR Preset, Transform, Duplicate, Undo/Redo & Align | PASS | `10` PBR presets, Undo `4 -> 3`, Redo `3 -> 4`, floor align |
| T5 | Multi-Select Group & Ungroup | PASS | `grouped (5) -> ungrouped (4)` cleanly |
| T6 | Room Planner & Bedroom Template | PASS | 8 placed items including architectural `DOOR` & `WINDOW` |
| T7 | Measurement Toggle, `cm` Unit & Camera Presets | PASS | Live `m` -> `cm` conversion & `Perspective`/`Front` camera switch |
| T8 | Offline AI Assistant, GLB/GLTF Export & JSON | PASS | Downloads verified: `untitled_scene.glb`, `untitled_scene.gltf`, JSON modal |
| T9 | Save Scene & Version History Snapshot | PASS | Saved scene + snapshot `v2-bedroom-ready` rendered |
| T10 | Project Dashboard Create & Browse | PASS | Project card & `+ New Project` modal persistence |
| T11 | Saved Scenes Modal Verification | PASS | `#2 - E2E Bedroom Master Suite` visible in Load modal |
| T12 | Honest Desktop AR Fallback Dialog | PASS | Explicit `Spatial WebXR AR Unavailable` dialog shown cleanly |
| T13 | Database Persistence Across Server Restart | PASS | Killed Java server process, restarted, verified saved scene survived |
| T14 | Responsive Viewport Matrix (`1920x1080`, `1366x768`, `768x1024`, `390x844`) | PASS | `scrollWidth <= innerWidth` across all 4 viewports + mobile tabs verified |
| T15 | Console, Page & HTTP Error Audit | PASS | `0` console errors, `0` uncaught exceptions, `0` HTTP `>= 400` responses |

## 3. Native Android / iOS Device Verification Status (Honest Scope Note)

- **Android (`app/`) & iOS (`ios-client/`):** Code-level ARCore/ARKit thread safety, lifecycle guardrails, and SQLite schema fixes are present in the repository. However, native Gradle APK builds could not run inside this Windows sandbox environment (`~/.gradle` file permission restriction), and **no physical ARCore Android or ARKit iOS device was attached during this verification session**. Physical on-device camera hit-testing remains pending hardware execution by the team prior to classroom demo.
