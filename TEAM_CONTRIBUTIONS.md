# Teamwork & Collaboration — AR Studio (Review 2)

This document defines the module assignments, integration interfaces, testing duties, and Git collaboration workflow for the **AR-Studio** Review 2 submission.

> **Transparency Note:** GitHub repository history (`Arvindsharma98888/AR-Studio`) currently reflects commits pushed primarily from the primary repository account. Individual teammate commit/branch verification lines below include clear status markers so faculty reviewers can verify actual GitHub activity without fabricated claims.

## 1. Team Members & Module Assignments

| Team Member | Assigned Role | Primary Modules | Integration & Testing Responsibilities | GitHub Commit Evidence |
| :--- | :--- | :--- | :--- | :--- |
| **Aditya Raj** | Lead AR Architecture & 3D Geometry | `app/.../ar/`, `app/.../model/geometry/`, `backend-servlet/.../js/models.js` | Maintain OOP `ARGeometry` hierarchy (`PrimitiveGeometry`, `CompoundGeometry`), 7 procedural 3D meshes, and ARCore/WebXR spatial placement | `[Pending teammate fork/PR attribution on GitHub]` |
| **Abhishek Kumar** | Database Design & Java Servlets | `app/.../db/`, `backend-servlet/.../db/`, `backend-servlet/.../servlet/` | Design 3-table schema (`scenes`, `scene_objects`, `object_catalog`), SQLite foreign keys, JDBC transactions, and `SceneServlet` (`GET`/`POST`/`PUT`/`DELETE`) | `[Pending teammate fork/PR attribution on GitHub]` |
| **Arvind Sharma** | Full-Stack Integration, QA Testing & Repo Lead | `backend-servlet/src/test/`, `app/src/test/`, `web-ar/`, `README.md` | Integrate frontend Three.js editor with Java Servlets, maintain `Review2TestSuite` & Playwright E2E acceptance suite, manage repository releases | Active repository maintainer (`Arvindsharma98888`, `main` branch commits) |
| **Ankit Chauhan** | UI/UX Design, Responsive CSS & iOS ARKit | `backend-servlet/.../webapp/css/studio.css`, `index.html`, `ios-client/` | Build 4-zone dark CAD editor layout, mobile responsive drawers, accessible `<dialog>` workflows, and iOS `ARViewController` fixes | `[Pending teammate fork/PR attribution on GitHub]` |

## 2. Collaborative Integration Architecture
1. **Shared Schema Contract:** Both the Android SQLite database (`AppDatabaseHelper`) and the Java Servlet backend (`DatabaseManager`) enforce relational `FOREIGN KEY ... ON DELETE CASCADE` integrity for scenes and 3D object transforms.
2. **API Contract Between Frontend & Backend:** The Three.js editor (`js/editor.js`) communicates exclusively through documented JSON endpoints (`/api/health`, `/api/objects`, `/api/scenes`), keeping frontend UI cleanly decoupled from Java persistence logic.
3. **Quality Gates:** Every code change is verified against `backend-servlet/run-tests.ps1` (Java Servlet/DB/OOP suite) and browser E2E acceptance checks before pushing to `main`.

## 3. Recommended Git Collaboration Strategy
- **Branching Model:** `main` (protected release branch) <- `feature/<member>-<module>` branches merged via Pull Requests.
- **Commit Convention:** `<module>: <concise change summary>` (e.g., `servlet: add PUT /api/scenes transactional update`, `ui: wire TransformControls gizmo and inspector`).
- **Pre-Push Verification Checklist:**
  1. Run `.\run-tests.ps1` inside `backend-servlet/`.
  2. Verify browser 3D viewport Save -> Server Restart -> Load -> Delete flow.
  3. Confirm zero secrets, tokens, or local machine credentials are staged.
