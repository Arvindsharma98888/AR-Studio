import * as THREE from 'three';
import { OrbitControls } from '/vendor/three/OrbitControls.js';
import { TransformControls } from '/vendor/three/TransformControls.js';
import { GLTFLoader } from '/vendor/three/loaders/GLTFLoader.js';
import { GLTFExporter } from '/vendor/three/exporters/GLTFExporter.js';
import {
  buildObjectMesh,
  applyMaterialToModel,
  disposeObject3D,
  MATERIAL_PRESETS,
  OBJECT_DEFAULTS
} from './models.js';
import { RoomShellBuilder, ROOM_TEMPLATES } from './room.js';
import { WebXRARController } from './ar.js';
import { generateDesignRecommendations } from './assistant.js';

const DEG2RAD = Math.PI / 180;
const RAD2DEG = 180 / Math.PI;
const UNIT_FACTOR = { m: 1, cm: 100, mm: 1000 };

class ARStudioEditor {
  constructor() {
    this.objects = []; // { uid, objectType, objectName, materialColor, roughness, metalness, opacity, materialPreset, parentUid, assetId, group }
    this.nextUid = 1;
    this.selectedUids = new Set();
    this.primarySelectedUid = null;

    this.activeCategory = 'all';
    this.catalogSearchQuery = '';
    this.catalogItems = [];
    this.customAssets = [];

    this.activeProjectId = 1;
    this.activeProjectName = 'Project #1';
    this.activeSceneId = null;
    this.activeSceneName = 'Untitled Scene';
    this.activeSceneDesc = '';

    this.undoStack = [];
    this.redoStack = [];
    this.maxHistory = 45;

    this.snapEnabled = false;
    this.measureEnabled = false;
    this.measurePoints = [];
    this.measureLine = null;
    this.displayUnit = 'm';
    this.autoSaveEnabled = false;
    this.autoSaveTimer = null;
    this.pendingLoadSceneId = null;

    this.gltfLoader = new GLTFLoader();
    this.gltfExporter = new GLTFExporter();

    this.currentUser = null;
    this.authMode = 'login';
    this.initThree();
    this.initAR();
    this.bindUI();
    this.bindKeyboard();
    this.loadHealth();
    this.loadCatalog();
    this.checkAuthSession();
    this.pushUndoState();
  }

  initThree() {
    this.canvas = document.getElementById('viewportCanvas');
    this.stage = document.getElementById('viewportStage');
    this.scene = new THREE.Scene();

    const width = Math.max(320, this.stage.clientWidth);
    const height = Math.max(240, this.stage.clientHeight);
    const aspect = width / height;

    this.perspCamera = new THREE.PerspectiveCamera(48, aspect, 0.05, 120);
    this.perspCamera.position.set(3.2, 2.5, 3.8);

    const orthoSize = 3.2;
    this.orthoCamera = new THREE.OrthographicCamera(-orthoSize * aspect, orthoSize * aspect, orthoSize, -orthoSize, 0.05, 120);
    this.orthoCamera.position.copy(this.perspCamera.position);
    this.activeCamera = this.perspCamera;

    this.renderer = new THREE.WebGLRenderer({ canvas: this.canvas, antialias: true, alpha: true, preserveDrawingBuffer: true });
    this.renderer.setSize(width, height, false);
    this.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    this.renderer.shadowMap.enabled = true;
    this.renderer.shadowMap.type = THREE.PCFSoftShadowMap;

    // Lighting
    this.hemiLight = new THREE.HemisphereLight(0xe2e8f0, 0x1e293b, 0.8);
    this.scene.add(this.hemiLight);

    this.dirLight = new THREE.DirectionalLight(0xffffff, 1.15);
    this.dirLight.position.set(4.5, 7.0, 5.0);
    this.dirLight.castShadow = true;
    this.dirLight.shadow.mapSize.set(1024, 1024);
    this.dirLight.shadow.camera.near = 0.5;
    this.dirLight.shadow.camera.far = 25;
    const d = 6;
    this.dirLight.shadow.camera.left = -d;
    this.dirLight.shadow.camera.right = d;
    this.dirLight.shadow.camera.top = d;
    this.dirLight.shadow.camera.bottom = -d;
    this.scene.add(this.dirLight);

    this.pointLight = new THREE.PointLight(0xfffbeb, 1.0, 12);
    this.pointLight.position.set(0, 2.6, 0);
    this.pointLight.visible = false;
    this.scene.add(this.pointLight);

    // Shadow Floor, Grid & Axes
    const floorMat = new THREE.ShadowMaterial({ opacity: 0.35 });
    const floorMesh = new THREE.Mesh(new THREE.PlaneGeometry(30, 30), floorMat);
    floorMesh.rotation.x = -Math.PI / 2;
    floorMesh.receiveShadow = true;
    floorMesh.name = '__groundPlane';
    this.scene.add(floorMesh);
    this.floorMesh = floorMesh;

    this.gridHelper = new THREE.GridHelper(12, 24, 0x22d3ee, 0x243247);
    this.scene.add(this.gridHelper);

    this.axesHelper = new THREE.AxesHelper(1.4);
    this.axesHelper.position.y = 0.002;
    this.scene.add(this.axesHelper);

    this.roomShell = new RoomShellBuilder(this.scene);

    // OrbitControls & TransformControls
    this.orbitControls = new OrbitControls(this.activeCamera, this.canvas);
    this.orbitControls.enableDamping = true;
    this.orbitControls.dampingFactor = 0.07;
    this.orbitControls.maxPolarAngle = Math.PI / 2 - 0.02;
    this.orbitControls.minDistance = 0.6;
    this.orbitControls.maxDistance = 24;

    this.transformControls = new TransformControls(this.activeCamera, this.canvas);
    this.transformControls.setMode('translate');
    this.scene.add(this.transformControls.getHelper());

    this.transformControls.addEventListener('dragging-changed', (event) => {
      this.orbitControls.enabled = !event.value;
      if (!event.value) {
        this.pushUndoState();
        this.syncInspectorFromSelected();
      }
    });
    this.transformControls.addEventListener('objectChange', () => {
      this.updateSelectionBox();
      this.syncInspectorFromSelected();
    });

    this.selectionBox = new THREE.BoxHelper(new THREE.Object3D(), 0x22d3ee);
    this.selectionBox.visible = false;
    this.scene.add(this.selectionBox);

    this.raycaster = new THREE.Raycaster();
    this.pointerDownPos = { x: 0, y: 0 };
    this.canvas.addEventListener('pointerdown', (e) => {
      this.pointerDownPos = { x: e.clientX, y: e.clientY };
    });
    this.canvas.addEventListener('pointerup', (e) => this.handleCanvasClick(e));

    new ResizeObserver(() => this.resizeRenderer()).observe(this.stage);

    this.renderer.setAnimationLoop((time, frame) => {
      this.orbitControls.update();
      if (this.arController) this.arController.updateFrame(frame);
      this.renderer.render(this.scene, this.activeCamera);
      this.updateRenderHud();
    });
  }

  initAR() {
    const arOverlay = document.getElementById('arOverlayBar');
    this.arController = new WebXRARController({
      renderer: this.renderer,
      scene: this.scene,
      camera: this.activeCamera,
      onStatus: (msg, kind) => this.setStatus(msg, kind),
      onPlaceAtMatrix: (matrix) => {
        const type = this.getPrimarySelected()?.objectType || 'CHAIR';
        const item = this.addObject(type, {}, false);
        const pos = new THREE.Vector3();
        const quat = new THREE.Quaternion();
        const scl = new THREE.Vector3();
        matrix.decompose(pos, quat, scl);
        item.group.position.copy(pos);
        item.group.quaternion.copy(quat);
        this.pushUndoState();
      },
      onSessionEnd: () => {
        arOverlay.classList.remove('visible');
        this.gridHelper.visible = document.getElementById('btnToggleGrid').classList.contains('active-tool');
        this.axesHelper.visible = document.getElementById('btnToggleAxes').classList.contains('active-tool');
        this.setStatus('Exited WebXR AR session.', 'info');
      },
      onUnavailable: (check) => {
        document.getElementById('arUnavailableReason').textContent = check.reason;
        document.getElementById('arCameraStatus').textContent = check.hasCameraDevice
          ? 'Camera hardware detected, but browser lacks WebXR immersive-ar hit-testing.'
          : 'No video input camera detected or camera permission unavailable.';
        document.getElementById('arUnavailableDialog').showModal();
      }
    });
  }

  resizeRenderer() {
    const w = Math.max(240, this.stage.clientWidth);
    const h = Math.max(240, this.stage.clientHeight);
    const aspect = w / h;
    this.perspCamera.aspect = aspect;
    this.perspCamera.updateProjectionMatrix();

    const orthoSize = 3.2;
    this.orthoCamera.left = -orthoSize * aspect;
    this.orthoCamera.right = orthoSize * aspect;
    this.orthoCamera.top = orthoSize;
    this.orthoCamera.bottom = -orthoSize;
    this.orthoCamera.updateProjectionMatrix();

    this.renderer.setSize(w, h, false);
  }

