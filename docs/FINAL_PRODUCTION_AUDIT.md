# Final Production Readiness Audit — AR-Studio

- **Audit Baseline Commit:** `ac76b12` (with surgical fixes applied and re-verified cleanly after audit)
- **Repository:** `https://github.com/Arvindsharma98888/AR-Studio`
- **Audit Date:** 2026-11-29

---

## 1. Executive Classification Summary

| # | Audit Area | Classification | Key Evidence & Notes |
| :-: | :--- | :---: | :--- |
| 1a | WebXR Code Structure & Desktop Availability Check | **VERIFIED** | `js/ar.js` + `editor.js` (`setAnimationLoop`, `alpha: true`, `requestHitTestSource`, `#arUnavailableDialog`) |
| 1b | Live Android WebXR Camera Feed & Surface Hit-Test | **REQUIRES PHYSICAL DEVICE** | No ARCore Android phone connected over HTTPS / ADB in sandbox; native Gradle APK build blocked by sandbox `~/.gradle` ACL |
| 2a | Metric 3D Furniture Proportions & Unit Scale (`m`/`cm`/`mm`) | **VERIFIED** | Verified 16 procedural models in `js/models.js` (`1 unit = 1 m`) & Playwright T3/T7 live bounding readout |
| 2b | Real-World AR Physical Room Scale Calibration | **REQUIRES PHYSICAL DEVICE** | `onPlaceAtMatrix` preserves `1:1` meter scale cleanly in code, requires physical room floor measurement test |
| 3a | `.store` (`FileBacked-RelationalStore`) Engine & FK Parity | **VERIFIED** | Re-tested after adding strict FK `projectId` enforcement matching SQLite behavior + server restart test (`T13`) |
| 3b | `SQLite-JDBC` (`org.xerial:sqlite-jdbc`) Runtime Execution | **NOT TESTED** | `sqlite-jdbc` JAR is declared in `pom.xml` only; zero SQLite JAR exists locally in `~/.m2` or `run-tests.ps1` classpath |
| 4a | Schema v1 -> v2 `.store` Migration (`SCENE2`/`OBJ2`) | **VERIFIED** | `Review2TestSuite` Test 3 migrates `3115c63`-format `.store` scenes cleanly without data loss |
| 4b | Schema v1 -> v2 SQLite `.db` `ALTER TABLE` Migration | **NOT TESTED** | Verified statically in `DatabaseManager.java`; unexecuted at runtime without `sqlite-jdbc` JAR |
| 5 | User Authentication, Authorization & Ownership Isolation | **FAILED** *(Single-Workspace Scope)* | `users` table exists with seeded user `1`, but zero login/session/token enforcement or `user_id` access checks exist |
| 6 | GLB/GLTF Upload Validation & File Handling Security | **VERIFIED** *(after 2 fixes)* | Fixed `ServletSupport.MAX_BODY_BYTES` (`4 MB` -> `5 MB` for 3 MB Base64 GLB), strict GLTF JSON parsing, `?id=` alias & FK check |
| 7 | Existing Java & Playwright Automated Test Suites | **VERIFIED** | `Review2TestSuite`: **15/15 PASS**; Playwright Chrome E2E: **15/15 PASS** (0 errors) after final edits |
| 8 | Desktop, Tablet & Mobile Responsiveness | **VERIFIED** | `scrollWidth <= innerWidth` verified across `1920x1080`, `1366x768`, `768x1024`, and `390x844` + screenshots inspected |
| 9 | README, API Documentation & Presentation Accuracy | **VERIFIED** *(after doc fix)* | Corrected `/api/versions` & `/api/assets` parameter/payload mismatches in `API_DOCUMENTATION.md` & Slide 8 PPTX |

---

## 2. Detailed Area-by-Area Findings & Evidence

### 1. Android WebXR `immersive-ar` Camera Access & Hit-Test
- **Code Verification (`VERIFIED`):**
  - `backend-servlet/src/main/webapp/js/editor.js` initializes `THREE.WebGLRenderer({ alpha: true, ... })` with an unset `scene.background`, enabling transparent camera passthrough during AR, and drives rendering via `renderer.setAnimationLoop((time, frame) => ...)` (mandatory so WebXR sessions continue stepping when standard `requestAnimationFrame` pauses).
  - `backend-servlet/src/main/webapp/js/ar.js` checks `window.isSecureContext`, `navigator.mediaDevices.enumerateDevices()`, `navigator.permissions.query({ name: 'camera' })`, and `navigator.xr.isSessionSupported('immersive-ar')` before requesting `{ requiredFeatures: ['hit-test'], optionalFeatures: ['dom-overlay'] }` and canceling `hitTestSource` cleanly on teardown.
  - On desktop Chrome without ARCore hardware, Playwright T12 confirmed `#arUnavailableDialog` displays clear diagnostic feedback without spoofing a webcam background.
