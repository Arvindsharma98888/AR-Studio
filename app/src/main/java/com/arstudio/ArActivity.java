package com.arstudio;

import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import com.arstudio.ar.CustomArFragment;
import com.arstudio.ar.ObjectRenderableFactory;
import com.arstudio.concurrency.ARThreadPoolManager;
import com.arstudio.db.AppDatabaseHelper;
import com.arstudio.db.PlacedObjectRecord;
import com.arstudio.db.SceneDao;
import com.arstudio.db.SceneDaoImpl;
import com.arstudio.db.SceneRecord;
import com.arstudio.exception.DatabaseOperationException;
import com.arstudio.exception.SurfaceNotDetectedException;
import com.arstudio.model.ArObjectType;
import com.arstudio.model.PlacedObject;
import com.arstudio.model.geometry.ARGeometry;
import com.arstudio.util.ARCoreHelper;
import com.google.android.material.button.MaterialButton;
import com.google.ar.core.Anchor;
import com.google.ar.core.HitResult;
import com.google.ar.core.Plane;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.TrackingState;
import com.google.ar.sceneform.AnchorNode;
import com.google.ar.sceneform.math.Quaternion;
import com.google.ar.sceneform.math.Vector3;
import com.google.ar.sceneform.ux.BaseTransformableNode;
import com.google.ar.sceneform.ux.SelectionVisualizer;
import com.google.ar.sceneform.ux.TransformableNode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * AR Camera Activity.
 * Manages live camera tracking, horizontal surface detection,
 * procedural 3D object placement, transform controls (move, scale, rotate, delete),
 * and asynchronous SQLite scene persistence via SceneDao and ARThreadPoolManager.
 */
public class ArActivity extends AppCompatActivity {

    private static final String TAG = "ArActivity";
    public static final String EXTRA_OBJECT_TYPE = "extra_object_type";

    // AR Fragment & Factory
    private CustomArFragment arFragment;
    private ObjectRenderableFactory renderableFactory;

    // Database & Concurrency Layer
    private SceneDao sceneDao;
    private ARThreadPoolManager threadPoolManager;

    // Placed objects tracking
    private final List<PlacedObject> placedObjects = new ArrayList<>();
    private PlacedObject selectedPlacedObject = null;
    private ArObjectType currentObjectType = ArObjectType.CUBE;

    // UI Elements
    private ImageButton btnBack;
    private TextView tvSurfaceStatus;
    private ImageButton btnTogglePlanes;
    private ImageButton btnHelpAr;
    private ImageButton btnResetScene;

    private LinearLayout layoutScanInstruction;
    private ImageView ivScanIcon;
    private TextView tvScanInstruction;

    private CardView cardSelectedObject;
    private ImageView ivSelectedIcon;
    private TextView tvSelectedObjectName;
    private TextView tvSelectedGestureHint;
    private MaterialButton btnDeleteSelected;

    private TextView tvPlacedCount;
    private MaterialButton btnSaveScene;
    private MaterialButton btnLoadScenes;
    private LinearLayout layoutObjectCarousel;
    private final List<View> carouselViews = new ArrayList<>();

    private boolean isSurfaceDetected = false;
    private boolean arePlanesVisible = true;
    private boolean userRequestedInstall = false;
    private long objectIdCounter = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Verify device compatibility before initializing AR session
        if (!ARCoreHelper.checkIsSupportedDeviceOrFinish(this)) {
            return;
        }

        setContentView(R.layout.activity_ar);

        // Initialize SQLite DAO & Background Thread Pool
        sceneDao = new SceneDaoImpl(AppDatabaseHelper.getInstance(this));
        threadPoolManager = ARThreadPoolManager.getInstance();

        initViews();
        setupListeners();
        setupCarousel();

        // Check if an object was pre-selected from the Gallery
        if (getIntent() != null && getIntent().hasExtra(EXTRA_OBJECT_TYPE)) {
            String typeName = getIntent().getStringExtra(EXTRA_OBJECT_TYPE);
            try {
                if (typeName != null) {
                    selectObjectType(ArObjectType.valueOf(typeName));
                }
            } catch (Exception e) {
                Log.w(TAG, "Invalid object type passed: " + typeName);
            }
        }