  switchCameraPreset(preset) {
    const target = this.getPrimarySelected()?.group.position.clone() || new THREE.Vector3(0, 0.4, 0);
    if (preset === 'orthographic') {
      this.orthoCamera.position.copy(this.perspCamera.position);
      this.activeCamera = this.orthoCamera;
    } else {
      this.activeCamera = this.perspCamera;
      if (preset === 'front') this.perspCamera.position.set(target.x, target.y + 1.2, target.z + 5.2);
      if (preset === 'back') this.perspCamera.position.set(target.x, target.y + 1.2, target.z - 5.2);
      if (preset === 'top') this.perspCamera.position.set(target.x, target.y + 6.5, target.z + 0.01);
      if (preset === 'side') this.perspCamera.position.set(target.x + 5.2, target.y + 1.2, target.z);
      if (preset === 'perspective') this.perspCamera.position.set(3.2, 2.5, 3.8);
    }
    this.orbitControls.object = this.activeCamera;
    this.orbitControls.target.copy(target);
    this.orbitControls.update();
    this.transformControls.camera = this.activeCamera;
    this.setStatus(`Camera view: ${preset}`, 'info');
  }

  handleCanvasClick(e) {
    if (Math.hypot(e.clientX - this.pointerDownPos.x, e.clientY - this.pointerDownPos.y) > 5) return;
    if (this.transformControls.dragging) return;

    const rect = this.canvas.getBoundingClientRect();
    const ndc = new THREE.Vector2(
      ((e.clientX - rect.left) / rect.width) * 2 - 1,
      -((e.clientY - rect.top) / rect.height) * 2 + 1
    );
    this.raycaster.setFromCamera(ndc, this.activeCamera);

    if (this.measureEnabled) {
      const targets = [...this.objects.map((o) => o.group), this.floorMesh];
      const hits = this.raycaster.intersectObjects(targets, true);
      if (hits.length > 0) {
        this.addMeasurePoint(hits[0].point);
      }
      return;
    }

    const roots = this.objects.map((o) => o.group);
    const hits = this.raycaster.intersectObjects(roots, true);
    if (hits.length > 0) {
      let node = hits[0].object;
      while (node && !node.userData.uid) node = node.parent;
      if (node?.userData.uid) {
        this.selectObject(node.userData.uid, e.ctrlKey || e.metaKey || e.shiftKey);
        return;
      }
    }
    if (!e.ctrlKey && !e.metaKey) this.selectObject(null, false);
  }

  addMeasurePoint(point) {
    this.measurePoints.push(point.clone());
    if (this.measurePoints.length > 2) {
      this.measurePoints = [this.measurePoints[2]];
    }
    if (this.measureLine) {
      this.scene.remove(this.measureLine);
      this.measureLine.geometry.dispose();
      this.measureLine.material.dispose();
      this.measureLine = null;
    }
    if (this.measurePoints.length === 1) {
      document.getElementById('measureReadout').textContent = 'Measure: Click 2nd point...';
    } else if (this.measurePoints.length === 2) {
      const [p1, p2] = this.measurePoints;
      const geo = new THREE.BufferGeometry().setFromPoints([p1, p2]);
      const mat = new THREE.LineBasicMaterial({ color: 0x22d3ee });
      this.measureLine = new THREE.Line(geo, mat);
      this.scene.add(this.measureLine);
      const distM = p1.distanceTo(p2);
      const factor = UNIT_FACTOR[this.displayUnit];
      document.getElementById('measureReadout').textContent =
        `Distance: ${(distM * factor).toFixed(this.displayUnit === 'm' ? 3 : 1)} ${this.displayUnit}`;
    }
  }

  addObject(type, overrides = {}, recordUndo = true) {
    const key = (type || 'CUBE').toUpperCase();
    const def = OBJECT_DEFAULTS[key] || OBJECT_DEFAULTS.CUBE;
    const uid = overrides.uid || this.nextUid++;
    if (uid >= this.nextUid) this.nextUid = uid + 1;

    const color = overrides.materialColor || def.color;
    const roughness = overrides.roughness ?? 0.35;
    const metalness = overrides.metalness ?? 0.12;
    const opacity = overrides.opacity ?? 1.0;
    const materialPreset = overrides.materialPreset || 'custom';
    const objectName = overrides.objectName || `${def.name.replace('3D ', '')} ${uid}`;

    const group = overrides.customGroup || buildObjectMesh(key, { color, roughness, metalness, opacity });
    group.userData.uid = uid;

    const idx = this.objects.length;
    const px = overrides.posX ?? ((idx % 4) - 1.5) * 0.65;
    const py = overrides.posY ?? 0;
    const pz = overrides.posZ ?? (Math.floor(idx / 4) * 0.65 - 0.35);
    group.position.set(px, py, pz);
    group.rotation.set(
      (overrides.rotX ?? 0) * DEG2RAD,
      (overrides.rotY ?? 0) * DEG2RAD,
      (overrides.rotZ ?? 0) * DEG2RAD
    );
    group.scale.set(
      overrides.scaleX ?? 1,
      overrides.scaleY ?? 1,
      overrides.scaleZ ?? 1
    );

    this.scene.add(group);
    const entry = {
      uid,
      objectType: key,
      objectName,
      materialColor: color,
      roughness,
      metalness,
      opacity,
      materialPreset,
      parentUid: overrides.parentUid || '',
      assetId: overrides.assetId || 0,
      group
    };
    this.objects.push(entry);
    this.selectObject(uid, false);
    this.renderHierarchy();
    if (recordUndo) {
      this.pushUndoState();
      this.triggerAutoSaveIfEnabled();
    }
    this.setStatus(`Added ${objectName}`, 'success');
    return entry;
  }

  getPrimarySelected() {
    return this.objects.find((o) => o.uid === this.primarySelectedUid) || null;
  }

  selectObject(uid, additive = false) {
    if (uid === null) {
      this.selectedUids.clear();
      this.primarySelectedUid = null;
    } else if (additive) {
      if (this.selectedUids.has(uid)) {
        this.selectedUids.delete(uid);
        this.primarySelectedUid = this.selectedUids.size ? Array.from(this.selectedUids).pop() : null;
      } else {
        this.selectedUids.add(uid);
        this.primarySelectedUid = uid;
      }
    } else {
      this.selectedUids.clear();
      this.selectedUids.add(uid);
      this.primarySelectedUid = uid;
    }

    const primary = this.getPrimarySelected();
    if (primary) {
      this.transformControls.attach(primary.group);
      this.selectionBox.setFromObject(primary.group);
      this.selectionBox.visible = true;
    } else {
      this.transformControls.detach();
      this.selectionBox.visible = false;
    }

    this.renderHierarchy();
    this.syncInspectorFromSelected();
  }

  updateSelectionBox() {
    const primary = this.getPrimarySelected();
    if (primary) {
      this.selectionBox.setFromObject(primary.group);
      this.selectionBox.visible = true;
    } else {
      this.selectionBox.visible = false;
    }
  }

  groupSelected() {
    if (this.selectedUids.size < 2) {
      this.setStatus('Hold Ctrl and select at least 2 objects to Group.', 'error');
      return;
    }
    const members = this.objects.filter((o) => this.selectedUids.has(o.uid) && !o.parentUid);
    if (members.length < 2) return;

    const center = new THREE.Vector3();
    members.forEach((m) => center.add(m.group.position));
    center.divideScalar(members.length);

    const grpEntry = this.addObject('GROUP', {
      objectName: `Group ${this.nextUid}`,
      posX: center.x,
      posY: 0,
      posZ: center.z
    }, false);

    for (const m of members) {
      m.parentUid = String(grpEntry.uid);
      this.scene.remove(m.group);
      m.group.position.sub(grpEntry.group.position);
      grpEntry.group.add(m.group);
    }
    this.selectObject(grpEntry.uid, false);
    this.pushUndoState();
    this.setStatus(`Grouped ${members.length} objects into ${grpEntry.objectName}`, 'success');
  }

  ungroupSelected() {
    const primary = this.getPrimarySelected();
    if (!primary || primary.objectType !== 'GROUP') {
      this.setStatus('Select a Group node to Ungroup.', 'error');
      return;
    }
    const children = this.objects.filter((o) => o.parentUid === String(primary.uid));
    primary.group.updateMatrixWorld(true);
    for (const child of children) {
      const worldPos = new THREE.Vector3();
      child.group.getWorldPosition(worldPos);
      primary.group.remove(child.group);
      child.group.position.copy(worldPos);
      child.parentUid = '';
      this.scene.add(child.group);
    }
    this.transformControls.detach();
    this.scene.remove(primary.group);
    this.objects = this.objects.filter((o) => o.uid !== primary.uid);
    this.selectObject(children[0]?.uid ?? null, false);
    this.pushUndoState();
    this.setStatus('Ungrouped objects back to scene root.', 'info');
  }

