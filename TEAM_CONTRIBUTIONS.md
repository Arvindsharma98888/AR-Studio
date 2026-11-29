# Teamwork & Collaboration — AR Studio (Review 2)

This document defines the module assignments, integration interfaces, quality gates, and Git collaboration workflow for the **AR-Studio** Review 2 submission.

> **Transparency Note:** GitHub commit history (`Arvindsharma98888/AR-Studio`) currently reflects pushes from the repository maintainer account (`Arvindsharma98888`). Individual teammate PR/fork attribution markers below are kept factual without fabricated commit hashes.

## 1. Team Members & Module Assignments

| Team Member | Assigned Role | Owned Modules | Integration & Verification Responsibilities | GitHub Commit Evidence |
| :--- | :--- | :--- | :--- | :--- |
| **Aditya Raj** | Lead 3D Geometry & WebXR Architecture | `backend-servlet/.../js/models.js`, `js/room.js`, `js/ar.js`, `app/.../ar/` | Maintain 16 procedural PBR 3D geometries (`Primitive` + `Furniture` + `Interior` + `Decor`), inward cutaway `RoomShellBuilder`, and WebXR / ARCore spatial placement | `[Pending teammate fork/PR attribution on GitHub]` |
| **Abhishek Kumar** | Database Design & Java Servlets | `backend-servlet/.../db/`, `backend-servlet/.../servlet/`, `app/.../db/` | Design normalized 7-table Schema v2 (`users`, `projects`, `scenes`, `scene_objects`, `object_catalog`, `assets`, `project_versions`), JDBC/Store transactions, and 6 REST Servlets (`/api/scenes`, `/api/projects`, `/api/versions`, `/api/assets`, `/api/objects`, `/api/health`) | `[Pending teammate fork/PR attribution on GitHub]` |
| **Arvind Sharma** | Full-Stack Integration, QA Testing & Repo Lead | `backend-servlet/.../js/editor.js`, `js/assistant.js`, `src/test/`, `README.md` | Integrate Three.js + GLTF + Orbit/Transform gizmos with Java Servlets, maintain `Review2TestSuite` (15 Java tests) & Playwright E2E suite (15 browser tests), and manage repository releases | Active repository maintainer (`Arvindsharma98888`, `main` branch commits) |
| **Ankit Chauhan** | UI/UX Design, Responsive CSS & iOS ARKit | `backend-servlet/.../webapp/css/studio.css`, `index.html`, `ios-client/` | Build dark CAD workspace, Project Dashboard & Version History `<dialog>` workflows, mobile/tablet responsive drawers (`390px`–`1920px`), and iOS `ARViewController` lifecycle fixes | `[Pending teammate fork/PR attribution on GitHub]` |

## 2. Collaborative Interface Contracts

1. **Repository Abstraction (`SceneRepository`):** Java Servlets (`SceneServlet`, `ProjectServlet`, `VersionServlet`, `AssetServlet`, `ObjectCatalogServlet`, `HealthServlet`) never embed HTTP concerns inside `DatabaseManager`, enabling clean unit testing and atomic storage guarantees.
2. **REST API Contract:** Frontend ES modules (`editor.js`, `ar.js`, `room.js`, `models.js`, `assistant.js`) interact solely via documented JSON/binary Servlet endpoints under `/api/*`.
3. **Automated Quality Gates:** All changes pass both `backend-servlet\run-tests.ps1` (`15/15` Java tests) and headless Chrome Playwright verification (`15/15` checks + 4 responsive viewports) before merging into `main`.

## 3. Git Branching & Commit Workflow

- **Branching Model:** `main` (verified release branch) <- feature branches per module (`feature/<member>-<module>`), with `backup/pre-master-upgrade-3115c63` retained for safe rollback to the Review 2 baseline.
- **Commit Convention:** `<scope>: <concise imperative summary>` (e.g., `db: upgrade schema to 7 tables with v1->v2 migration`, `frontend: add room planner, PBR presets, GLTF I/O`).