- **Device Limitation (`REQUIRES PHYSICAL DEVICE`):**
  - Actual Android Chrome camera permission prompting, `viewer` reference space hit-test convergence on textured/untextured floors, and DOM overlay touch responsiveness were **not executed** because no physical ARCore smartphone was attached.

### 2. Real-World Furniture Dimensions & AR Scale Accuracy
- **Scene Scale (`VERIFIED`):** `models.js` builds all 16 models in meters (`CHAIR`: `0.42 x 0.87 x 0.42 m`, `TABLE`: `1.20 x 0.765 x 0.75 m`, `BED`: `1.50 x 1.00 x 2.00 m`, `SOFA`: `1.80 x 0.80 x 0.85 m`, `WARDROBE`: `1.20 x 2.00 x 0.60 m`, `DOOR`: `0.97 x 2.115 x 0.12 m`, `LAMP`: `0.48 x 1.60 x 0.48 m`). Verified live via inspector dimensions readout and `m`/`cm`/`mm` unit selector (`T3`, `T7`).
- **In-AR Scale Accuracy (`REQUIRES PHYSICAL DEVICE`):** `editor.js` `onPlaceAtMatrix` decomposes translation and rotation from `reticle.matrix` while keeping mesh `scale = (1, 1, 1)` (`1 Three.js unit = 1 ARCore meter`), but on-floor ruler verification requires an ARCore device.

### 3. SQLite/JDBC vs `.store` Persistence Consistency
- **`.store` Relational Store (`VERIFIED`):**
  - **Bug Found & Fixed:** Previously `DatabaseManager.saveScene()` silently reassigned unknown `projectId` values to `1L`, whereas `saveVersion()` and `saveAsset()` omitted existence checks in `.store` mode (diverging from SQLite `FOREIGN KEY (project_id) REFERENCES projects(id)`). Updated `.store` paths (`saveScene`, `saveVersion`, `saveAsset`) to verify `projectStore.containsKey(projectId)` and throw `BackendDatabaseException` (`HTTP 400`), verified by `Review2TestSuite` Test 13 (`Orphan projectId version must return 400`).
  - Full server-kill & restart persistence verified cleanly in `T13`.
- **`SQLite-JDBC` Engine (`NOT TESTED` at runtime):**
  - `org.xerial:sqlite-jdbc` is not present locally (`ARStudio/` or `~/.m2`), so `run-server.ps1` and `run-tests.ps1` run strictly on `FileBacked-RelationalStore` (`jdbcAvailable = false`). JDBC SQL strings compile cleanly, but live SQLite driver execution remains untested until built/run with Maven dependencies.

### 4. Schema v1 -> v2 Migration Safety
- **`.store` Migration (`VERIFIED`):** Checked exact v1 `3115c63` format (`SCENE2|...` and `OBJ2|...`). `Review2TestSuite` Test 3 seeds `SCENE2` + `OBJ2` lines into `.store`, instantiates Schema v2 `DatabaseManager`, confirms `schemaVersion == 2`, and verifies migrated scenes and placed objects remain intact under project `#1`.
- **SQLite `.db` Migration (`NOT TESTED`):** `DatabaseManager.initializeJdbcSchemaWithMigrations()` uses idempotent `ALTER TABLE ... ADD COLUMN` guarded by `PRAGMA user_version < 2`, but has not executed against a binary v1 `.db` file without `sqlite-jdbc`.

