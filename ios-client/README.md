# AR Studio (iOS) - Native Augmented Reality Application

AR Studio is a native iOS Augmented Reality application built using **Swift**, **Apple ARKit**, and **SceneKit**.

---

## 🚀 Native iOS ARKit Architecture

On Android, camera tracking relies on Google Play Services for AR (ARCore), which is hardware-dependent, frequently missing on uncertified devices, and susceptible to driver mismatches and runtime crashes.

**On iOS, ARKit is built directly into the operating system and Apple Silicon:**
1. **Zero External Services:** No separate APK or Play Services required. ARKit runs out-of-the-box on every iPhone from iPhone 6s to iPhone 16 Pro and iPad.
2. **Unified Hardware Pipeline:** Camera frames stream at 60 FPS directly into the Apple Neural Engine and Metal GPU without driver fragmentation.
3. **Hardware-Accelerated VIO:** Visual-Inertial Odometry pairs optical feature points with the iPhone's high-frequency IMU sensors for stable horizontal surface detection.
4. **Crash-Resistant Lifecycle:** Session interruption delegates (`sessionWasInterrupted`, `sessionInterruptionEnded`) handle phone calls and backgrounding without crashing.

---

## 📱 Features Included

- **Home Screen:** Modern, clean dashboard with Explore in AR, 3D Object Gallery, How AR Works, and About.
- **AR Camera & Surface Detection:**
  - Real iPhone camera feed via `ARSCNView`
  - Horizontal plane detection (floors, desks, tables)
  - Scanning instructions banner
  - Surface-detected status badge (Amber: Searching / Emerald: Detected)
  - Interactive cyan plane grid overlay with toggle switch
- **6 Procedural 3D Objects:**
  1. **3D Cube:** 0.16m geometric prism (Sky Blue PBR)
  2. **3D Sphere:** 0.10m radius specular sphere (Ruby Red PBR)
  3. **3D Cylinder:** 0.08m radius, 0.20m height (Emerald Green PBR)
  4. **Modern Chair:** 4 turned legs, seat deck, and backrest (Charcoal matte)
  5. **Study Table:** Broad tabletop deck supported by 4 cylindrical posts (Walnut finish)
  6. **Potted Plant:** Terracotta planter, organic soil, stem, and green foliage canopy
- **Multi-Touch Gestures:**
  - **1-Finger Drag:** Moves the selected object along detected surfaces (`UIPanGestureRecognizer`).
  - **2-Finger Pinch:** Scales the object smoothly between 0.2× and 3.5× (`UIPinchGestureRecognizer`).
  - **2-Finger Twist:** Rotates the object around its vertical axis (`UIRotationGestureRecognizer`).
  - **Tap to Select:** Reveals the floating selection toolbar.
  - **Delete Button:** Removes individual placed objects.
  - **Reset Scene Button:** Prompts confirmation to clear all placed objects.
- **Bottom Carousel:** Horizontal scrollable selector for quick object swapping.
- **3D Gallery:** Detailed dimensions, categories, and direct "Place in AR" action.
- **How AR Works:** Explains SLAM, VIO, horizontal plane detection, anchors, and PBR lighting.
- **About Screen:** Architectural overview and system specifications.

---

## 🛠 Project Structure

```
ARStudio-iOS/
├── ARStudio-iOS.xcodeproj/
│   └── project.pbxproj            # Xcode Project Configuration
├── ARStudio/
│   ├── App/
│   │   ├── AppDelegate.swift      # Application Lifecycle
│   │   ├── SceneDelegate.swift    # Window & Navigation Setup
│   │   └── Info.plist             # Camera Permission (NSCameraUsageDescription) & Capabilities
│   ├── Controllers/
│   │   ├── HomeViewController.swift         # Modern Home Dashboard
│   │   ├── ARViewController.swift           # ARKit Camera, Gestures & Tracking
│   │   ├── GalleryViewController.swift      # 3D Model Catalog
│   │   ├── HowARWorksViewController.swift   # Educational Guide
│   │   └── AboutViewController.swift        # Architecture & Specs
│   ├── Models/
│   │   └── ARObjectType.swift     # 6 3D Model Definitions
│   └── Services/
│       ├── ObjectGeometryFactory.swift # Procedural 3D SceneKit Geometry
│       └── ARPlaneManager.swift        # Horizontal Plane Visualizer
└── README.md
```

---

## 📲 How to Run in Xcode

1. Open `ARStudio-iOS.xcodeproj` in **Xcode** (on macOS).
2. Connect an iPhone or iPad running iOS 15.0 or later.
3. Select your development team under **Signing & Capabilities**.
4. Press **Cmd + R** (Run).
5. When prompted, tap **Allow** on the camera access dialog to start scanning real-world surfaces!