  alignSelected(mode) {
    const targets = this.objects.filter((o) => this.selectedUids.has(o.uid));
    if (!targets.length) return;
    for (const o of targets) {
      if (mode === 'floor') {
        const box = new THREE.Box3().setFromObject(o.group);
        o.group.position.y -= box.min.y;
      } else if (mode === 'centerX') {
        o.group.position.x = 0;
      }
    }
    this.updateSelectionBox();
    this.syncInspectorFromSelected();
    this.pushUndoState();
    this.setStatus(`Aligned ${targets.length} object(s).`, 'info');
  }

  setTransformMode(mode) {
    this.transformControls.setMode(mode);
    document.querySelectorAll('[data-gizmo-mode]').forEach((b) => {
      b.classList.toggle('active-tool', b.dataset.gizmoMode === mode);
    });
    this.setStatus(`Gizmo: ${mode.toUpperCase()}`, 'info');
  }

  focusSelectedObject() {
    const primary = this.getPrimarySelected();
    if (primary) {
      this.orbitControls.target.copy(primary.group.position);
      this.activeCamera.position.copy(primary.group.position).add(new THREE.Vector3(2.2, 1.8, 2.5));
      this.setStatus(`Focused on ${primary.objectName}`, 'info');
    } else {
      this.orbitControls.target.set(0, 0.3, 0);
      this.activeCamera.position.set(3.2, 2.5, 3.8);
      this.setStatus('Camera reset to scene center.', 'info');
    }
    this.orbitControls.update();
  }

  duplicateSelected() {
    const src = this.getPrimarySelected();
    if (!src || src.objectType === 'GROUP') return;
    this.addObject(src.objectType, {
      objectName: `${src.objectName} Copy`,
      materialColor: src.materialColor,
      roughness: src.roughness,
      metalness: src.metalness,
      opacity: src.opacity,
      materialPreset: src.materialPreset,
      assetId: src.assetId,
      posX: Number((src.group.position.x + 0.5).toFixed(2)),
      posY: Number(src.group.position.y.toFixed(2)),
      posZ: Number(src.group.position.z.toFixed(2)),
      rotX: Math.round(src.group.rotation.x * RAD2DEG),
      rotY: Math.round(src.group.rotation.y * RAD2DEG),
      rotZ: Math.round(src.group.rotation.z * RAD2DEG),
      scaleX: Number(src.group.scale.x.toFixed(2)),
      scaleY: Number(src.group.scale.y.toFixed(2)),
      scaleZ: Number(src.group.scale.z.toFixed(2))
    });
  }

  deleteSelected() {
    if (!this.selectedUids.size) return;
    this.transformControls.detach();
    const toDelete = new Set(this.selectedUids);
    for (const o of this.objects) {
      if (toDelete.has(o.uid)) {
        if (o.group.parent) o.group.parent.remove(o.group);
        disposeObject3D(o.group);
      }
    }
    this.objects = this.objects.filter((o) => !toDelete.has(o.uid) && !toDelete.has(Number(o.parentUid)));
    this.selectObject(this.objects.length ? this.objects[this.objects.length - 1].uid : null, false);
    this.pushUndoState();
    this.triggerAutoSaveIfEnabled();
    this.setStatus('Deleted selected object(s).', 'info');
  }

  clearAllObjects(recordUndo = true) {
    this.transformControls.detach();
    this.selectionBox.visible = false;
    for (const o of this.objects) {
      if (!o.parentUid) {
        this.scene.remove(o.group);
        disposeObject3D(o.group);
      }
    }
    this.objects = [];
    this.selectedUids.clear();
    this.primarySelectedUid = null;
    this.renderHierarchy();
    this.syncInspectorFromSelected();
    if (recordUndo) this.pushUndoState();
  }

  resetSelectedTransform() {
    const primary = this.getPrimarySelected();
    if (!primary) return;
    primary.group.position.set(0, 0, 0);
    primary.group.rotation.set(0, 0, 0);
    primary.group.scale.set(1, 1, 1);
    this.updateSelectionBox();
    this.syncInspectorFromSelected();
    this.pushUndoState();
  }

  // Undo / Redo
  captureSnapshot() {
    return {
      room: { ...this.roomShell.config },
      objects: this.objects.map((o) => ({
        uid: o.uid,
        objectType: o.objectType,
        objectName: o.objectName,
        materialColor: o.materialColor,
        roughness: o.roughness,
        metalness: o.metalness,
        opacity: o.opacity,
        materialPreset: o.materialPreset,
        parentUid: o.parentUid,
        assetId: o.assetId,
        posX: Number(o.group.position.x.toFixed(3)),
        posY: Number(o.group.position.y.toFixed(3)),
        posZ: Number(o.group.position.z.toFixed(3)),
        rotX: Number((o.group.rotation.x * RAD2DEG).toFixed(1)),
        rotY: Number((o.group.rotation.y * RAD2DEG).toFixed(1)),
        rotZ: Number((o.group.rotation.z * RAD2DEG).toFixed(1)),
        scaleX: Number(o.group.scale.x.toFixed(3)),
        scaleY: Number(o.group.scale.y.toFixed(3)),
        scaleZ: Number(o.group.scale.z.toFixed(3))
      }))
    };
  }

  pushUndoState() {
    const snap = JSON.stringify(this.captureSnapshot());
    if (this.undoStack.length && this.undoStack[this.undoStack.length - 1] === snap) return;
    this.undoStack.push(snap);
    if (this.undoStack.length > this.maxHistory) this.undoStack.shift();
    this.redoStack = [];
    this.updateUndoRedoButtons();
  }

  restoreSnapshot(snapJson) {
    const snap = typeof snapJson === 'string' ? JSON.parse(snapJson) : snapJson;
    this.clearAllObjects(false);
    if (snap.room) {
      this.roomShell.applyConfig(snap.room);
      this.syncRoomInputs();
    }
    const uidMap = new Map();
    const pendingChildren = [];
    for (const o of snap.objects || []) {
      const created = this.addObject(o.objectType, { ...o, uid: undefined }, false);
      if (o.uid) uidMap.set(String(o.uid), created);
      if (o.parentUid) pendingChildren.push({ child: created, parentKey: String(o.parentUid) });
    }
    for (const { child, parentKey } of pendingChildren) {
      const parent = uidMap.get(parentKey);
      if (parent) {
        this.scene.remove(child.group);
        child.parentUid = String(parent.uid);
        parent.group.add(child.group);
      }
    }
    if (this.objects.length) this.selectObject(this.objects[this.objects.length - 1].uid, false);
    this.updateUndoRedoButtons();
  }

  undo() {
    if (this.undoStack.length <= 1) return;
    this.redoStack.push(this.undoStack.pop());
    this.restoreSnapshot(this.undoStack[this.undoStack.length - 1]);
    this.setStatus('Undo applied.', 'info');
  }

  redo() {
    if (!this.redoStack.length) return;
    const next = this.redoStack.pop();
    this.undoStack.push(next);
    this.restoreSnapshot(next);
    this.setStatus('Redo applied.', 'info');
  }

  updateUndoRedoButtons() {
    document.getElementById('btnUndo').disabled = this.undoStack.length <= 1;
    document.getElementById('btnRedo').disabled = this.redoStack.length === 0;
  }

