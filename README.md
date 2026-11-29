# AR Studio — Web-Based 3D Design, Interior Room Planning & AR Platform (Review 2)

[![Java](https://img.shields.io/badge/Backend-Java_17%2B_%2F_Jakarta_Servlet_6.0-orange.svg)](https://jakarta.ee/)
[![Three.js](https://img.shields.io/badge/3D_Engine-Three.js_WebGL_%2B_GLTF_%2B_WebXR-cyan.svg)](https://threejs.org/)
[![Database](https://img.shields.io/badge/Database-SQLite--JDBC_8--Table_Schema_v3-blue.svg)](docs/DATABASE_DESIGN.md)
[![Tests](https://img.shields.io/badge/Verified-17_Java_(SQLite_%2B_Store)_%2B_15_Playwright_Passed-brightgreen.svg)](docs/TESTING_REPORT.md)

---

## 1. Project Overview
**AR Studio** is a production-structured **B.Tech Review 2 (Java Web-Based Project)** transforming a basic scene stub into a working **3D Modeling, Interior Furniture Planning, and WebXR Augmented Reality Platform** backed by **Java Servlets** and a **7-table normalized relational database**.

![AR Studio 3D Editor Desktop View](docs/screenshots/desktop_editor.png)

## 2. Key Implemented Features
- **Interactive 3D CAD & Furniture Editor (`js/editor.js`, `js/models.js`):**
  - **16 Procedural PBR Models** across 4 searchable categories (`Primitives`: Cube, Sphere, Cylinder, Cone; `Furniture`: Chair, Table, Bed, Sofa, Wardrobe, Cabinet, Shelf; `Interior`: Door, Window, Rug; `Decorations`: Plant, Lamp).
  - `OrbitControls`, `TransformControls` (`W` Move, `E` Rotate, `R` Scale), `BoxHelper` outlines, `Raycaster` multi-select (`Ctrl+Click`), hierarchical **Group / Ungroup**, floor alignment, **40-step Undo/Redo**, and **Spatial Measurement** (`m` / `cm` / `mm`).
  - **10 Calibrated PBR Material Presets** (`wood`, `oak`, `walnut`, `metal`, `aluminum`, `glass`, `fabric`, `ceramic`, `plastic`, `concrete`) plus live color/roughness/metalness/opacity sliders.
- **Architectural Room Planner (`js/room.js`):**
  - Toggleable inward-facing cutaway room shell (prevents camera occlusion while orbiting 360°), configurable room dimensions/wall/floor colors, and **5 one-click Room Templates** (`Bedroom Suite`, `Living Room`, `Home Office`, `Dining & Kitchen`, `Empty Room`).
- **Project Dashboard, Version Snapshots & Asset Pipeline:**
  - Multi-project workspace management (**Create, Search, Sort, Duplicate, Delete**), labeled **Version History** snapshot/restore, JSON scene export/import, PNG screenshots, **GLTF/GLB Import & Export** (`GLTFLoader` / `GLTFExporter` + `/api/assets`), **Auto-Save**, and an **Offline AI Layout Assistant** (`js/assistant.js`).
- **Standards-Based WebXR AR (`js/ar.js`):**
  - Uses WebXR `immersive-ar` hit-testing with reticle placement on compatible Android Chrome devices and shows an explicit diagnostic modal when AR hardware is absent on desktop.
- **Responsive Dark-Mode UI (`css/studio.css`, `index.html`):**
  - Zero horizontal overflow verified across `1920x1080`, `1366x768`, `768x1024` (Tablet), and `390x844` (Mobile Drawer Navigation).

| Project Dashboard | Bedroom Room Planner | Mobile Responsive Inspector |
| :---: | :---: | :---: |
| ![Project Dashboard](docs/screenshots/project_dashboard.png) | ![Room Planner](docs/screenshots/room_planner_bedroom.png) | ![Mobile Viewport](docs/screenshots/mobile_viewport.png) |

---

## 3. Architecture & Technology Stack
| Layer | Implementation |
| :--- | :--- |
| **Frontend 3D Engine** | HTML5, Modern CSS3 (`color-scheme: dark`, CSS Grid, native `<dialog>`), ES Modules, vendored Three.js v0.186.1 (`WebGLRenderer`, `OrbitControls`, `TransformControls`, `GLTFLoader`, `GLTFExporter`), WebXR API |
| **Java Servlet Layer** | Java 17+ / JDK 26, Jakarta Servlet 6.0 API, `EmbeddedServletServer`, 7 REST Servlets (`AuthServlet`, `SceneServlet`, `ProjectServlet`, `VersionServlet`, `AssetServlet`, `ObjectCatalogServlet`, `HealthServlet`), PBKDF2 + HttpOnly session auth, ownership isolation |
| **Database Layer** | Normalized **Schema v3 (8 tables)**: `users`, `sessions`, `projects`, `scenes`, `scene_objects`, `object_catalog`, `assets`, `project_versions` with `ON DELETE CASCADE`, `sqlite-jdbc-3.45.3.0.jar` + disk relational fallback (`DatabaseManager.java`) |
| **Mobile Companions** | Android Java ARCore + SQLite (`app/`), iOS Swift ARKit (`ios-client/`), Safari Quick Look companion (`web-ar/`) |

---

## 4. Folder Structure & Documentation Links
- **Architecture Overview:** [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- **Database Schema & 7-Table ER Diagram:** [docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md)
- **REST Servlet API Reference:** [docs/API_DOCUMENTATION.md](docs/API_DOCUMENTATION.md)
- **Executed Test Report (Java 15/15 & Playwright 15/15):** [docs/TESTING_REPORT.md](docs/TESTING_REPORT.md)
- **User Guide & Shortcuts:** [docs/USER_GUIDE.md](docs/USER_GUIDE.md)
- **Team Contributions & Git Workflow:** [TEAM_CONTRIBUTIONS.md](TEAM_CONTRIBUTIONS.md)

```text
ARStudio/
├── backend-servlet/                  # Java Servlet Backend, DB Schema v2 & Three.js Editor
│   ├── pom.xml                       # Maven WAR build descriptor
│   ├── run-server.ps1                # Compile & start server at http://localhost:8080
│   ├── run-tests.ps1                 # Compile & run 15 automated Java tests
│   └── src/main/
│       ├── java/com/arstudio/
│       │   ├── backend/db/           # DatabaseManager, SceneRepository, Entities
│       │   └── servlet/              # 6 Servlets, JsonUtil, ServletSupport, EmbeddedServletServer
│       └── webapp/                   # index.html, css/studio.css, js/*.js, vendor/three/
├── docs/                             # Architecture, DB, API, Testing, User Guide & Screenshots
├── app/                              # Android ARCore + SQLite module
├── ios-client/                       # iOS Swift ARKit module
├── web-ar/                           # Standalone WebXR / Quick Look companion
├── ARStudio_Review2_Presentation.pptx# 14-slide Review 2 Presentation
├── TEAM_CONTRIBUTIONS.md             # Team role & integration matrix
└── README.md
```

---

## 5. Quick Start (Run Server & Automated Tests)

### Start the Java Servlet Server
```powershell
cd backend-servlet
.\run-server.ps1
```
Then open **http://localhost:8080** in your browser.

### Run the 17 Automated Java Backend Tests (SQLite-JDBC & Fallback)
```powershell
cd backend-servlet
.\run-tests.ps1
```
Expected result: `Summary: 17 passed, 0 failed`. Full Java, SQLite-JDBC, Auth, Playwright E2E details and physical-device notes are documented in [docs/TESTING_REPORT.md](docs/TESTING_REPORT.md) and [docs/FINAL_PRODUCTION_AUDIT.md](docs/FINAL_PRODUCTION_AUDIT.md).
