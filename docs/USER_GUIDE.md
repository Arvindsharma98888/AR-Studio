# User Guide — AR-Studio 3D Design & Interior Planner

## 1. Starting the Application

```powershell
cd backend-servlet
.\run-server.ps1
```
Open **http://localhost:8080** in Google Chrome, Microsoft Edge, or Firefox (desktop or mobile Android).

## 2. Workspace Layout

1. **Top Toolbar:**
   - **Projects:** Open the Project Dashboard to search, sort, create, duplicate, or switch workspaces.
   - **New / Undo (`Ctrl+Z`) / Redo (`Ctrl+Y`):** Non-destructive 40-step command history.
   - **Transform Gizmos:** `Move` (`W`), `Rotate` (`E`), `Scale` (`R`), grid **Snap**, **Measure**, **Focus** (`F`), and **Camera Presets** (`Perspective`, `Orthographic`, `Front`, `Back`, `Top`, `Side`).
   - **Import 3D / Export GLB / Save (`Ctrl+S`) / Load / AR Mode.**
2. **Left Sidebar (`Object Library` & `Scene Hierarchy`):**
   - Filter 16 built-in models by `All`, `Prim`, `Furn`, `Room`, `Decor`, or type in the search bar.
   - Click any model card to place it on the floor plane.
   - Hold `Ctrl` + click multiple rows in **Scene Hierarchy** to use **Group**, **Ungroup**, **Floor Y=0**, or **Center X**.
3. **Center 3D Viewport:**
   - Drag to orbit (`Left Click`), pan (`Right Click`), zoom (`Scroll Wheel`), toggle **Grid**, **Axes**, **Shadows**, **Point Light**, or change readout units (`m`, `cm`, `mm`).
4. **Right Inspector (`Object` | `Room` | `Tools & AI`):**
   - **Object:** Edit name, live bounding dimensions, exact XYZ coordinates/angles/scales, 10 PBR presets, base color, roughness, metalness, and opacity.
   - **Room:** Toggle cutaway 3D walls, resize Width/Length/Height, recolor walls/floor, or apply 1-click room templates (`Bedroom Suite`, `Living Room`, `Home Office`, `Dining & Kitchen`, `Empty Room`).
   - **Tools & AI:** Enable Auto-Save, open **Version History** snapshots, take PNG screenshots, export `.gltf`, import/export JSON, adjust Environment Lighting, or run the **Offline AI Layout Assistant**.

## 3. Viewing in Augmented Reality (AR)
- **Desktop Browsers:** Clicking **AR Mode** verifies browser/hardware capabilities and transparently informs you when `immersive-ar` is unavailable on desktop hardware.
- **Android ARCore Devices:** Serve over HTTPS (or forward `localhost:8080` via `adb reverse tcp:8080 tcp:8080`) in Android Chrome, tap **AR Mode**, scan a floor surface, and tap to anchor your 3D furniture in the room.