  // Hierarchy & Inspector
  renderHierarchy() {
    const list = document.getElementById('hierarchyList');
    document.getElementById('hierarchyCount').textContent = String(this.objects.length);
    list.replaceChildren();

    if (!this.objects.length) {
      const empty = document.createElement('div');
      empty.className = 'empty-inspector';
      empty.textContent = 'Scene empty. Click any object card or apply a Room Template.';
      list.appendChild(empty);
      return;
    }

    for (const obj of this.objects) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'hierarchy-item' + (this.selectedUids.has(obj.uid) ? ' selected' : '');
      if (obj.parentUid) btn.style.paddingLeft = '20px';
      btn.onclick = (e) => this.selectObject(obj.uid, e.ctrlKey || e.metaKey || e.shiftKey);

      const left = document.createElement('span');
      left.className = 'hierarchy-label';
      const dot = document.createElement('span');
      dot.className = 'color-dot';
      dot.style.backgroundColor = obj.materialColor;
      const name = document.createElement('span');
      name.textContent = (obj.parentUid ? '↳ ' : '') + obj.objectName;
      left.append(dot, name);

      const typeTag = document.createElement('span');
      typeTag.className = 'hierarchy-type';
      typeTag.textContent = obj.objectType;

      btn.append(left, typeTag);
      list.appendChild(btn);
    }
  }

  syncInspectorFromSelected() {
    const primary = this.getPrimarySelected();
    const emptyEl = document.getElementById('inspectorEmpty');
    const formEl = document.getElementById('inspectorForm');
    const selHud = document.getElementById('selectedHud');
    const statusSelected = document.getElementById('statusSelected');

    if (!primary) {
      emptyEl.style.display = 'block';
      formEl.style.display = 'none';
      selHud.textContent = 'None';
      statusSelected.textContent = 'Selected: None';
      return;
    }

    emptyEl.style.display = 'none';
    formEl.style.display = 'flex';
    const label = this.selectedUids.size > 1
      ? `${primary.objectName} (+${this.selectedUids.size - 1})`
      : `${primary.objectName} (${primary.objectType})`;
    selHud.textContent = label;
    statusSelected.textContent = `Selected: ${label}`;

    const factor = UNIT_FACTOR[this.displayUnit];
    const dec = this.displayUnit === 'm' ? 2 : 1;
    document.querySelectorAll('.unit-label').forEach((el) => { el.textContent = this.displayUnit; });

    document.getElementById('inspName').value = primary.objectName;
    document.getElementById('inspType').textContent = primary.objectType;
    document.getElementById('inspPreset').value = primary.materialPreset || 'custom';
    document.getElementById('inspColor').value = primary.materialColor;
    document.getElementById('inspColorHex').value = primary.materialColor;
    document.getElementById('inspRoughness').value = primary.roughness;
    document.getElementById('roughVal').textContent = primary.roughness.toFixed(2);
    document.getElementById('inspMetalness').value = primary.metalness;
    document.getElementById('metalVal').textContent = primary.metalness.toFixed(2);
    document.getElementById('inspOpacity').value = primary.opacity;
    document.getElementById('opacityVal').textContent = primary.opacity.toFixed(2);

    document.getElementById('posX').value = (primary.group.position.x * factor).toFixed(dec);
    document.getElementById('posY').value = (primary.group.position.y * factor).toFixed(dec);
    document.getElementById('posZ').value = (primary.group.position.z * factor).toFixed(dec);

    document.getElementById('rotX').value = Math.round(primary.group.rotation.x * RAD2DEG);
    document.getElementById('rotY').value = Math.round(primary.group.rotation.y * RAD2DEG);
    document.getElementById('rotZ').value = Math.round(primary.group.rotation.z * RAD2DEG);

    document.getElementById('sclX').value = primary.group.scale.x.toFixed(2);
    document.getElementById('sclY').value = primary.group.scale.y.toFixed(2);
    document.getElementById('sclZ').value = primary.group.scale.z.toFixed(2);

    const box = new THREE.Box3().setFromObject(primary.group);
    const size = new THREE.Vector3();
    box.getSize(size);
    document.getElementById('inspDimensions').textContent =
      `${(size.x * factor).toFixed(dec)} × ${(size.y * factor).toFixed(dec)} × ${(size.z * factor).toFixed(dec)} ${this.displayUnit}`;
  }

  applyInspectorToSelected(commitUndo = false) {
    const primary = this.getPrimarySelected();
    if (!primary) return;

    const nameVal = document.getElementById('inspName').value.trim();
    if (nameVal) primary.objectName = nameVal;

    const factor = UNIT_FACTOR[this.displayUnit];
    const px = (parseFloat(document.getElementById('posX').value) || 0) / factor;
    const py = (parseFloat(document.getElementById('posY').value) || 0) / factor;
    const pz = (parseFloat(document.getElementById('posZ').value) || 0) / factor;
    primary.group.position.set(px, py, pz);

    const rx = parseFloat(document.getElementById('rotX').value) || 0;
    const ry = parseFloat(document.getElementById('rotY').value) || 0;
    const rz = parseFloat(document.getElementById('rotZ').value) || 0;
    primary.group.rotation.set(rx * DEG2RAD, ry * DEG2RAD, rz * DEG2RAD);

    const sx = Math.max(0.1, parseFloat(document.getElementById('sclX').value) || 1);
    const sy = Math.max(0.1, parseFloat(document.getElementById('sclY').value) || 1);
    const sz = Math.max(0.1, parseFloat(document.getElementById('sclZ').value) || 1);
    primary.group.scale.set(sx, sy, sz);

    this.updateSelectionBox();
    this.renderHierarchy();
    this.syncInspectorFromSelected();
    if (commitUndo) {
      this.pushUndoState();
      this.triggerAutoSaveIfEnabled();
    }
  }

  applyMaterialChanges({ color, roughness, metalness, opacity, preset }, commitUndo = true) {
    const primary = this.getPrimarySelected();
    if (!primary) return;
    if (color && /^#[0-9a-fA-F]{6}$/.test(color)) primary.materialColor = color;
    if (typeof roughness === 'number') primary.roughness = roughness;
    if (typeof metalness === 'number') primary.metalness = metalness;
    if (typeof opacity === 'number') primary.opacity = opacity;
    if (preset) primary.materialPreset = preset;

    applyMaterialToModel(primary.group, {
      color: primary.materialColor,
      roughness: primary.roughness,
      metalness: primary.metalness,
      opacity: primary.opacity
    });
    this.syncInspectorFromSelected();
    this.renderHierarchy();
    if (commitUndo) {
      this.pushUndoState();
      this.triggerAutoSaveIfEnabled();
    }
  }

  // Room Planner & Templates
  syncRoomInputs() {
    const c = this.roomShell.config;
    document.getElementById('roomWidth').value = c.width;
    document.getElementById('roomLength').value = c.length;
    document.getElementById('roomHeight').value = c.height;
    document.getElementById('roomWallColor').value = c.wallColor;
    document.getElementById('roomFloorColor').value = c.floorColor;
    document.getElementById('btnToggleRoom').classList.toggle('active-tool', Boolean(c.enabled));
    document.getElementById('btnToggleRoom').textContent = c.enabled ? 'Room: On' : 'Enable Room';
  }

  applyRoomTemplate(key) {
    const tpl = ROOM_TEMPLATES[key];
    if (!tpl) return;
    this.clearAllObjects(false);
    this.roomShell.applyConfig({ ...tpl.room, enabled: true });
    this.syncRoomInputs();
    for (const obj of tpl.objects) {
      this.addObject(obj.objectType, obj, false);
    }
    this.pushUndoState();
    this.setStatus(`Applied template: ${tpl.label}`, 'success');
  }

  // GLB / GLTF Import & Export + Screenshot
  async handleGltfImport(file) {
    if (!file) return;
    const lower = file.name.toLowerCase();
    if (!lower.endsWith('.glb') && !lower.endsWith('.gltf')) {
      this.setStatus('Only .glb and .gltf files are supported.', 'error');
      return;
    }
    if (file.size > 3 * 1024 * 1024) {
      this.setStatus('File exceeds 3 MB limit.', 'error');
      return;
    }
    try {
      const arrayBuf = await file.arrayBuffer();
      if (lower.endsWith('.glb')) {
        const magic = new TextDecoder().decode(new Uint8Array(arrayBuf, 0, 4));
        if (magic !== 'glTF') throw new Error('Invalid GLB header magic bytes');
      }

      this.gltfLoader.parse(arrayBuf, '', (gltf) => {
        const root = gltf.scene || new THREE.Group();
        const box = new THREE.Box3().setFromObject(root);
        const size = new THREE.Vector3();
        box.getSize(size);
        const maxDim = Math.max(size.x, size.y, size.z, 0.001);
        const normScale = 1.0 / maxDim;
        root.scale.multiplyScalar(normScale);
        const centered = new THREE.Box3().setFromObject(root);
        root.position.y -= centered.min.y;

        const wrap = new THREE.Group();
        wrap.add(root);
        wrap.traverse((c) => {
          if (c.isMesh) {
            c.castShadow = true;
            c.receiveShadow = true;
            c.userData.tintable = true;
          }
        });
        this.addObject('CUSTOM_GLB', { objectName: file.name.replace(/\.(glb|gltf)$/i, ''), customGroup: wrap });
      }, (err) => {
        this.setStatus(`GLTF parse error: ${err?.message || err}`, 'error');
      });

      // Also persist validated upload to /api/assets
      const bytes = new Uint8Array(arrayBuf);
      let bin = '';
      for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
      const resAsset = await fetch('/api/assets', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          projectId: this.activeProjectId,
          assetName: file.name.replace(/\.(glb|gltf)$/i, ''),
          fileName: file.name,
          dataBase64: btoa(bin)
        })
      });
      if (resAsset.ok) {
        await this.loadCustomAssets();
      } else {
        const errData = await resAsset.json().catch(() => ({}));
        this.setStatus(errData.error || 'Asset upload failed validation.', 'error');
      }
    } catch (err) {
      this.setStatus(`Import failed: ${err.message}`, 'error');
    }
  }

  exportSceneGltf(binary) {
    const exportRoot = new THREE.Group();
    for (const o of this.objects) {
      if (!o.parentUid) exportRoot.add(o.group.clone());
    }
    this.gltfExporter.parse(exportRoot, (result) => {
      const blob = binary
        ? new Blob([result], { type: 'model/gltf-binary' })
        : new Blob([JSON.stringify(result, null, 2)], { type: 'model/gltf+json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `${this.activeSceneName.toLowerCase().replace(/\s+/g, '_')}.${binary ? 'glb' : 'gltf'}`;
      a.click();
      URL.revokeObjectURL(url);
      this.setStatus(`Exported ${binary ? 'GLB' : 'GLTF'} model.`, 'success');
    }, (err) => {
      this.setStatus(`Export error: ${err.message}`, 'error');
    }, { binary });
  }

  captureScreenshotPng(download = true) {
    this.renderer.render(this.scene, this.activeCamera);
    const dataUrl = this.canvas.toDataURL('image/png');
    if (download) {
      const a = document.createElement('a');
      a.href = dataUrl;
      a.download = `${this.activeSceneName.toLowerCase().replace(/\s+/g, '_')}.png`;
      a.click();
      this.setStatus('Exported PNG screenshot.', 'success');
    }
    return dataUrl;
  }

  // Servlet API Integration: Health, Catalog, Projects, Scenes, Versions, Assets
  async loadHealth() {
    try {
      const res = await fetch('/api/health');
      const data = await res.json();
      document.getElementById('statusBackend').textContent =
        `Backend: ${data.status.toUpperCase()} (${data.storageEngine} • ${data.savedProjects} proj • ${data.savedScenes} scenes)`;
    } catch {
      document.getElementById('statusBackend').textContent = 'Backend: Offline';
    }
  }

  async loadCatalog() {
    try {
      const q = encodeURIComponent(this.catalogSearchQuery);
      const cat = encodeURIComponent(this.activeCategory);
      const res = await fetch(`/api/objects?category=${cat}&q=${q}`);
      const data = await res.json();
      this.catalogItems = data.objects || [];
    } catch {
      this.catalogItems = Object.entries(OBJECT_DEFAULTS)
        .filter(([k]) => k !== 'GROUP')
        .map(([type, v]) => ({ type, name: v.name, category: v.category, defaultColor: v.color, compound: v.category !== 'Primitives' }));
    }
    this.renderCatalog();
  }

  renderCatalog() {
    const grid = document.getElementById('objectLibraryGrid');
    document.getElementById('catalogCountBadge').textContent = `${this.catalogItems.length} Models`;
    grid.replaceChildren();

    for (const item of this.catalogItems) {
      const card = document.createElement('button');
      card.type = 'button';
      card.className = 'lib-card';
      card.dataset.addType = item.type;
      card.onclick = () => this.addObject(item.type, { materialColor: item.defaultColor });

      const title = document.createElement('strong');
      title.textContent = item.name;
      const meta = document.createElement('span');
      meta.textContent = item.category || (item.compound ? 'Furniture' : 'Primitives');
      card.append(title, meta);
      grid.appendChild(card);
    }
  }

  async loadCustomAssets() {
    try {
      const res = await fetch(`/api/assets?projectId=${this.activeProjectId}`);
      const data = await res.json();
      this.customAssets = data.assets || [];
    } catch {
      this.customAssets = [];
    }
  }

  async openDashboard() {
    document.getElementById('dashboardDialog').showModal();
    await this.refreshDashboard();
  }

  async refreshDashboard() {
    const grid = document.getElementById('dashboardGrid');
    grid.replaceChildren();
    const q = encodeURIComponent(document.getElementById('dashSearch').value.trim());
    const sort = encodeURIComponent(document.getElementById('dashSort').value);
    const res = await fetch(`/api/projects?q=${q}&sort=${sort}`);
    const data = await res.json();

    for (const p of data.projects || []) {
      const card = document.createElement('div');
      card.className = 'project-card';

      if (p.thumbnailData && p.thumbnailData.startsWith('data:image/')) {
        const img = document.createElement('img');
        img.className = 'project-thumb';
        img.src = p.thumbnailData;
        img.alt = p.projectName;
        card.appendChild(img);
      } else {
        const ph = document.createElement('div');
        ph.className = 'project-thumb';
        ph.textContent = `${p.roomWidth}m × ${p.roomLength}m Room`;
        card.appendChild(ph);
      }

      const h3 = document.createElement('h3');
      h3.style.fontSize = '0.86rem';
      h3.textContent = p.projectName;
      const meta = document.createElement('p');
      meta.style.fontSize = '0.72rem';
      meta.style.color = 'var(--text-muted)';
      meta.textContent = `${new Date(p.updatedAt).toLocaleString()} • ${p.description || '3D Workspace'}`;
      card.append(h3, meta);

      const row = document.createElement('div');
      row.className = 'toolbar-group';
      const openBtn = document.createElement('button');
      openBtn.type = 'button';
      openBtn.className = 'btn-primary';
      openBtn.textContent = 'Open';
      openBtn.onclick = () => this.openProject(p);

      const dupBtn = document.createElement('button');
      dupBtn.type = 'button';
      dupBtn.textContent = 'Duplicate';
      dupBtn.onclick = async () => {
        await fetch(`/api/projects?action=duplicate&id=${p.id}`, { method: 'POST' });
        this.refreshDashboard();
        this.loadHealth();
      };

      const delBtn = document.createElement('button');
      delBtn.type = 'button';
      delBtn.className = 'btn-danger';
      delBtn.textContent = 'Delete';
      delBtn.onclick = async () => {
        await fetch(`/api/projects?id=${p.id}`, { method: 'DELETE' });
        this.refreshDashboard();
        this.loadHealth();
      };

      row.append(openBtn, dupBtn, delBtn);
      card.appendChild(row);
      grid.appendChild(card);
    }
  }

  async openProject(p) {
    this.activeProjectId = p.id;
    this.activeProjectName = p.projectName;
    this.roomShell.applyConfig({
      width: p.roomWidth,
      length: p.roomLength,
      height: p.roomHeight,
      wallColor: p.wallColor,
      floorColor: p.floorColor
    });
    this.syncRoomInputs();
    document.getElementById('activeProjectLabel').textContent = `${p.projectName} • ${this.activeSceneName}`;
    document.getElementById('dashboardDialog').close();

    const scenesRes = await fetch(`/api/scenes?projectId=${p.id}`);
    const scenesData = await scenesRes.json();
    if (scenesData.scenes?.length) {
      await this.executeLoadScene(scenesData.scenes[0].id);
    } else {
      this.clearAllObjects(false);
      this.activeSceneId = null;
      this.activeSceneName = 'Untitled Scene';
      document.getElementById('activeProjectLabel').textContent = `${p.projectName} • Untitled Scene`;
    }
  }

  openSaveDialog() {
    if (!this.objects.length) {
      this.setStatus('Add at least one 3D object before saving.', 'error');
      return;
    }
    document.getElementById('saveSceneName').value = this.activeSceneName === 'Untitled Scene' ? '' : this.activeSceneName;
    document.getElementById('saveSceneDesc').value = this.activeSceneDesc || '';
    document.getElementById('btnUpdateExistingScene').style.display = this.activeSceneId ? 'inline-flex' : 'none';
    document.getElementById('saveSceneDialog').showModal();
  }

  buildScenePayload(sceneName, description) {
    return {
      projectId: this.activeProjectId,
      sceneName,
      description,
      platform: 'Web-AR',
      roomConfigJson: JSON.stringify(this.roomShell.config),
      objects: this.objects.map((o) => ({
        objectType: o.objectType,
        objectName: o.objectName,
        posX: Number(o.group.position.x.toFixed(3)),
        posY: Number(o.group.position.y.toFixed(3)),
        posZ: Number(o.group.position.z.toFixed(3)),
        rotX: Number((o.group.rotation.x * RAD2DEG).toFixed(1)),
        rotY: Number((o.group.rotation.y * RAD2DEG).toFixed(1)),
        rotZ: Number((o.group.rotation.z * RAD2DEG).toFixed(1)),
        scaleX: Number(o.group.scale.x.toFixed(3)),
        scaleY: Number(o.group.scale.y.toFixed(3)),
        scaleZ: Number(o.group.scale.z.toFixed(3)),
        materialColor: o.materialColor,
        roughness: o.roughness,
        metalness: o.metalness,
        opacity: o.opacity,
        materialPreset: o.materialPreset,
        parentUid: o.parentUid,
        assetId: o.assetId
      }))
    };
  }

  async persistScene(isUpdate) {
    const sceneName = document.getElementById('saveSceneName').value.trim();
    const description = document.getElementById('saveSceneDesc').value.trim();
    if (!sceneName) {
      this.setStatus('Scene name is required.', 'error');
      return;
    }
    const payload = this.buildScenePayload(sceneName, description);
    const url = isUpdate && this.activeSceneId ? `/api/scenes?id=${this.activeSceneId}` : '/api/scenes';
    const method = isUpdate && this.activeSceneId ? 'PUT' : 'POST';

    const res = await fetch(url, {
      method,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    });
    const data = await res.json();
    if (!res.ok) {
      this.setStatus(data.error || 'Failed to save scene', 'error');
      return;
    }
    this.activeSceneId = data.id;
    this.activeSceneName = data.sceneName;
    this.activeSceneDesc = data.description || '';
    document.getElementById('activeProjectLabel').textContent = `${this.activeProjectName} • ${this.activeSceneName} (#${this.activeSceneId})`;
    document.getElementById('saveSceneDialog').close();

    // Update project thumbnail in background
    try {
      const thumb = this.captureScreenshotPng(false);
      await fetch(`/api/projects?id=${this.activeProjectId}`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          projectName: this.activeProjectName,
          roomWidth: this.roomShell.config.width,
          roomLength: this.roomShell.config.length,
          roomHeight: this.roomShell.config.height,
          wallColor: this.roomShell.config.wallColor,
          floorColor: this.roomShell.config.floorColor,
          thumbnailData: thumb.slice(0, 500_000)
        })
      });
    } catch {}

    this.setStatus(`${isUpdate ? 'Updated' : 'Saved'} "${data.sceneName}" (${data.objectCount} objects).`, 'success');
    this.loadHealth();
  }

  triggerAutoSaveIfEnabled() {
    if (!this.autoSaveEnabled || !this.activeSceneId) return;
    clearTimeout(this.autoSaveTimer);
    this.autoSaveTimer = setTimeout(() => {
      const payload = this.buildScenePayload(this.activeSceneName, this.activeSceneDesc);
      fetch(`/api/scenes?id=${this.activeSceneId}`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      }).then((r) => {
        if (r.ok) this.setStatus(`Auto-saved "${this.activeSceneName}".`, 'info');
      }).catch(() => {});
    }, 900);
  }

  async openLoadDialog() {
    const listEl = document.getElementById('savedScenesList');
    listEl.replaceChildren();
    document.getElementById('loadSceneDialog').showModal();

    const res = await fetch('/api/scenes');
    const data = await res.json();
    const scenes = data.scenes || [];
    if (!scenes.length) {
      const empty = document.createElement('div');
      empty.className = 'empty-inspector';
      empty.textContent = 'No saved scenes yet.';
      listEl.appendChild(empty);
      return;
    }

    for (const s of scenes) {
      const row = document.createElement('div');
      row.className = 'saved-scene-row';
      const info = document.createElement('div');
      const h3 = document.createElement('h3');
      h3.textContent = `#${s.id} • ${s.sceneName}`;
      const p = document.createElement('p');
      p.textContent = `${s.objectCount} object(s) • ${new Date(s.updatedAt || s.timestamp).toLocaleString()}`;
      info.append(h3, p);

      const actions = document.createElement('div');
      actions.className = 'toolbar-group';
      const loadBtn = document.createElement('button');
      loadBtn.type = 'button';
      loadBtn.className = 'btn-primary';
      loadBtn.textContent = 'Load';
      loadBtn.onclick = () => this.requestLoadScene(s.id);

      const delBtn = document.createElement('button');
      delBtn.type = 'button';
      delBtn.className = 'btn-danger';
      delBtn.textContent = 'Delete';
      delBtn.onclick = () => this.deleteSavedScene(s.id);

      actions.append(loadBtn, delBtn);
      row.append(info, actions);
      listEl.appendChild(row);
    }
  }

  requestLoadScene(sceneId) {
    if (this.objects.length > 0) {
      this.pendingLoadSceneId = sceneId;
      document.getElementById('confirmReplaceDialog').showModal();
    } else {
      this.executeLoadScene(sceneId);
    }
  }

  async executeLoadScene(sceneId) {
    const res = await fetch(`/api/scenes?id=${sceneId}`);
    const scene = await res.json();
    if (!res.ok) {
      this.setStatus(scene.error || 'Scene load failed', 'error');
      return;
    }
    this.clearAllObjects(false);
    this.activeSceneId = scene.id;
    this.activeSceneName = scene.sceneName;
    this.activeSceneDesc = scene.description || '';
    document.getElementById('activeProjectLabel').textContent = `${this.activeProjectName} • ${this.activeSceneName} (#${this.activeSceneId})`;

    if (scene.roomConfigJson && scene.roomConfigJson !== '{}') {
      try {
        this.roomShell.applyConfig(JSON.parse(scene.roomConfigJson));
        this.syncRoomInputs();
      } catch {}
    }

    for (const obj of scene.objects || []) {
      this.addObject(obj.objectType, obj, false);
    }
    this.pushUndoState();
    const dlg = document.getElementById('loadSceneDialog');
    if (dlg.open) dlg.close();
    this.setStatus(`Loaded "${scene.sceneName}" (${scene.objectCount} objects).`, 'success');
  }

  async deleteSavedScene(sceneId) {
    const res = await fetch(`/api/scenes?id=${sceneId}`, { method: 'DELETE' });
    if (!res.ok) return;
    if (this.activeSceneId === sceneId) {
      this.activeSceneId = null;
      this.activeSceneName = 'Untitled Scene';
      document.getElementById('activeProjectLabel').textContent = `${this.activeProjectName} • Untitled Scene`;
    }
    this.setStatus(`Deleted scene #${sceneId}.`, 'info');
    await Promise.all([this.openLoadDialog(), this.loadHealth()]);
  }

  async openVersionDialog() {
    document.getElementById('versionDialog').showModal();
    const list = document.getElementById('versionList');
    list.replaceChildren();
    const res = await fetch(`/api/versions?projectId=${this.activeProjectId}`);
    const data = await res.json();
    for (const v of data.versions || []) {
      const row = document.createElement('div');
      row.className = 'saved-scene-row';
      const info = document.createElement('div');
      const h3 = document.createElement('h3');
      h3.textContent = `v${v.versionNumber} • ${v.label}`;
      const p = document.createElement('p');
      p.textContent = new Date(v.createdAt).toLocaleString();
      info.append(h3, p);

      const restoreBtn = document.createElement('button');
      restoreBtn.type = 'button';
      restoreBtn.className = 'btn-primary';
      restoreBtn.textContent = 'Restore';
      restoreBtn.onclick = () => {
        this.restoreSnapshot(v.snapshotJson);
        document.getElementById('versionDialog').close();
        this.setStatus(`Restored version v${v.versionNumber}.`, 'success');
      };
      row.append(info, restoreBtn);
      list.appendChild(row);
    }
  }

  runAssistant() {
    const out = document.getElementById('assistantOutput');
    out.replaceChildren();
    const tips = generateDesignRecommendations({
      objects: this.objects,
      roomConfig: this.roomShell.config
    });
    for (const t of tips) {
      const card = document.createElement('div');
      card.className = 'tip-card';
      const title = document.createElement('strong');
      title.textContent = t.title;
      const body = document.createElement('span');
      body.textContent = t.detail;
      card.append(title, body);
      if (t.suggestType) {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'btn-emerald';
        btn.textContent = `+ Add ${t.suggestType}`;
        btn.onclick = () => {
          this.addObject(t.suggestType);
          this.runAssistant();
        };
        card.appendChild(btn);
      }
      out.appendChild(card);
    }
  }

  setStatus(message, kind = 'info') {
    const el = document.getElementById('statusMessage');
    el.textContent = message;
    el.className = `status-msg ${kind}`;
  }

  updateRenderHud() {
    document.getElementById('renderInfo').textContent =
      `Objects: ${this.objects.length} | Draw Calls: ${this.renderer.info.render.calls} | Tris: ${this.renderer.info.render.triangles}`;
  }

  bindUI() {
    // Catalog filtering & search
    document.querySelectorAll('[data-cat]').forEach((btn) => {
      btn.onclick = () => {
        this.activeCategory = btn.dataset.cat;
        document.querySelectorAll('[data-cat]').forEach((b) => b.classList.toggle('active-tool', b === btn));
        this.loadCatalog();
      };
    });
    document.getElementById('catalogSearch').addEventListener('input', (e) => {
      this.catalogSearchQuery = e.target.value;
      this.loadCatalog();
    });

    // Right inspector tabs
    document.querySelectorAll('[data-insp-tab]').forEach((btn) => {
      btn.onclick = () => {
        const target = btn.dataset.inspTab;
        document.querySelectorAll('[data-insp-tab]').forEach((b) => b.classList.toggle('active-tool', b === btn));
        document.getElementById('paneObject').classList.toggle('active', target === 'object');
        document.getElementById('paneRoom').classList.toggle('active', target === 'room');
        document.getElementById('paneTools').classList.toggle('active', target === 'tools');
      };
    });

    // Top toolbar
    document.getElementById('btnDashboard').onclick = () => this.openDashboard();
    document.getElementById('dashSearch').addEventListener('input', () => this.refreshDashboard());
    document.getElementById('dashSort').addEventListener('change', () => this.refreshDashboard());
    document.getElementById('btnNewProjectDash').onclick = () => document.getElementById('newProjectDialog').showModal();
    document.getElementById('btnConfirmNewProject').onclick = async () => {
      const name = document.getElementById('newProjName').value.trim();
      const desc = document.getElementById('newProjDesc').value.trim();
      if (!name) return;
      const res = await fetch('/api/projects', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ projectName: name, description: desc })
      });
      const proj = await res.json();
      if (res.ok) {
        document.getElementById('newProjectDialog').close();
        document.getElementById('newProjName').value = '';
        await this.openProject(proj);
        this.loadHealth();
      }
    };

    document.getElementById('btnNewScene').onclick = () => {
      this.clearAllObjects(true);
      this.activeSceneId = null;
      this.activeSceneName = 'Untitled Scene';
      document.getElementById('activeProjectLabel').textContent = `${this.activeProjectName} • Untitled Scene`;
      this.setStatus('Started new empty scene.', 'info');
    };
    document.getElementById('btnUndo').onclick = () => this.undo();
    document.getElementById('btnRedo').onclick = () => this.redo();
    document.getElementById('btnModeTranslate').onclick = () => this.setTransformMode('translate');
    document.getElementById('btnModeRotate').onclick = () => this.setTransformMode('rotate');
    document.getElementById('btnModeScale').onclick = () => this.setTransformMode('scale');
    document.getElementById('btnFocusObj').onclick = () => this.focusSelectedObject();

    document.getElementById('btnSnapToggle').onclick = (e) => {
      this.snapEnabled = !this.snapEnabled;
      e.target.classList.toggle('active-tool', this.snapEnabled);
      this.transformControls.setTranslationSnap(this.snapEnabled ? 0.25 : null);
      this.transformControls.setRotationSnap(this.snapEnabled ? THREE.MathUtils.degToRad(15) : null);
      this.setStatus(`Grid Snap: ${this.snapEnabled ? '0.25m / 15°' : 'Off'}`, 'info');
    };
    document.getElementById('btnMeasureToggle').onclick = (e) => {
      this.measureEnabled = !this.measureEnabled;
      this.measurePoints = [];
      e.target.classList.toggle('active-tool', this.measureEnabled);
      document.getElementById('measureReadout').textContent = this.measureEnabled
        ? 'Measure: Click 1st point in 3D'
        : 'Measure: Off';
    };
    document.getElementById('unitSelect').onchange = (e) => {
      this.displayUnit = e.target.value;
      this.syncInspectorFromSelected();
    };
    document.getElementById('cameraPresetSelect').onchange = (e) => this.switchCameraPreset(e.target.value);

    // Import / Export
    document.getElementById('btnImportGltf').onclick = () => document.getElementById('gltfFileInput').click();
    document.getElementById('gltfFileInput').onchange = (e) => {
      this.handleGltfImport(e.target.files?.[0]);
      e.target.value = '';
    };
    document.getElementById('btnExportGlb').onclick = () => this.exportSceneGltf(true);
    document.getElementById('btnExportGltf').onclick = () => this.exportSceneGltf(false);
    document.getElementById('btnScreenshotPng').onclick = () => this.captureScreenshotPng(true);

    document.getElementById('btnSaveScene').onclick = () => this.openSaveDialog();
    document.getElementById('btnLoadScene').onclick = () => this.openLoadDialog();
    document.getElementById('btnJsonIo').onclick = () => {
      document.getElementById('jsonTextarea').value = JSON.stringify(
        this.buildScenePayload(this.activeSceneName, this.activeSceneDesc), null, 2
      );
      document.getElementById('jsonDialog').showModal();
    };
    document.getElementById('btnImportJson').onclick = () => {
      try {
        const parsed = JSON.parse(document.getElementById('jsonTextarea').value);
        if (!Array.isArray(parsed.objects)) throw new Error('Missing objects array');
        this.activeSceneName = parsed.sceneName || 'Imported Scene';
        const room = parsed.room || (parsed.roomConfigJson ? JSON.parse(parsed.roomConfigJson) : null);
        this.restoreSnapshot({ objects: parsed.objects, room });
        this.pushUndoState();
        document.getElementById('jsonDialog').close();
        this.setStatus(`Imported ${parsed.objects.length} object(s) from JSON.`, 'success');
      } catch (err) {
        this.setStatus(`JSON import failed: ${err.message}`, 'error');
      }
    };
    document.getElementById('btnDownloadJson').onclick = () => {
      const blob = new Blob([document.getElementById('jsonTextarea').value], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `${this.activeSceneName.toLowerCase().replace(/\s+/g, '_')}.json`;
      a.click();
      URL.revokeObjectURL(url);
    };

    // Environment & Lighting toggles
    document.getElementById('btnToggleGrid').onclick = (e) => {
      this.gridHelper.visible = !this.gridHelper.visible;
      e.target.classList.toggle('active-tool', this.gridHelper.visible);
    };
    document.getElementById('btnToggleAxes').onclick = (e) => {
      this.axesHelper.visible = !this.axesHelper.visible;
      e.target.classList.toggle('active-tool', this.axesHelper.visible);
    };
    document.getElementById('btnToggleShadows').onclick = (e) => {
      this.renderer.shadowMap.enabled = !this.renderer.shadowMap.enabled;
      this.dirLight.castShadow = this.renderer.shadowMap.enabled;
      e.target.classList.toggle('active-tool', this.renderer.shadowMap.enabled);
    };
    document.getElementById('btnTogglePointLight').onclick = (e) => {
      this.pointLight.visible = !this.pointLight.visible;
      e.target.classList.toggle('active-tool', this.pointLight.visible);
    };
    document.getElementById('envBgColor').oninput = (e) => {
      this.stage.style.background = e.target.value;
    };
    document.getElementById('envAmbient').oninput = (e) => { this.hemiLight.intensity = parseFloat(e.target.value); };
    document.getElementById('envDir').oninput = (e) => { this.dirLight.intensity = parseFloat(e.target.value); };

    // Grouping & Alignment
    document.getElementById('btnGroupSelected').onclick = () => this.groupSelected();
    document.getElementById('btnUngroupSelected').onclick = () => this.ungroupSelected();
    document.getElementById('btnAlignFloor').onclick = () => this.alignSelected('floor');
    document.getElementById('btnAlignCenter').onclick = () => this.alignSelected('centerX');

    // Inspector inputs & PBR
    document.getElementById('inspName').addEventListener('change', () => this.applyInspectorToSelected(true));
    ['posX', 'posY', 'posZ', 'rotX', 'rotY', 'rotZ', 'sclX', 'sclY', 'sclZ'].forEach((id) => {
      const el = document.getElementById(id);
      el.addEventListener('input', () => this.applyInspectorToSelected(false));
      el.addEventListener('change', () => this.applyInspectorToSelected(true));
    });
    document.getElementById('inspPreset').onchange = (e) => {
      const p = MATERIAL_PRESETS[e.target.value];
      if (!p) return;
      this.applyMaterialChanges({
        color: p.color || this.getPrimarySelected()?.materialColor,
        roughness: p.roughness,
        metalness: p.metalness,
        opacity: p.opacity,
        preset: e.target.value
      }, true);
    };
    document.getElementById('inspColor').oninput = (e) => this.applyMaterialChanges({ color: e.target.value, preset: 'custom' }, false);
    document.getElementById('inspColor').onchange = (e) => this.applyMaterialChanges({ color: e.target.value, preset: 'custom' }, true);
    document.getElementById('inspColorHex').onchange = (e) => this.applyMaterialChanges({ color: e.target.value, preset: 'custom' }, true);
    document.getElementById('inspRoughness').oninput = (e) => this.applyMaterialChanges({ roughness: parseFloat(e.target.value), preset: 'custom' }, false);
    document.getElementById('inspMetalness').oninput = (e) => this.applyMaterialChanges({ metalness: parseFloat(e.target.value), preset: 'custom' }, false);
    document.getElementById('inspOpacity').oninput = (e) => this.applyMaterialChanges({ opacity: parseFloat(e.target.value), preset: 'custom' }, false);

    document.getElementById('btnDuplicateObj').onclick = () => this.duplicateSelected();
    document.getElementById('btnResetTransform').onclick = () => this.resetSelectedTransform();
    document.getElementById('btnDeleteObj').onclick = () => this.deleteSelected();
    document.getElementById('btnClearScene').onclick = () => { this.clearAllObjects(true); this.setStatus('Scene cleared.', 'info'); };

    // Room Planner
    document.getElementById('btnToggleRoom').onclick = () => {
      this.roomShell.applyConfig({ enabled: !this.roomShell.config.enabled });
      this.syncRoomInputs();
    };
    ['roomWidth', 'roomLength', 'roomHeight', 'roomWallColor', 'roomFloorColor'].forEach((id) => {
      document.getElementById(id).addEventListener('input', () => {
        this.roomShell.applyConfig({
          enabled: true,
          width: parseFloat(document.getElementById('roomWidth').value) || 6,
          length: parseFloat(document.getElementById('roomLength').value) || 5,
          height: parseFloat(document.getElementById('roomHeight').value) || 3,
          wallColor: document.getElementById('roomWallColor').value,
          floorColor: document.getElementById('roomFloorColor').value
        });
        this.syncRoomInputs();
      });
    });
    document.getElementById('btnApplyTemplate').onclick = () => this.applyRoomTemplate(document.getElementById('templateSelect').value);
    document.getElementById('btnAddDoor').onclick = () => this.addObject('DOOR', { posX: 0, posY: 0, posZ: -this.roomShell.config.length / 2 + 0.08 });
    document.getElementById('btnAddWindow').onclick = () => this.addObject('WINDOW', { posX: 0, posY: 0.4, posZ: -this.roomShell.config.length / 2 + 0.08, opacity: 0.4, materialPreset: 'glass' });

    // Productivity & AI
    document.getElementById('btnAutoSaveToggle').onclick = (e) => {
      this.autoSaveEnabled = !this.autoSaveEnabled;
      e.target.classList.toggle('active-tool', this.autoSaveEnabled);
      e.target.textContent = `Auto-Save: ${this.autoSaveEnabled ? 'On' : 'Off'}`;
    };
    document.getElementById('btnVersions').onclick = () => this.openVersionDialog();
    document.getElementById('btnSaveVersion').onclick = async () => {
      const label = document.getElementById('versionLabelInput').value.trim() || 'Manual Snapshot';
      await fetch('/api/versions', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          projectId: this.activeProjectId,
          label,
          snapshotJson: JSON.stringify(this.captureSnapshot())
        })
      });
      document.getElementById('versionLabelInput').value = '';
      this.openVersionDialog();
      this.setStatus(`Saved version snapshot "${label}".`, 'success');
    };
    document.getElementById('btnRunAssistant').onclick = () => this.runAssistant();

    // Save/Load Modals
    document.getElementById('btnSaveAsNew').onclick = () => this.persistScene(false);
    document.getElementById('btnUpdateExistingScene').onclick = () => this.persistScene(true);
    const replaceDialog = document.getElementById('confirmReplaceDialog');
    replaceDialog.addEventListener('close', () => {
      const val = replaceDialog.returnValue;
      replaceDialog.returnValue = '';
      if (val === 'confirm' && this.pendingLoadSceneId !== null) this.executeLoadScene(this.pendingLoadSceneId);
      this.pendingLoadSceneId = null;
    });

    // WebXR AR Controls
    document.getElementById('btnEnterAr').onclick = async () => {
      const overlay = document.getElementById('arOverlayBar');
      this.gridHelper.visible = false;
      this.axesHelper.visible = false;
      const started = await this.arController.enterAR(overlay);
      if (started) {
        overlay.classList.add('visible');
      } else {
        this.gridHelper.visible = document.getElementById('btnToggleGrid').classList.contains('active-tool');
        this.axesHelper.visible = document.getElementById('btnToggleAxes').classList.contains('active-tool');
      }
    };
    document.getElementById('btnExitAr').onclick = () => this.arController.exitAR();
    document.getElementById('btnArRotate').onclick = () => {
      const sel = this.getPrimarySelected();
      if (sel) { sel.group.rotation.y += 15 * DEG2RAD; }
    };
    document.getElementById('btnArScaleUp').onclick = () => {
      const sel = this.getPrimarySelected();
      if (sel) { sel.group.scale.multiplyScalar(1.1); }
    };
    document.getElementById('btnArScaleDown').onclick = () => {
      const sel = this.getPrimarySelected();
      if (sel) { sel.group.scale.multiplyScalar(0.9); }
    };

    document.querySelectorAll('dialog').forEach((d) => {
      d.addEventListener('close', () => { d.returnValue = ''; });
    });

    // Mobile Tabs
    const leftSide = document.getElementById('leftSidebar');
    const rightSide = document.getElementById('rightSidebar');
    document.querySelectorAll('[data-mobile-view]').forEach((btn) => {
      btn.onclick = () => {
        const v = btn.dataset.mobileView;
        leftSide.classList.toggle('mobile-open', v === 'library');
        rightSide.classList.toggle('mobile-open', v === 'inspector');
        document.querySelectorAll('[data-mobile-view]').forEach((b) => b.classList.toggle('active-tool', b === btn));
      };
    });

    // Authentication Modal Bindings
    const authDlg = document.getElementById('authDialog');
    const authErr = document.getElementById('authErrorMsg');
    const setAuthMode = (mode) => {
      this.authMode = mode;
      document.getElementById('authTabLogin').classList.toggle('active-tool', mode === 'login');
      document.getElementById('authTabRegister').classList.toggle('active-tool', mode === 'register');
      document.getElementById('authDisplayRow').style.display = mode === 'register' ? 'block' : 'none';
      document.getElementById('btnAuthSubmit').textContent = mode === 'register' ? 'Create Account' : 'Sign In';
      document.getElementById('authDialogTitle').textContent = mode === 'register' ? 'Create AR Studio Account' : 'Sign In to AR Studio';
      authErr.textContent = '';
    };
    document.getElementById('authTabLogin').onclick = () => setAuthMode('login');
    document.getElementById('authTabRegister').onclick = () => setAuthMode('register');
    document.getElementById('btnAuthAccount').onclick = () => {
      authErr.textContent = '';
      document.getElementById('btnLogout').style.display = this.currentUser ? 'inline-flex' : 'none';
      authDlg.showModal();
    };
    document.getElementById('btnDemoLogin').onclick = async () => {
      document.getElementById('authUsername').value = 'arstudio-team';
      document.getElementById('authPassword').value = 'Demo@1234';
      setAuthMode('login');
      await this.submitAuth('login', 'arstudio-team', 'Demo@1234', '');
    };
    document.getElementById('btnLogout').onclick = async () => {
      await fetch('/api/auth?action=logout', { method: 'POST', credentials: 'same-origin' });
      this.currentUser = null;
      this.activeProjectId = null;
      this.activeSceneId = null;
      this.activeProjectName = 'No Active Project';
      document.getElementById('activeProjectLabel').textContent = 'Sign In Required';
      this.updateAuthUI();
      authDlg.close();
      this.setStatus('Signed out.', 'info');
    };
    document.getElementById('authForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      await this.submitAuth(
        this.authMode,
        document.getElementById('authUsername').value.trim(),
        document.getElementById('authPassword').value,
        document.getElementById('authDisplayName').value.trim()
      );
    });
  }

  async syncActiveProjectAndAssets() {
    const projRes = await fetch('/api/projects', { credentials: 'same-origin' });
    if (projRes.ok) {
      const projData = await projRes.json();
      if (projData.projects?.length) {
        const ownsCurrent = projData.projects.some((p) => p.id === this.activeProjectId);
        const chosen = ownsCurrent
          ? projData.projects.find((p) => p.id === this.activeProjectId)
          : projData.projects[0];
        this.activeProjectId = chosen.id;
        this.activeProjectName = chosen.projectName;
        this.activeSceneId = null;
        document.getElementById('activeProjectLabel').textContent = `${this.activeProjectName} • ${this.activeSceneName}`;
        await this.loadCustomAssets();
      }
    }
  }

  async checkAuthSession() {
    try {
      const res = await fetch('/api/auth?passive=1', { credentials: 'same-origin' });
      const data = await res.json();
      if (data.authenticated && data.user) {
        this.currentUser = data.user;
        this.updateAuthUI();
        await this.syncActiveProjectAndAssets();
      } else {
        this.currentUser = null;
        this.updateAuthUI();
        document.getElementById('authDialog').showModal();
      }
    } catch {
      this.currentUser = null;
      this.updateAuthUI();
    }
  }

  async submitAuth(action, username, password, displayName) {
    const authErr = document.getElementById('authErrorMsg');
    authErr.textContent = '';
    try {
      const res = await fetch(`/api/auth?action=${action}`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password, displayName })
      });
      const data = await res.json();
      if (!res.ok) {
        authErr.textContent = data.error || 'Authentication failed';
        return false;
      }
      this.currentUser = data.user;
      this.updateAuthUI();
      const dlg = document.getElementById('authDialog');
      if (dlg.open) dlg.close();
      await this.syncActiveProjectAndAssets();
      this.setStatus(`Signed in as ${this.currentUser.displayName}`, 'success');
      return true;
    } catch (err) {
      authErr.textContent = err.message || 'Network error';
      return false;
    }
  }

  updateAuthUI() {
    const btn = document.getElementById('btnAuthAccount');
    const logoutBtn = document.getElementById('btnLogout');
    if (this.currentUser) {
      btn.textContent = `@${this.currentUser.username}`;
      btn.classList.add('active-tool');
      logoutBtn.style.display = 'inline-flex';
    } else {
      btn.textContent = 'Sign In';
      btn.classList.remove('active-tool');
      logoutBtn.style.display = 'none';
    }
  }

  bindKeyboard() {
    window.addEventListener('keydown', (e) => {
      if (e.target && e.target.matches('input, textarea, select')) return;
      if (document.querySelector('dialog[open]')) return;

      const key = e.key.toLowerCase();
      if (e.ctrlKey || e.metaKey) {
        if ((key === 'z' && e.shiftKey) || key === 'y') {
          e.preventDefault();
          this.redo();
        } else if (key === 'z') {
          e.preventDefault();
          this.undo();
        } else if (key === 'd') {
          e.preventDefault();
          this.duplicateSelected();
        } else if (key === 's') {
          e.preventDefault();
          this.openSaveDialog();
        }
        return;
      }

      if (e.key === 'Delete') {
        e.preventDefault();
        this.deleteSelected();
      } else if (key === 'w') this.setTransformMode('translate');
      else if (key === 'e') this.setTransformMode('rotate');
      else if (key === 'r') this.setTransformMode('scale');
      else if (key === 'f') this.focusSelectedObject();
    });
  }
}

window.addEventListener('DOMContentLoaded', () => {
  window.arStudio = new ARStudioEditor();
});
