# REST API Documentation — AR-Studio Java Servlets

All endpoints are served by Java `HttpServlet` implementations mapped in `WEB-INF/web.xml` and `EmbeddedServletServer.java` on `http://localhost:8080` (configurable port).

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
- **`POST /api/versions`** — Save a labeled JSON snapshot (`projectId`, `label`, `snapshotJson`) (`201 Created`).
- **`POST /api/versions?action=restore&id={versionId}`** — Restore a historical snapshot back into the project's active scene state (`200 OK`).

## 6. Custom 3D Assets (`/api/assets`) — `AssetServlet`
- **`GET /api/assets?projectId={id}`** — List uploaded `.glb`/`.gltf` assets associated with a project.
- **`POST /api/assets?projectId={id}&name={filename}`** — Upload raw `.glb` or `.gltf` binary/JSON payload (max `3 MB`), validated for GLB magic header (`glTF`) or valid GLTF JSON root + path-traversal rejection. Returns stored `assetId` and `/api/assets?id={assetId}` download URL (`201 Created`).
- **`GET /api/assets?id={assetId}`** — Serve stored 3D model bytes with proper `model/gltf-binary` or `model/gltf+json` MIME header.
- **`DELETE /api/assets?id={assetId}`** — Delete asset metadata and stored binary file.

## 7. Security & Request Validation Rules
- Request JSON body size cap: `4 MB` (`ServletSupport.java`).
- Malformed JSON or invalid hex colors return structured `400 Bad Request` JSON (`{"error":"..."}`).
- CORS headers restrict cross-origin calls to loopback development origins (`localhost`, `127.0.0.1`).