### 5. User Authentication, Authorization & Project Ownership Isolation
- **`FAILED` (Intentional Single-Workspace Scope; Blocker for Multi-Tenant Production):**
  - `DatabaseManager` defines a `users` table and seeds `user_id = 1` (`arstudio-team`), while `projects` carries a `user_id` FK.
  - However, **no authentication (`login`/`logout`, password hashing, JWT/session cookie) and no authorization or ownership checks** exist in any Servlet (`ProjectServlet`, `SceneServlet`, `VersionServlet`, `AssetServlet`).
  - Loopback CORS restricts browser cross-origin calls to `localhost`/`127.0.0.1`, but any local or network caller hitting the HTTP port can read, overwrite, or delete all projects, scenes, versions, and uploaded assets.
  - **Action Required Before Multi-User Deployment:** Add passwordless/OAuth or PBKDF2/Argon2 session authentication + `SecurityFilter` enforcing `project.userId == session.userId` across all Servlets.

### 6. GLB/GLTF Upload Validation & File Handling Security
- **`VERIFIED` (with Bugs Reproduced & Fixed):**
  - Filename path components stripped via `Path.of(rawFileName).getFileName()` + whitelist regex `[^a-zA-Z0-9._-]`, stored under UUID filenames with `.normalize().startsWith(uploadDir)` guard.
  - `.glb` header strictly requires `'glTF'` 4-byte magic prefix (`400 Bad Request` verified on bad magic bytes + `../../evil.glb`).
  - **Genuine Bugs Fixed During Audit:**
    1. `ServletSupport.MAX_BODY_BYTES` was `4 MB`, which rejected `2.95–3.00 MB` `.glb` files encoded in Base64 JSON (`~4.0–4.2 MB`) before `AssetServlet`'s `3 MB` decoded binary cap ran. Raised JSON wrapper ceiling to **`5 MB`** in `ServletSupport.java` while preserving `3 MB` max decoded asset size; verified a `2.95 MB` `.glb` upload returns `201 Created`.
    2. `.gltf` check only checked `{...}` wrapper braces. Replaced with strict **`JsonUtil.parseObject(txt)`** parsing (BOM-safe) so malformed JSON like `{not_valid_json,,,}` returns `400 Bad Request`.
    3. Added `?id=` download parameter alias alongside `?downloadId=` in `AssetServlet.doGet`.

### 7. Automated Java & Playwright Test Results (Executed Post-Fix)
- **Java Suite (`backend-servlet\run-tests.ps1` -> `Review2TestSuite`):** **`Summary: 15 passed, 0 failed`** (exit code `0`).
- **Playwright Chrome Suite (`e2e_v3_suite.mjs` -> live `EmbeddedServletServer` on `:18080`):** **`ALL E2E CHECKS PASSED: 15`** (exit code `0`), including **0** console errors, **0** uncaught page exceptions, and **0** HTTP `>= 400` responses.

### 8. Desktop, Tablet & Mobile Responsiveness
- **`VERIFIED`:** Playwright viewport sweep confirmed `scrollWidth <= innerWidth + 1` across **`1920x1080`**, **`1366x768`**, **`768x1024`**, and **`390x844`**, plus interactive mobile `.mobile-nav` tab switching (`3D Viewport` / `Library` / `Inspector`) and visual inspection of captured screenshots in `docs/screenshots/`.

### 9. README, API Documentation & Presentation Accuracy
- **`VERIFIED` (after documentation corrections):**
  - Audit detected two documentation mismatches in `docs/API_DOCUMENTATION.md` and Presentation Slide 8: removed the unimplemented `POST /api/versions?action=restore` route description (documenting actual `GET /api/versions?id=` + `DELETE /api/versions?id=`) and aligned `AssetServlet` Base64 JSON request + `?downloadId=`/`?id=` docs. Regenerated `ARStudio_Review2_Presentation.pptx` across repository and submission folders.

---

## 3. Remaining Production Readiness Actions
1. **Run Maven build + integration test with `sqlite-jdbc-3.45.3.0.jar`** on classpath to execute runtime tests against actual `SQLite-JDBC` (`jdbcAvailable = true`) and v1 `.db` migration.
2. **Execute physical device tests** on an ARCore-supported Android phone over HTTPS (or `adb reverse tcp:8080 tcp:8080`) and iPhone ARKit (`ios-client/`) to sign off real camera passthrough, plane hit-testing, and physical ruler calibration.
3. **Implement authentication & per-user `project.userId` authorization guards** before exposing the server beyond single-user localhost environments.
4. *(Optional UX polish)* Enable TLS/HTTPS termination (reverse proxy or keystore) when deploying on LAN/cloud so Chrome allows WebXR `immersive-ar` on non-localhost origins.
