# Testing & Verification Report — AR-Studio (Final Master Release)

This report records **exact executed test suites and commands** run against the verified Review 2 / Schema v3 codebase (`backend-servlet/`).

---

## 1. Automated Java Backend, SQLite-JDBC & Security Suite (`Review2TestSuite.java`)

- **Command 1 (SQLite-JDBC 3.45.3.0 Runtime):** `powershell -NoProfile -ExecutionPolicy Bypass -File backend-servlet\run-tests.ps1`
- **Command 2 (Disk `.store` Fallback Regression):** `java -cp backend-servlet\build\classes com.arstudio.backend.Review2TestSuite`
- **Result on BOTH Engines:** **`Summary: 17 passed, 0 failed`** (exit code `0`)

| # | Test Case | SQLite-JDBC | `.store` Fallback | Verified Scope |
| :-: | :--- | :---: | :---: | :--- |
| 1 | Geometry Polymorphism | PASS | PASS | `PrimitiveGeometry`, `CompoundGeometry`, triangles & volume metrics |
| 2 | Custom Exception Hierarchy | PASS | PASS | Checked exception inheritance & error handling |
| 3 | Database CRUD & Schema Migrations | PASS | PASS | Real SQLite binary v1->v3 `ALTER TABLE` + `.store` `SCENE2`/`OBJ2` migration |
| 4 | Scene Creation with PBR & 9-DOF Transforms | PASS | PASS | Transforms, roughness/metalness/opacity, `material_preset` |
| 5 | Scene Retrieval (`GET /api/scenes` & `?id=`) | PASS | PASS | Multi-object retrieval scoped by authenticated owner |
| 6 | Scene Updating (`PUT /api/scenes?id=`) | PASS | PASS | Atomic transactional object replacement |
| 7 | Scene Deletion & Cascade | PASS | PASS | Scene deletion & `404` post-delete check |
| 8 | Object Catalog (16 Models + Category/Search) | PASS | PASS | `ObjectCatalogServlet` filtering across 4 categories |
| 9 | Health Endpoint Diagnostics | PASS | PASS | `HealthServlet` reporting Schema v3 & `16` catalog entries |
| 10 | Invalid Request & Security Validation | PASS | PASS | Blank names, XSS/invalid hex colors, unsupported types |
| 11 | Multi-Object Scene Persistence After Restart | PASS | PASS | Full `DatabaseManager` re-instantiation persistence |
| 12 | `ProjectServlet` CRUD, Search, Sort & Duplicate | PASS | PASS | Project lifecycle, search/sort & cascade delete |
| 13 | `VersionServlet` Snapshot & Restore Flow | PASS | PASS | Snapshots & `404` rejection on nonexistent `projectId` |
| 14 | `AssetServlet` GLB/GLTF Validation & Upload | PASS | PASS | Bad magic/malformed JSON `400`, `2.95 MB` GLB `201`, `?downloadId=`/`?id=` |
| 15 | Live HTTP Server & ES Module Serving | PASS | PASS | Real JDK `HttpServer` serving HTML, ES modules & Servlets |
| 16 | `AuthServlet`, PBKDF2 Login, `401` & `403` Isolation | PASS | PASS | `401` unauth guard, PBKDF2 register/login, `409` duplicate, `403` IDOR block, logout revoke |
| 17 | Concurrent DB Writes, Backup/Recovery & Rate Limit | PASS | PASS | `429` after 10 bad logins, `Secure` HTTPS flag, 6-thread parallel writes, backup recovery |

---

## 2. Playwright Headless Chrome E2E Suite (`e2e_v3_suite.mjs`)

- **Target:** Live `EmbeddedServletServer` with `sqlite-jdbc-3.45.3.0.jar` on `http://127.0.0.1:18080`
- **Result:** **`ALL E2E CHECKS PASSED: 15`** (exit code `0`)

| ID | Verification Scenario | Status | Observed Evidence |
| :-: | :--- | :---: | :--- |
| T1 | Auth Guard + SQLite-JDBC + Login & Catalog | PASS | Unauth `/api/projects` -> `401`, health `SQLite-JDBC`, Demo login -> `@arstudio-team`, `16` cards |
| T2 | Catalog Search & Category Filter | PASS | `search('lamp') = 1`, `Furniture = 7` |
| T3 | Add 3D Models & Inspector Readout | PASS | Hierarchy `3`, live bounding dimensions (`0.48 × 1.60 × 0.48 m`) |
| T4 | PBR Preset, Transform, Duplicate, Undo/Redo & Align | PASS | `10` presets, Undo/Redo stack, floor alignment |
| T5 | Multi-Select Group & Ungroup | PASS | `grouped (5) -> ungrouped (4)` cleanly |
| T6 | Room Planner & Bedroom Template | PASS | Cutaway room shell + 8 placed furniture/Door/Window objects |
| T7 | Measurement Toggle, `cm` Unit & Camera Presets | PASS | Live `m` -> `cm` conversion & `Front`/`Perspective` camera switch |
| T8 | Offline AI Assistant, GLB/GLTF Export & JSON Import/Export | PASS | Verified `.glb`/`.gltf` downloads + JSON export & re-import (`#btnImportJson`) |
| T9 | Save Scene & Version History Snapshot + Restore | PASS | Saved scene, created `v2-bedroom-ready`, clicked `Restore` |
| T10 | Project Dashboard Create & Browse | PASS | Created workspace project via modal |
| T11 | Saved Scenes Modal Verification | PASS | Verified saved scene rendered in list |
| T12 | Honest Desktop AR Fallback Dialog | PASS | Explicit `Spatial WebXR AR Unavailable` dialog shown cleanly |
| T13 | SQLite Restart Persistence & Cross-User UI Isolation | PASS | Survived server kill/restart + logged-in session + registered `alice_e2e` verified isolated |
| T14 | Responsive Viewport Matrix (`1920`, `1366`, `768`, `390`) | PASS | `scrollWidth <= innerWidth + 1` across all 4 viewports + mobile drawer tabs |
| T15 | Console, Page & HTTP Error Audit | PASS | `0` console errors, `0` page exceptions, `0` unexpected HTTP `>= 400` responses |

---

## 3. Physical Device Verification Status (`REQUIRES PHYSICAL DEVICE`)
- Real-world Android Chrome WebXR camera feed, ARCore plane hit-testing, ruler calibration, Android APK build (`~/.gradle` ACL denied in sandbox), and iOS ARKit execution were **not tested on physical mobile hardware** here and remain marked **`REQUIRES PHYSICAL DEVICE`**.
