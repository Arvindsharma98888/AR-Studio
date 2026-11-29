# REST API Documentation — AR-Studio Java Servlets

All endpoints are served by Java `HttpServlet` implementations mapped in `WEB-INF/web.xml` and `EmbeddedServletServer.java` on `http://localhost:8080` (configurable port). Protected workspace routes (`/api/projects`, `/api/scenes`, `/api/versions`, `/api/assets`) require a valid authenticated session (`AR_SESSION` HttpOnly cookie or `Authorization: Bearer <token>` header).

## 0. Authentication (`/api/auth`) — `AuthServlet`
- **`GET /api/auth`** — Returns `200 OK` `{ authenticated: true, user: {...} }` when signed in, or `401 Unauthorized` when unauthenticated (`?passive=1` returns `200 { authenticated: false }` for clean browser startup checks).
- **`POST /api/auth?action=register`** — Validates username (`3-40` chars), hashes password with `PBKDF2WithHmacSHA256` (16-byte salt, 65,536 iterations), provisions a starter workspace project, issues HttpOnly `AR_SESSION` cookie + bearer token (`201 Created`; `409 Conflict` if username exists).
- **`POST /api/auth?action=login`** — Verifies PBKDF2 password hash (`200 OK` + session cookie/token, or `401 Unauthorized`).
- **`POST /api/auth?action=logout`** — Deletes stored SHA-256 session hash and expires `AR_SESSION` cookie (`200 OK`).

## 1. Health Endpoint (`/api/health`) — `HealthServlet`
- **`GET /api/health`**
  - Returns `200 OK` JSON diagnostics: `status`, `storageEngine` (`SQLite-JDBC` or `FileBacked-RelationalStore`), `schemaVersion` (`2`), `savedProjects`, `savedScenes`, `catalogItems`.

## 2. Object Catalog (`/api/objects`) — `ObjectCatalogServlet`
- **`GET /api/objects`**
  - Optional query params:
    - `?category=all|Primitives|Furniture|Interior|Decorations`
    - `?q=<search_text>`
  - Returns `200 OK` JSON array of 16 catalog definitions (`objectType`, `objectName`, `category`, `defaultColor`, `triangles`, `compound`, `boundingVolumeM3`).

## 3. Scenes (`/api/scenes`) — `SceneServlet`
- **`GET /api/scenes`** — List all scenes ordered by update time.
- **`GET /api/scenes?id={id}`** — Retrieve full scene payload including `roomConfigJson` and all child `objects` (9-DOF transform, PBR color/roughness/metalness/opacity/preset, `parentUid`, `assetId`). Returns `404` if missing.
- **`POST /api/scenes`** — Create a scene (`201 Created`) inside a database transaction. Validates `sceneName`, `#RRGGBB` hex colors, finite transform numbers, and `projectId`.
- **`PUT /api/scenes?id={id}`** — Atomically replace child `objects` and metadata (`200 OK`), or `404` if ID does not exist.
- **`DELETE /api/scenes?id={id}`** — Delete scene and cascade-delete child `scene_objects` (`200 OK`).

## 4. Projects Dashboard (`/api/projects`) — `ProjectServlet`
- **`GET /api/projects`** — List projects; supports `?q=<search>` and `?sort=updated|name`.
- **`GET /api/projects?id={id}`** — Get project details including `roomWidth`, `roomLength`, `roomHeight`, `wallColor`, `floorColor`, `thumbnailData`, and linked scenes.
- **`POST /api/projects`** — Create a new project (`201 Created`), or duplicate an existing project via `POST /api/projects?action=duplicate&id={id}`.
- **`PUT /api/projects?id={id}`** — Update project metadata, room dimensions/colors, or thumbnail image (`200 OK`).
- **`DELETE /api/projects?id={id}`** — Cascade delete project, its scenes, versions, and assets (`200 OK`).

## 5. Version History (`/api/versions`) — `VersionServlet`
- **`GET /api/versions?projectId={id}`** — List numbered snapshots (`versionNumber`, `label`, `createdAt`) for a project.
- **`GET /api/versions?id={versionId}`** — Retrieve full version record including `snapshotJson` for client-side state restoration.
- **`POST /api/versions`** — Save a labeled JSON snapshot (`projectId`, `label`, `snapshotJson`) (`201 Created`).
- **`DELETE /api/versions?id={versionId}`** — Delete a saved version snapshot (`200 OK`).

## 6. Custom 3D Assets (`/api/assets`) — `AssetServlet`
- **`GET /api/assets?projectId={id}`** — List uploaded `.glb`/`.gltf` assets associated with a project.
- **`GET /api/assets?downloadId={assetId}`** (alias **`?id={assetId}`**) — Retrieve stored asset metadata and Base64 model payload (`dataBase64`, `fileName`, `mimeType`).
- **`POST /api/assets`** — Upload Base64-encoded `.glb` or `.gltf` JSON payload (`{ projectId, assetName, fileName, dataBase64 }`, decoded binary max `3 MB`), validated for GLB magic header (`glTF`), strict `.gltf` JSON syntax, and path-traversal filename sanitization (`201 Created`).
- **`DELETE /api/assets?id={assetId}`** — Delete asset metadata and stored file.

## 7. Security & Request Validation Rules
- **Authentication & Project Ownership Isolation:** Protected Servlets (`/api/projects`, `/api/scenes`, `/api/versions`, `/api/assets`) return `401 Unauthorized` without a valid session token and `403 Forbidden` if a caller attempts to read, modify, duplicate, or delete a project/scene/version/asset owned by another user (`project.userId != caller.id`).
- Passwords hashed with `PBKDF2WithHmacSHA256` + `SecureRandom` 16-byte salts; session tokens stored hashed (`SHA-256`) inside `sessions` with expiry timestamps.
- Request JSON body size cap: `5 MB` in `ServletSupport.java` (accommodating `3 MB` Base64-encoded binary assets); decoded asset binary cap: `3 MB`.
- Malformed JSON, corrupt GLB/GLTF payloads, or invalid `#RRGGBB` hex colors return structured `400 Bad Request` JSON (`{"error":"..."}`).
- CORS headers restrict cross-origin calls to loopback development origins (`localhost`, `127.0.0.1`).