        // Initialize Procedural 3D Renderable Factory
        renderableFactory = new ObjectRenderableFactory();
        renderableFactory.initialize(
                this,
                () -> Log.d(TAG, "Renderable factory initialized successfully"),
                error -> Toast.makeText(this, "3D material initialization warning: " + error.getMessage(), Toast.LENGTH_LONG).show()
        );

        setupArFragment();
    }

    private void initViews() {
        btnBack = findViewById(R.id.btnBack);
        tvSurfaceStatus = findViewById(R.id.tvSurfaceStatus);
        btnTogglePlanes = findViewById(R.id.btnTogglePlanes);
        btnHelpAr = findViewById(R.id.btnHelpAr);
        btnResetScene = findViewById(R.id.btnResetScene);

        layoutScanInstruction = findViewById(R.id.layoutScanInstruction);
        ivScanIcon = findViewById(R.id.ivScanIcon);
        tvScanInstruction = findViewById(R.id.tvScanInstruction);

        cardSelectedObject = findViewById(R.id.cardSelectedObject);
        ivSelectedIcon = findViewById(R.id.ivSelectedIcon);
        tvSelectedObjectName = findViewById(R.id.tvSelectedObjectName);
        tvSelectedGestureHint = findViewById(R.id.tvSelectedGestureHint);
        btnDeleteSelected = findViewById(R.id.btnDeleteSelected);

        tvPlacedCount = findViewById(R.id.tvPlacedCount);
        btnSaveScene = findViewById(R.id.btnSaveScene);
        btnLoadScenes = findViewById(R.id.btnLoadScenes);
        layoutObjectCarousel = findViewById(R.id.layoutObjectCarousel);
    }

    private void setupListeners() {
        btnBack.setOnClickListener(v -> finish());
        btnTogglePlanes.setOnClickListener(v -> togglePlaneVisualization());
        btnHelpAr.setOnClickListener(v -> showArHelpDialog());
        btnResetScene.setOnClickListener(v -> confirmResetScene());
        btnDeleteSelected.setOnClickListener(v -> deleteSelectedObject());
        btnSaveScene.setOnClickListener(v -> promptSaveScene());
        btnLoadScenes.setOnClickListener(v -> openSavedScenesDialog());
    }

    private void setupCarousel() {
        layoutObjectCarousel.removeAllViews();
        carouselViews.clear();

        LayoutInflater inflater = LayoutInflater.from(this);
        for (ArObjectType type : ArObjectType.values()) {
            View itemView = inflater.inflate(R.layout.item_object_selector, layoutObjectCarousel, false);
            ImageView ivIcon = itemView.findViewById(R.id.ivItemIcon);
            TextView tvName = itemView.findViewById(R.id.tvItemName);

            ivIcon.setImageResource(type.getIconResId());
            tvName.setText(type.getDisplayName().replace("3D ", ""));

            itemView.setOnClickListener(v -> selectObjectType(type));

            layoutObjectCarousel.addView(itemView);
            carouselViews.add(itemView);
        }

        updateCarouselSelection();
    }

    private void selectObjectType(ArObjectType type) {
        this.currentObjectType = type;
        updateCarouselSelection();
        Toast.makeText(this, "Selected: " + type.getDisplayName(), Toast.LENGTH_SHORT).show();
    }

    private void updateCarouselSelection() {
        ArObjectType[] values = ArObjectType.values();
        for (int i = 0; i < carouselViews.size(); i++) {
            View view = carouselViews.get(i);
            boolean isSelected = (values[i] == currentObjectType);
            view.setBackgroundResource(isSelected ? R.drawable.bg_item_selected : R.drawable.bg_item_unselected);
            ImageView ivIcon = view.findViewById(R.id.ivItemIcon);
            ivIcon.setColorFilter(isSelected
                    ? ContextCompat.getColor(this, R.color.accent)
                    : ContextCompat.getColor(this, R.color.text_muted));
        }
    }

    private void setupArFragment() {
        arFragment = (CustomArFragment) getSupportFragmentManager().findFragmentById(R.id.arFragment);
        if (arFragment == null) {
            Log.e(TAG, "CustomArFragment not found in layout");
            return;
        }

        arFragment.setOnTapArPlaneListener((hitResult, plane, motionEvent) -> {
            try {
                if (plane.getType() != Plane.Type.HORIZONTAL_UPWARD_FACING) {
                    throw new SurfaceNotDetectedException("Please tap on a horizontal surface (table, desk, floor)");
                }
                placeObject(hitResult);
            } catch (SurfaceNotDetectedException e) {
                Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        arFragment.getArSceneView().getScene().addOnUpdateListener(frameTime -> updateSurfaceDetectionStatus());

        SelectionVisualizer defaultVisualizer = arFragment.getTransformationSystem().getSelectionVisualizer();
        arFragment.getTransformationSystem().setSelectionVisualizer(new SelectionVisualizer() {
            @Override
            public void applySelectionVisual(BaseTransformableNode node) {
                if (defaultVisualizer != null) {
                    defaultVisualizer.applySelectionVisual(node);
                }
                runOnUiThread(() -> handleNodeSelection(node));
            }

            @Override
            public void removeSelectionVisual(BaseTransformableNode node) {
                if (defaultVisualizer != null) {
                    defaultVisualizer.removeSelectionVisual(node);
                }
                runOnUiThread(() -> handleNodeDeselection(node));
            }
        });
    }

    private void updateSurfaceDetectionStatus() {
        if (arFragment == null || arFragment.getArSceneView() == null) return;
        Session session = arFragment.getArSceneView().getSession();
        if (session == null) return;

        Collection<Plane> planes = session.getAllTrackables(Plane.class);
        boolean horizontalPlaneFound = false;

        for (Plane plane : planes) {
            if (plane.getType() == Plane.Type.HORIZONTAL_UPWARD_FACING &&
                    plane.getTrackingState() == TrackingState.TRACKING) {
                horizontalPlaneFound = true;
                break;
            }
        }

        if (horizontalPlaneFound != isSurfaceDetected) {
            isSurfaceDetected = horizontalPlaneFound;
            runOnUiThread(() -> {
                if (isSurfaceDetected) {
                    tvSurfaceStatus.setText(R.string.surface_detected);
                    tvSurfaceStatus.setBackgroundResource(R.drawable.bg_status_badge_detected);
                    tvSurfaceStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_secondary));

                    tvScanInstruction.setText("Surface Detected • Tap surface to place " + currentObjectType.getDisplayName());
                    ivScanIcon.setColorFilter(ContextCompat.getColor(this, R.color.accent_secondary));
                } else {
                    tvSurfaceStatus.setText(R.string.surface_searching);
                    tvSurfaceStatus.setBackgroundResource(R.drawable.bg_status_badge_searching);
                    tvSurfaceStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_warning));

                    tvScanInstruction.setText(R.string.scanning_instruction);
                    ivScanIcon.setColorFilter(ContextCompat.getColor(this, R.color.accent_warning));
                }
            });
        }
    }

    private void placeObject(HitResult hitResult) {
        if (!renderableFactory.isReady()) {
            Toast.makeText(this, "Preparing 3D geometry… please try again", Toast.LENGTH_SHORT).show();
            return;
        }

        Anchor anchor = hitResult.createAnchor();
        spawnObjectOnAnchor(anchor, currentObjectType, 1.0f, 0.0f);
    }

    private void spawnObjectOnAnchor(Anchor anchor, ArObjectType type, float scale, float rotYDeg) {
        AnchorNode anchorNode = new AnchorNode(anchor);
        anchorNode.setParent(arFragment.getArSceneView().getScene());

        TransformableNode transformableNode = new TransformableNode(arFragment.getTransformationSystem());
        transformableNode.setParent(anchorNode);

        transformableNode.getScaleController().setMinScale(0.2f);
        transformableNode.getScaleController().setMaxScale(3.5f);

        float clampedScale = Math.max(0.2f, Math.min(3.5f, scale));
        transformableNode.setLocalScale(new Vector3(clampedScale, clampedScale, clampedScale));
        if (rotYDeg != 0.0f) {
            transformableNode.setLocalRotation(Quaternion.axisAngle(new Vector3(0f, 1f, 0f), rotYDeg));
        }

        renderableFactory.populateNode(transformableNode, type);
        transformableNode.select();

        PlacedObject placedObject = new PlacedObject(++objectIdCounter, anchorNode, transformableNode, type);
        placedObjects.add(placedObject);
        updatePlacedCount();

        transformableNode.setOnTapListener((hitTestResult, motionEvent) -> {
            transformableNode.select();
            handleNodeSelection(transformableNode);
        });

        handleNodeSelection(transformableNode);
    }

    private void handleNodeSelection(BaseTransformableNode selectedNode) {
        if (selectedNode != null) {
            PlacedObject matched = null;
            for (PlacedObject po : placedObjects) {
                if (po.getTransformableNode() == selectedNode) {
                    matched = po;
                    break;
                }
            }

            if (matched != null) {
                selectedPlacedObject = matched;
                cardSelectedObject.setVisibility(View.VISIBLE);
                tvSelectedObjectName.setText("Selected: " + matched.getObjectType().getDisplayName());
                ivSelectedIcon.setImageResource(matched.getObjectType().getIconResId());

                float scale = matched.getTransformableNode().getLocalScale().x;
                ARGeometry geometry = ObjectRenderableFactory.buildGeometrySpec(matched.getObjectType(), scale);
                String kind = geometry.isCompoundModel() ? "Compound" : "Primitive";
                tvSelectedGestureHint.setText(String.format(
                        Locale.US,
                        "Drag • Pinch • Rotate | %s Vol: %.4f m³",
                        kind,
                        geometry.getPhysicalBoundingVolume()
                ));
                return;
            }
        }

        selectedPlacedObject = null;
        cardSelectedObject.setVisibility(View.GONE);
    }

    private void handleNodeDeselection(BaseTransformableNode deselectedNode) {
        if (selectedPlacedObject != null && selectedPlacedObject.getTransformableNode() == deselectedNode) {
            selectedPlacedObject = null;
            cardSelectedObject.setVisibility(View.GONE);
        }
    }

    private void deleteSelectedObject() {
        if (selectedPlacedObject != null) {
            selectedPlacedObject.remove();
            placedObjects.remove(selectedPlacedObject);
            selectedPlacedObject = null;
            cardSelectedObject.setVisibility(View.GONE);
            updatePlacedCount();
            Toast.makeText(this, "Object deleted", Toast.LENGTH_SHORT).show();
        }
    }

    private void promptSaveScene() {
        if (placedObjects.isEmpty()) {
            Toast.makeText(this, "Place at least one 3D object before saving scene", Toast.LENGTH_SHORT).show();
            return;
        }

        final EditText input = new EditText(this);
        input.setHint("e.g. Living Room Layout");
        input.setText("AR Scene " + (System.currentTimeMillis() % 1000));
        input.setPadding(48, 32, 48, 24);

        new AlertDialog.Builder(this)
                .setTitle("Save AR Scene to SQLite")
                .setMessage("Saves " + placedObjects.size() + " object(s) via SceneDaoImpl & ARThreadPoolManager:")
                .setView(input)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        name = "Untitled AR Scene";
                    }
                    saveCurrentSceneAsync(name);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveCurrentSceneAsync(String sceneName) {
        final List<PlacedObjectRecord> records = new ArrayList<>();
        for (PlacedObject po : placedObjects) {
            Vector3 worldPos = po.getAnchorNode().getWorldPosition();
            Vector3 localScale = po.getTransformableNode().getLocalScale();
            Quaternion localRot = po.getTransformableNode().getLocalRotation();
            float yawDeg = (float) Math.toDegrees(2.0 * Math.atan2(localRot.y, localRot.w));
            records.add(new PlacedObjectRecord(
                    -1,
                    po.getObjectType().name(),
                    worldPos.x,
                    worldPos.y,
                    worldPos.z,
                    yawDeg,
                    localScale.x
            ));
        }

        final SceneRecord sceneRecord = new SceneRecord(sceneName, System.currentTimeMillis(), records.size());
        threadPoolManager.executeInBackground(() -> {
            try {
                long savedId = sceneDao.saveFullScene(sceneRecord, records);
                threadPoolManager.postToMainThread(() -> Toast.makeText(
                        this,
                        "Saved '" + sceneName + "' (ID #" + savedId + ") to SQLite",
                        Toast.LENGTH_LONG
                ).show());
            } catch (DatabaseOperationException e) {
                Log.e(TAG, "Failed to save AR scene", e);
                threadPoolManager.postToMainThread(() -> Toast.makeText(
                        this,
                        "Database save failed: " + e.getMessage(),
                        Toast.LENGTH_LONG
                ).show());
            }
        });
    }

    private void openSavedScenesDialog() {
        threadPoolManager.executeInBackground(() -> {
            try {
                List<SceneRecord> scenes = sceneDao.findAll();
                threadPoolManager.postToMainThread(() -> showSavedScenesDialog(scenes));
            } catch (DatabaseOperationException e) {
                Log.e(TAG, "Failed to load saved scenes", e);
                threadPoolManager.postToMainThread(() -> Toast.makeText(
                        this,
                        "Database read failed: " + e.getMessage(),
                        Toast.LENGTH_LONG
                ).show());
            }
        });
    }

    private void showSavedScenesDialog(List<SceneRecord> scenes) {
        if (isFinishing() || isDestroyed()) return;
        if (scenes.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Saved AR Scenes (SQLite)")
                    .setMessage("No saved scenes yet. Place 3D objects on a surface and tap Save.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault());
        String[] labels = new String[scenes.size()];
        for (int i = 0; i < scenes.size(); i++) {
            SceneRecord s = scenes.get(i);
            labels[i] = s.getSceneName() + " (" + s.getObjectCount() + " objects • " + sdf.format(new Date(s.getTimestamp())) + ")";
        }

        new AlertDialog.Builder(this)
                .setTitle("Saved AR Scenes (SQLite)")
                .setItems(labels, (dialog, which) -> showSceneActionDialog(scenes.get(which)))
                .setNegativeButton("Close", null)
                .show();
    }

    private void showSceneActionDialog(SceneRecord scene) {
        new AlertDialog.Builder(this)
                .setTitle(scene.getSceneName())
                .setMessage("Objects recorded: " + scene.getObjectCount() + "\nRestore onto the first detected horizontal plane, or delete this record.")
                .setPositiveButton("Restore in AR", (d, w) -> restoreSceneAsync(scene))
                .setNeutralButton("Delete", (d, w) -> deleteSceneAsync(scene))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void restoreSceneAsync(SceneRecord scene) {
        threadPoolManager.executeInBackground(() -> {
            try {
                List<PlacedObjectRecord> records = sceneDao.getObjectsForScene(scene.getId());
                threadPoolManager.postToMainThread(() -> restoreRecordsIntoLiveSession(scene, records));
            } catch (DatabaseOperationException e) {
                threadPoolManager.postToMainThread(() -> Toast.makeText(
                        this, "Error loading scene objects: " + e.getMessage(), Toast.LENGTH_LONG
                ).show());
            }
        });
    }

    private void restoreRecordsIntoLiveSession(SceneRecord scene, List<PlacedObjectRecord> records) {
        if (arFragment == null || arFragment.getArSceneView() == null || arFragment.getArSceneView().getSession() == null) {
            Toast.makeText(this, "AR session not active yet", Toast.LENGTH_SHORT).show();
            return;
        }

        Session session = arFragment.getArSceneView().getSession();
        Plane targetPlane = null;
        for (Plane plane : session.getAllTrackables(Plane.class)) {
            if (plane.getType() == Plane.Type.HORIZONTAL_UPWARD_FACING &&
                    plane.getTrackingState() == TrackingState.TRACKING) {
                targetPlane = plane;
                break;
            }
        }

        if (targetPlane == null) {
            Toast.makeText(this, "Scan a flat surface first before restoring '" + scene.getSceneName() + "'", Toast.LENGTH_LONG).show();
            return;
        }

        clearAllPlacedObjects();
        Pose basePose = targetPlane.getCenterPose();
        int restored = 0;
        for (int i = 0; i < records.size(); i++) {
            PlacedObjectRecord rec = records.get(i);
            try {
                ArObjectType type = ArObjectType.valueOf(rec.getObjectType());
                float offsetX = (i - (records.size() - 1) / 2.0f) * 0.28f;
                Pose objectPose = basePose.compose(Pose.makeTranslation(offsetX, 0f, 0f));
                Anchor anchor = targetPlane.createAnchor(objectPose);
                spawnObjectOnAnchor(anchor, type, rec.getScale(), rec.getRotY());
                restored++;
            } catch (Exception e) {
                Log.w(TAG, "Skipping object during restore: " + rec.getObjectType(), e);
            }
        }

        Toast.makeText(this, "Restored " + restored + " object(s) from '" + scene.getSceneName() + "'", Toast.LENGTH_SHORT).show();
    }

    private void deleteSceneAsync(SceneRecord scene) {
        threadPoolManager.executeInBackground(() -> {
            try {
                sceneDao.deleteById(scene.getId());
                threadPoolManager.postToMainThread(() ->
                        Toast.makeText(this, "Deleted scene '" + scene.getSceneName() + "'", Toast.LENGTH_SHORT).show());
            } catch (DatabaseOperationException e) {
                threadPoolManager.postToMainThread(() ->
                        Toast.makeText(this, "Delete failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void clearAllPlacedObjects() {
        for (PlacedObject po : placedObjects) {
            po.remove();
        }
        placedObjects.clear();
        selectedPlacedObject = null;
        cardSelectedObject.setVisibility(View.GONE);
        updatePlacedCount();
    }

    private void confirmResetScene() {
        if (placedObjects.isEmpty()) {
            Toast.makeText(this, "Scene is already empty", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Reset Scene")
                .setMessage("Remove all " + placedObjects.size() + " placed 3D objects from the AR scene?")
                .setPositiveButton("Reset All", (dialog, which) -> {
                    clearAllPlacedObjects();
                    Toast.makeText(this, "Scene cleared", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void togglePlaneVisualization() {
        arePlanesVisible = !arePlanesVisible;
        if (arFragment != null && arFragment.getArSceneView() != null) {
            arFragment.getArSceneView().getPlaneRenderer().setEnabled(arePlanesVisible);
        }
        btnTogglePlanes.setColorFilter(arePlanesVisible
                ? ContextCompat.getColor(this, R.color.accent)
                : ContextCompat.getColor(this, R.color.text_muted));
        Toast.makeText(this, "Plane Grid: " + (arePlanesVisible ? "Visible" : "Hidden"), Toast.LENGTH_SHORT).show();
    }

    private void updatePlacedCount() {
        tvPlacedCount.setText("Placed: " + placedObjects.size());
    }

    private void showArHelpDialog() {
        new AlertDialog.Builder(this)
                .setTitle("AR Studio Guide")
                .setMessage("How to use Augmented Reality:\n\n"
                        + "1. Scan Surface: Move your phone slowly over a flat surface (desk, floor, table) under good lighting.\n\n"
                        + "2. Plane Grid: When dots appear, horizontal surface detection is active.\n\n"
                        + "3. Place Object: Select any 3D asset from the bottom carousel and tap the dots to place it.\n\n"
                        + "4. Move / Resize / Rotate: 1-finger drag, 2-finger pinch, 2-finger twist.\n\n"
                        + "5. Save / Load Scenes: Persist your placed layout in SQLite via Save & Scenes.")
                .setPositiveButton("Got It", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!ARCoreHelper.hasCameraPermission(this)) {
            ARCoreHelper.requestCameraPermission(this);
            return;
        }
        if (!userRequestedInstall) {
            boolean ready = ARCoreHelper.ensureArCoreInstalled(this, true);
            if (!ready) {
                userRequestedInstall = true;
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == ARCoreHelper.CAMERA_PERMISSION_REQUEST_CODE) {
            if (grantResults.length == 0 || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                if (!ARCoreHelper.shouldShowRequestPermissionRationale(this)) {
                    new AlertDialog.Builder(this)
                            .setTitle("Camera Permission Needed")
                            .setMessage("AR Studio requires camera access to track surfaces and place 3D objects in your environment. Please grant camera permission in App Settings.")
                            .setPositiveButton("Settings", (dialog, which) -> ARCoreHelper.openAppSettings(this))
                            .setNegativeButton("Cancel", (dialog, which) -> finish())
                            .setCancelable(false)
                            .show();
                } else {
                    Toast.makeText(this, "Camera permission is required to run AR", Toast.LENGTH_LONG).show();
                    finish();
                }
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        clearAllPlacedObjects();
    }
}
