# Teamwork & Collaboration — AR Studio (Review 2)

This document records module ownership, engineering responsibilities, and collaborative integration across the **AR Studio** team for **Project Review 2**.

## Team Roster & Module Ownership

| Member | Primary Role | Owned Modules & Files | Review 2 Deliverables |
| :--- | :--- | :--- | :--- |
| **Aditya Raj** | Lead Research & AR Architecture | `app/src/main/java/com/arstudio/ar/`, `model/geometry/`, `ArActivity.java` | Fixed ARCore `requestInstall()` flow, wired `ARGeometry` volume readout, added compound sub-node tap forwarding |
| **Abhishek Kumar** | Database Design & Java Servlets | `com.arstudio.db.*`, `backend-servlet/src/main/java/com/arstudio/servlet/*`, `backend/db/*` | Enabled SQLite `FOREIGN KEY` cascade, wired `SceneDaoImpl` save/restore to `ArActivity`, built `SceneServlet`, `ObjectCatalogServlet`, `HealthServlet` |
| **Arvind Sharma** | Computer Vision, Testing & Web-AR | `backend-servlet/src/test/...`, `app/src/test/...`, `web-ar/` | Built automated `Review2TestSuite` & JUnit tests, fixed `web-ar/server.js` dynamic LAN/health API, maintained GitHub repo |
| **Ankit Chauhan** | UI/UX, iOS ARKit & System Integration | `app/src/main/res/layout/`, `ios-client/`, `backend-servlet/src/main/webapp/index.html` | Added responsive Servlet Web Console, Save/Load AR HUD controls, fixed iOS camera permission race, 1-finger pan, and HUD touch isolation |

## Integration Workflow
1. **Shared Schema Contract:** Both the Android SQLite database (`AppDatabaseHelper`) and the Java Servlet backend (`DatabaseManager`) share identical `scenes` and `placed_objects` relational tables (`1:N` Foreign Key with `ON DELETE CASCADE`).
2. **Code Standards & Testing:** All new Servlet and Geometry classes include Javadoc comments, custom checked exceptions (`DatabaseOperationException`, `BackendDatabaseException`, `SurfaceNotDetectedException`), and automated verification via `backend-servlet/run-tests.ps1`.
3. **Cross-Platform Parity:** Android (ARCore + Sceneform), iOS (ARKit + SceneKit), Web-AR (Three.js + USDZ), and Java Servlet Web Console share the same 6 procedural 3D models (`CUBE`, `SPHERE`, `CYLINDER`, `CHAIR`, `TABLE`, `PLANT`).
