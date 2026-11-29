# AR Studio — Cross-Platform Augmented Reality & Java Servlet Suite (Review 2)

[![Java](https://img.shields.io/badge/Language-Java_17%2B-orange.svg)](https://www.oracle.com/java/)
[![Servlets](https://img.shields.io/badge/Backend-Jakarta_Servlet_6.0-blue.svg)](https://jakarta.ee/)
[![Android](https://img.shields.io/badge/Android-ARCore_%2B_SQLite-green.svg)](https://developer.android.com/)
[![iOS](https://img.shields.io/badge/iOS-ARKit_6_%2B_SceneKit-lightgrey.svg)](https://developer.apple.com/augmented-reality/)
[![License](https://img.shields.io/badge/License-MIT-lightgrey.svg)](LICENSE)

**AR Studio** is a modular, cross-platform Augmented Reality application featuring:
1. **Native Android App (`app/`):** Java + Google ARCore + Sceneform + SQLite DAO persistence + multithreaded `ExecutorService`.
2. **Java Servlet Backend & Web Console (`backend-servlet/`):** RESTful `HttpServlet` endpoints (`SceneServlet`, `ObjectCatalogServlet`, `HealthServlet`), JDBC SQLite/relational persistence, and a responsive dark-glassmorphic Web Dashboard.
3. **Native iOS App (`ios-client/`):** Swift + Apple ARKit + SceneKit with horizontal plane tracking and multi-touch gestures.
4. **Web-AR Viewer (`web-ar/`):** Three.js WebGL interactive previewer + Safari USDZ AR Quick Look server.

---

## Review 2 Rubric & Architecture Compliance

### 1. Project Structure, Database Design & Connectivity
- **Relational Schema (1-to-Many with Cascade Delete):**
  - `scenes (id PK, scene_name, platform, timestamp, object_count)`
  - `placed_objects (id PK, scene_id FK -> scenes.id ON DELETE CASCADE, object_type, pos_x, pos_y, pos_z, rot_y, scale)`
- **Android Persistence:** `AppDatabaseHelper` (thread-safe Singleton with `setForeignKeyConstraintsEnabled(true)`), `GenericDao<T, ID>`, `SceneDao`, `SceneDaoImpl` with ACID transactions (`beginTransaction()` / `setTransactionSuccessful()`), executed asynchronously via `ARThreadPoolManager`.
- **Servlet Persistence:** `DatabaseManager` (Singleton supporting SQLite JDBC in Tomcat/Maven and atomic relational store in standalone JDK mode).

### 2. Java GUI / Web Marking Rubric Alignment
| Criterion | Marks | Implementation in Repository |
| :--- | :---: | :--- |
| **Servlet Implementation** | **10** | `SceneServlet` (`GET`/`POST`/`DELETE /api/scenes`), `ObjectCatalogServlet` (`GET /api/objects`), `HealthServlet` (`GET /api/health`), `web.xml`, responsive `index.html` console |
| **Code Quality & Testing** | **10** | Modular OOP packages, Javadoc comments, checked custom exceptions, `Review2TestSuite` (6/6 automated tests passing) + Android JUnit tests (`app/src/test`) |
| **Code Quality & Execution** | **5** | Fixed Review 1 Android/iOS runtime issues, wired Save/Restore SQLite scenes into `ArActivity`, standalone `EmbeddedServletServer` execution |
| **Teamwork & Collaboration** | **5** | Explicit 4-member ownership & integration workflow documented in [`TEAM_CONTRIBUTIONS.md`](TEAM_CONTRIBUTIONS.md) |
| **Innovation / Extra Effort** | **2** | Unified cross-platform AR ecosystem (Android ARCore + iOS ARKit + Web-AR Three.js/USDZ + Java Servlet Cloud Scene Sync) |

---

## Key Review 1 -> Review 2 Bug Fixes
- **Android (`ArActivity`, `ARCoreHelper`, `CustomArFragment`, `ObjectRenderableFactory`):**
  - Added `ArCoreApk.requestInstall()` check in `onResume()` to avoid crashes when Play Services for AR is missing/outdated.
  - Wired `SceneDaoImpl` + `ARThreadPoolManager` directly into `ArActivity` (`Save` and `Scenes` restore/delete dialogs).
  - Forwarded child `Node` tap events in compound models (`CHAIR`, `TABLE`, `PLANT`) to parent `TransformableNode`.
  - Enabled SQLite `setForeignKeyConstraintsEnabled(true)` in `AppDatabaseHelper.onConfigure()`.
  - Guarded `CustomArFragment.onArUnavailableException()` against detached/destroyed activity `BadTokenException`.
- **iOS (`ios-client/ARStudio/Controllers/ARViewController.swift`):**
  - Fixed camera permission vs `startARSession()` race on first launch (waits for `AVCaptureDevice.requestAccess` approval).
  - Isolated 1-finger pan (`maximumNumberOfTouches = 1`) from simultaneous 2-finger pinch/rotate gestures.
  - Fixed pan translation to update `simdWorldPosition` without overwriting rotation/tilt.
  - Added `gestureRecognizer(_:shouldReceive:)` to stop taps on HUD overlays from placing objects.
- **Web-AR (`web-ar/server.js`):**
  - Removed stale hardcoded tunnel URL and added `/api/health` + dynamic LAN IP / `PUBLIC_URL` support.

---

## Repository Structure

```text
ARStudio/
├── app/                          # Android Java + ARCore + SQLite App
│   ├── src/main/java/com/arstudio/
│   │   ├── ArActivity.java       # Live AR viewfinder + Save/Load SQLite scenes
│   │   ├── MainActivity.java     # Home dashboard & ARCore readiness badge
│   │   ├── GalleryActivity.java  # 3D model catalog
│   │   ├── ar/                   # CustomArFragment, ObjectRenderableFactory
│   │   ├── concurrency/          # ARThreadPoolManager (ExecutorService + AtomicInteger)
│   │   ├── db/                   # AppDatabaseHelper, GenericDao, SceneDaoImpl
│   │   ├── exception/            # ARCustomException hierarchy
│   │   └── model/geometry/       # ARGeometry, AbstractGeometry, Primitive/Compound
│   └── src/test/java/            # Android JUnit unit tests
├── backend-servlet/              # Java Servlet Backend + Web Console + Test Suite
│   ├── pom.xml                   # Maven WAR build (Jakarta Servlet 6.0 + SQLite JDBC)
│   ├── run-server.ps1            # One-command standalone Servlet launcher
│   ├── run-tests.ps1             # One-command automated Java test runner
│   └── src/
│       ├── main/java/com/arstudio/servlet/   # SceneServlet, ObjectCatalogServlet, HealthServlet
│       ├── main/java/com/arstudio/backend/db/# DatabaseManager, SceneEntity, PlacedObjectEntity
│       ├── main/webapp/                      # WEB-INF/web.xml + responsive index.html
│       └── test/java/com/arstudio/backend/   # Review2TestSuite.java
├── ios-client/                   # Native iOS Swift + ARKit + SceneKit app
├── web-ar/                       # Three.js + USDZ Web-AR server
├── TEAM_CONTRIBUTIONS.md         # 4-member responsibility & integration matrix
└── README.md
```

---

## Requirements & How to Run

### 1. Java Servlet Backend & Automated Tests (Windows / macOS / Linux)
- **Prerequisite:** JDK 17+ (`javac` and `java` on `PATH`)
- **Run Automated Tests (6 test suites):**
  ```powershell
  cd backend-servlet
  .\run-tests.ps1
  ```
- **Run Live Servlet Server & Web Console:**
  ```powershell
  cd backend-servlet
  .\run-server.ps1
  ```
  Then open **http://localhost:8080** in your browser (or deploy `mvn package` WAR to Apache Tomcat 10.1+).

### 2. Android App (`app/`)
- **Prerequisites:** Android Studio + JDK 17 + Android device (API 24+) with Google Play Services for AR.
- Build debug APK:
  ```bash
  ./gradlew assembleDebug
  ```

### 3. Web-AR Viewer (`web-ar/`)
- **Prerequisite:** Node.js 18+
  ```bash
  cd web-ar
  npm install
  node server.js
  ```

### 4. iOS Native App (`ios-client/`)
- **Prerequisite:** macOS with Xcode 15+ and an iPhone/iPad running iOS 15.0+.
- Open `ios-client/ARStudio-iOS.xcodeproj` in Xcode and run (`Cmd + R`).

---

## Team Members
1. **Aditya Raj** — Lead Research & AR Architecture
2. **Abhishek Kumar** — Database Design & Java Servlets
3. **Arvind Sharma** — Computer Vision, Automated Testing & Web-AR
4. **Ankit Chauhan** — UI/UX Design, iOS ARKit & System Integration
