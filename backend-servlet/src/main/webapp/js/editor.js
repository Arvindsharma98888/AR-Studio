import * as THREE from 'three';
import { OrbitControls } from '/vendor/three/OrbitControls.js';
import { TransformControls } from '/vendor/three/TransformControls.js';
import { buildObjectMesh, applyColorToModel, OBJECT_DEFAULTS } from './models.js';
import { WebXRARController } from './ar.js';

const DEG2RAD = Math.PI / 180;
const RAD2DEG = 180 / Math.PI;

class ARStudioEditor {
  constructor() {
    this.objects = []; // { uid, objectType, objectName, materialColor, group }
    this.nextUid = 1;
    this.selectedUid = null;
    this.activeCategory = 'all';

    this.activeSceneId = null;
    this.activeSceneName = 'Untitled Scene';
    this.activeSceneDesc = '';

    this.undoStack = [];
    this.redoStack = [];
    this.maxHistory = 40;

    this.catalogItems = [];
    this.pendingLoadSceneId = null;

    this.initThree();
    this.initAR();
    this.bindUI();
    this.bindKeyboard();
    this.loadHealth();
    this.loadCatalog();
    this.pushUndoState();
  }

  initThree() {
    this.canvas = document.getElementById('viewportCanvas');
    this.stage = document.getElementById('viewportStage');

    this.scene = new THREE.Scene();
    this.scene.background = null;

    const width = Math.max(320, this.stage.clientWidth);
    const height = Math.max(240, this.stage.clientHeight);

    this.camera = new THREE.PerspectiveCamera(48, width / height, 0.05, 100);
    this.camera.position.set(2.4, 1.9, 2.8);

    this.renderer = new THREE.WebGLRenderer({ canvas: this.canvas, antialias: true, alpha: true, preserveDrawingBuffer: true });
    this.renderer.setSize(width, height, false);
    this.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    this.renderer.shadowMap.enabled = true;
    this.renderer.shadowMap.type = THREE.PCFSoftShadowMap;

    // Studio Lighting + Shadows
    const hemi = new THREE.HemisphereLight(0xe2e8f0, 0x1e293b, 0.8);
    this.scene.add(hemi);

    const dirLight = new THREE.DirectionalLight(0xffffff, 1.15);
    dirLight.position.set(3.5, 6.0, 4.0);
    dirLight.castShadow = true;
    dirLight.shadow.mapSize.set(1024, 1024);
    dirLight.shadow.camera.near = 0.5;
    dirLight.shadow.camera.far = 20;
    const d = 4;
    dirLight.shadow.camera.left = -d;
    dirLight.shadow.camera.right = d;
    dirLight.shadow.camera.top = d;
    dirLight.shadow.camera.bottom = -d;
    this.scene.add(dirLight);

    // Shadow catcher floor + Grid + XYZ Axes
    const floorMat = new THREE.ShadowMaterial({ opacity: 0.35 });
    const floorMesh = new THREE.Mesh(new THREE.PlaneGeometry(20, 20), floorMat);
    floorMesh.rotation.x = -Math.PI / 2;
    floorMesh.receiveShadow = true;
    floorMesh.name = '__groundPlane';
    this.scene.add(floorMesh);

    this.gridHelper = new THREE.GridHelper(10, 20, 0x22d3ee, 0x243247);
    this.scene.add(this.gridHelper);

    this.axesHelper = new THREE.AxesHelper(1.2);
    this.axesHelper.position.y = 0.002;
    this.scene.add(this.axesHelper);

    // OrbitControls
    this.orbitControls = new OrbitControls(this.camera, this.canvas);
    this.orbitControls.enableDamping = true;
    this.orbitControls.dampingFactor = 0.07;
    this.orbitControls.maxPolarAngle = Math.PI / 2 - 0.02;
    this.orbitControls.minDistance = 0.6;
    this.orbitControls.maxDistance = 18;

    // TransformControls (Three.js r169+ uses getHelper())
    this.transformControls = new TransformControls(this.camera, this.canvas);
    this.transformControls.setMode('translate');
    this.transformGizmoHelper = this.transformControls.getHelper();
    this.scene.add(this.transformGizmoHelper);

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

    // Selection Bounding Box Outline
    this.selectionBox = new THREE.BoxHelper(new THREE.Object3D(), 0x22d3ee);
    this.selectionBox.visible = false;
    this.scene.add(this.selectionBox);

    // Raycaster for viewport click-selection
    this.raycaster = new THREE.Raycaster();
    this.pointerDownPos = { x: 0, y: 0 };
    this.canvas.addEventListener('pointerdown', (e) => {
      this.pointerDownPos = { x: e.clientX, y: e.clientY };
    });
    this.canvas.addEventListener('pointerup', (e) => this.handleCanvasClick(e));

    // Responsive canvas sizing via ResizeObserver
    new ResizeObserver(() => this.resizeRenderer()).observe(this.stage);

    this.renderer.setAnimationLoop((time, frame) => {
      this.orbitControls.update();
      if (this.arController) {
        this.arController.updateFrame(frame);
      }
      this.renderer.render(this.scene, this.camera);
      this.updateRenderHud();
    });
  }

  initAR() {
    const arOverlay = document.getElementById('arOverlayBar');
    this.arController = new WebXRARController({
      renderer: this.renderer,
      scene: this.scene,
      camera: this.camera,
      onStatus: (msg, kind) => this.setStatus(msg, kind),
      onPlaceAtMatrix: (matrix) => {
        const type = this.getSelectedObject()?.objectType || 'CUBE';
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
        this.gridHelper.visible = true;
        this.axesHelper.visible = true;
        this.setStatus('Exited WebXR AR session.', 'info');
      },
      onUnavailable: (check) => {
        const reasonEl = document.getElementById('arUnavailableReason');
        const deviceEl = document.getElementById('arCameraStatus');
        reasonEl.textContent = check.reason;
        deviceEl.textContent = check.hasCameraDevice
          ? 'Camera hardware detected, but browser lacks WebXR spatial hit-test support.'
          : 'No video input camera detected or browser blocked device enumeration.';
        document.getElementById('arUnavailableDialog').showModal();
      }
    });
  }

  resizeRenderer() {
    const w = Math.max(240, this.stage.clientWidth);
    const h = Math.max(240, this.stage.clientHeight);
    this.camera.aspect = w / h;
    this.camera.updateProjectionMatrix();
    this.renderer.setSize(w, h, false);
  }

  handleCanvasClick(e) {
    if (Math.hypot(e.clientX - this.pointerDownPos.x, e.clientY - this.pointerDownPos.y) > 5) {
      return;
    }
    if (this.transformControls.dragging) return;

    const rect = this.canvas.getBoundingClientRect();
    const ndc = new THREE.Vector2(
      ((e.clientX - rect.left) / rect.width) * 2 - 1,
      -((e.clientY - rect.top) / rect.height) * 2 + 1
    );
    this.raycaster.setFromCamera(ndc, this.camera);

    const roots = this.objects.map((o) => o.group);
    const hits = this.raycaster.intersectObjects(roots, true);
    if (hits.length > 0) {
      let node = hits[0].object;
      while (node && !node.userData.uid) {
        node = node.parent;
      }
      if (node?.userData.uid) {
        this.selectObject(node.userData.uid);
        return;
      }
    }
    this.selectObject(null);
  }

  addObject(type, overrides = {}, recordUndo = true) {
    const key = (type || 'CUBE').toUpperCase();
    const def = OBJECT_DEFAULTS[key] || OBJECT_DEFAULTS.CUBE;
    const uid = this.nextUid++;
    const color = overrides.materialColor || def.color;
    const objectName = overrides.objectName || `${def.name.replace('3D ', '')} ${uid}`;

    const group = buildObjectMesh(key, color);
    group.userData.uid = uid;

    // Offset new objects slightly so multiple additions don't overlap identically
    const offsetIndex = this.objects.length;
    const px = overrides.posX ?? ((offsetIndex % 4) - 1.5) * 0.45;
    const py = overrides.posY ?? 0;
    const pz = overrides.posZ ?? (Math.floor(offsetIndex / 4) * 0.45 - 0.25);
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
    const entry = { uid, objectType: key, objectName, materialColor: color, group };
    this.objects.push(entry);
    this.selectObject(uid);
    this.renderHierarchy();
    if (recordUndo) this.pushUndoState();
    this.setStatus(`Added ${objectName} (${key})`, 'success');
    return entry;
  }

  getSelectedObject() {
    return this.objects.find((o) => o.uid === this.selectedUid) || null;
  }

  selectObject(uid) {
    this.selectedUid = uid;
    const selected = this.getSelectedObject();

    if (selected) {
      this.transformControls.attach(selected.group);
      this.selectionBox.setFromObject(selected.group);
      this.selectionBox.visible = true;
    } else {
      this.transformControls.detach();
      this.selectionBox.visible = false;
    }

    this.renderHierarchy();
    this.syncInspectorFromSelected();
  }

  updateSelectionBox() {
    const selected = this.getSelectedObject();
    if (selected) {
      this.selectionBox.setFromObject(selected.group);
      this.selectionBox.visible = true;
    } else {
      this.selectionBox.visible = false;
    }
  }

  setTransformMode(mode) {
    this.transformControls.setMode(mode);
    document.querySelectorAll('[data-gizmo-mode]').forEach((btn) => {
      btn.classList.toggle('active-tool', btn.dataset.gizmoMode === mode);
    });
    this.setStatus(`Gizmo mode: ${mode.toUpperCase()}`, 'info');
  }

  focusSelectedObject() {
    const selected = this.getSelectedObject();
    if (selected) {
      this.orbitControls.target.copy(selected.group.position);
      this.camera.position.copy(selected.group.position).add(new THREE.Vector3(1.6, 1.3, 1.8));
      this.setStatus(`Focused on ${selected.objectName}`, 'info');
    } else {
      this.orbitControls.target.set(0, 0, 0);
      this.camera.position.set(2.4, 1.9, 2.8);
      this.setStatus('Reset camera focus to origin.', 'info');
    }
    this.orbitControls.update();
  }

  duplicateSelected() {
    const src = this.getSelectedObject();
    if (!src) return;
    this.addObject(src.objectType, {
      objectName: `${src.objectName} Copy`,
      materialColor: src.materialColor,
      posX: Number((src.group.position.x + 0.45).toFixed(2)),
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
    const selected = this.getSelectedObject();
    if (!selected) return;
    if (this.transformControls.object === selected.group) {
      this.transformControls.detach();
    }
    this.scene.remove(selected.group);
    this.objects = this.objects.filter((o) => o.uid !== selected.uid);
    this.selectObject(this.objects.length ? this.objects[this.objects.length - 1].uid : null);
    this.pushUndoState();
    this.setStatus(`Deleted ${selected.objectName}`, 'info');
  }

  clearAllObjects(recordUndo = true) {
    this.transformControls.detach();
    this.selectionBox.visible = false;
    for (const o of this.objects) {
      this.scene.remove(o.group);
    }
    this.objects = [];
    this.selectedUid = null;
    this.renderHierarchy();
    this.syncInspectorFromSelected();
    if (recordUndo) this.pushUndoState();
  }

  resetSelectedTransform() {
    const selected = this.getSelectedObject();
    if (!selected) return;
    selected.group.position.set(0, 0, 0);
    selected.group.rotation.set(0, 0, 0);
    selected.group.scale.set(1, 1, 1);
    this.updateSelectionBox();
    this.syncInspectorFromSelected();
    this.pushUndoState();
    this.setStatus(`Reset transform for ${selected.objectName}`, 'info');
  }

  // Undo / Redo Snapshot Stack
  captureSnapshot() {
    return {
      selectedUid: this.selectedUid,
      objects: this.objects.map((o) => ({
        objectType: o.objectType,
        objectName: o.objectName,
        materialColor: o.materialColor,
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
    if (this.undoStack.length && this.undoStack[this.undoStack.length - 1] === snap) {
      return;
    }
    this.undoStack.push(snap);
    if (this.undoStack.length > this.maxHistory) this.undoStack.shift();
    this.redoStack = [];
    this.updateUndoRedoButtons();
  }

  restoreSnapshot(snapJson) {
    const snap = JSON.parse(snapJson);
    this.clearAllObjects(false);
    for (const o of snap.objects) {
      this.addObject(o.objectType, o, false);
    }
    if (this.objects.length) {
      this.selectObject(this.objects[this.objects.length - 1].uid);
    }
    this.updateUndoRedoButtons();
  }

  undo() {
    if (this.undoStack.length <= 1) return;
    const current = this.undoStack.pop();
    this.redoStack.push(current);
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

  // UI Sync: Hierarchy & Inspector
  renderHierarchy() {
    const list = document.getElementById('hierarchyList');
    const countBadge = document.getElementById('hierarchyCount');
    countBadge.textContent = String(this.objects.length);
    list.replaceChildren();

    if (!this.objects.length) {
      const empty = document.createElement('div');
      empty.className = 'empty-inspector';
      empty.textContent = 'Scene is empty. Click any object in the Object Library above to add it.';
      list.appendChild(empty);
      return;
    }

    for (const obj of this.objects) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'hierarchy-item' + (obj.uid === this.selectedUid ? ' selected' : '');
      btn.onclick = () => this.selectObject(obj.uid);

      const left = document.createElement('span');
      left.className = 'hierarchy-label';
      const dot = document.createElement('span');
      dot.className = 'color-dot';
      dot.style.backgroundColor = obj.materialColor;
      const name = document.createElement('span');
      name.textContent = obj.objectName;
      left.append(dot, name);

      const typeTag = document.createElement('span');
      typeTag.className = 'hierarchy-type';
      typeTag.textContent = obj.objectType;

      btn.append(left, typeTag);
      list.appendChild(btn);
    }
  }

  syncInspectorFromSelected() {
    const selected = this.getSelectedObject();
    const emptyEl = document.getElementById('inspectorEmpty');
    const formEl = document.getElementById('inspectorForm');
    const selHud = document.getElementById('selectedHud');
    const statusSelected = document.getElementById('statusSelected');

    if (!selected) {
      emptyEl.style.display = 'block';
      formEl.style.display = 'none';
      selHud.textContent = 'None';
      statusSelected.textContent = 'Selected: None';
      return;
    }

    emptyEl.style.display = 'none';
    formEl.style.display = 'flex';
    selHud.textContent = `${selected.objectName} (${selected.objectType})`;
    statusSelected.textContent = `Selected: ${selected.objectName}`;

    document.getElementById('inspName').value = selected.objectName;
    document.getElementById('inspType').textContent = selected.objectType;
    document.getElementById('inspColor').value = selected.materialColor;
    document.getElementById('inspColorHex').value = selected.materialColor;

    document.getElementById('posX').value = selected.group.position.x.toFixed(2);
    document.getElementById('posY').value = selected.group.position.y.toFixed(2);
    document.getElementById('posZ').value = selected.group.position.z.toFixed(2);

    document.getElementById('rotX').value = Math.round(selected.group.rotation.x * RAD2DEG);
    document.getElementById('rotY').value = Math.round(selected.group.rotation.y * RAD2DEG);
    document.getElementById('rotZ').value = Math.round(selected.group.rotation.z * RAD2DEG);

    document.getElementById('sclX').value = selected.group.scale.x.toFixed(2);
    document.getElementById('sclY').value = selected.group.scale.y.toFixed(2);
    document.getElementById('sclZ').value = selected.group.scale.z.toFixed(2);
  }

  applyInspectorToSelected(commitUndo = false) {
    const selected = this.getSelectedObject();
    if (!selected) return;

    const nameVal = document.getElementById('inspName').value.trim();
    if (nameVal) selected.objectName = nameVal;

    const px = parseFloat(document.getElementById('posX').value) || 0;
    const py = parseFloat(document.getElementById('posY').value) || 0;
    const pz = parseFloat(document.getElementById('posZ').value) || 0;
    selected.group.position.set(px, py, pz);

    const rx = parseFloat(document.getElementById('rotX').value) || 0;
    const ry = parseFloat(document.getElementById('rotY').value) || 0;
    const rz = parseFloat(document.getElementById('rotZ').value) || 0;
    selected.group.rotation.set(rx * DEG2RAD, ry * DEG2RAD, rz * DEG2RAD);

    const sx = Math.max(0.1, parseFloat(document.getElementById('sclX').value) || 1);
    const sy = Math.max(0.1, parseFloat(document.getElementById('sclY').value) || 1);
    const sz = Math.max(0.1, parseFloat(document.getElementById('sclZ').value) || 1);
    selected.group.scale.set(sx, sy, sz);

    this.updateSelectionBox();
    this.renderHierarchy();
    if (commitUndo) this.pushUndoState();
  }

  applyColor(hex) {
    const selected = this.getSelectedObject();
    if (!selected || !/^#[0-9a-fA-F]{6}$/.test(hex)) return;
    selected.materialColor = hex;
    applyColorToModel(selected.group, hex);
    document.getElementById('inspColor').value = hex;
    document.getElementById('inspColorHex').value = hex;
    this.renderHierarchy();
    this.pushUndoState();
  }

  // Servlet API Integration
  async loadHealth() {
    try {
      const res = await fetch('/api/health');
      const data = await res.json();
      document.getElementById('statusBackend').textContent =
        `Backend: ${data.status.toUpperCase()} (${data.storageEngine} • ${data.savedScenes} scenes)`;
    } catch {
      document.getElementById('statusBackend').textContent = 'Backend: Offline';
    }
  }

  async loadCatalog() {
    try {
      const res = await fetch('/api/objects');
      const data = await res.json();
      this.catalogItems = data.objects || [];
    } catch {
      this.catalogItems = Object.entries(OBJECT_DEFAULTS).map(([type, v]) => ({
        type, name: v.name, description: v.desc, defaultColor: v.color, compound: v.category === 'compound'
      }));
    }
    this.renderCatalog();
  }

  renderCatalog() {
    const grid = document.getElementById('objectLibraryGrid');
    grid.replaceChildren();
    const filtered = this.catalogItems.filter((item) => {
      if (this.activeCategory === 'all') return true;
      if (this.activeCategory === 'compound') return Boolean(item.compound);
      return !item.compound;
    });

    for (const item of filtered) {
      const card = document.createElement('button');
      card.type = 'button';
      card.className = 'lib-card';
      card.dataset.addType = item.type;
      card.onclick = () => this.addObject(item.type, { materialColor: item.defaultColor });

      const title = document.createElement('strong');
      title.textContent = item.name;
      const meta = document.createElement('span');
      meta.textContent = item.compound ? 'Grouped 3D' : 'Primitive 3D';
      card.append(title, meta);
      grid.appendChild(card);
    }
  }

  openSaveDialog() {
    if (!this.objects.length) {
      this.setStatus('Add at least one 3D object before saving the scene.', 'error');
      return;
    }
    document.getElementById('saveSceneName').value = this.activeSceneName === 'Untitled Scene' ? '' : this.activeSceneName;
    document.getElementById('saveSceneDesc').value = this.activeSceneDesc || '';
    const updateBtn = document.getElementById('btnUpdateExistingScene');
    updateBtn.style.display = this.activeSceneId ? 'inline-flex' : 'none';
    document.getElementById('saveSceneDialog').showModal();
  }

  buildScenePayload(sceneName, description) {
    return {
      sceneName,
      description,
      platform: 'Web-AR',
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
        materialColor: o.materialColor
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

    try {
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
      document.getElementById('activeProjectLabel').textContent = `${this.activeSceneName} (#${this.activeSceneId})`;
      document.getElementById('saveSceneDialog').close();
      this.setStatus(
        `${isUpdate ? 'Updated' : 'Saved'} "${data.sceneName}" (${data.objectCount} objects) to database.`,
        'success'
      );
      this.loadHealth();
    } catch (err) {
      this.setStatus(`Save error: ${err.message}`, 'error');
    }
  }

  async openLoadDialog() {
    const listEl = document.getElementById('savedScenesList');
    listEl.replaceChildren();
    const loading = document.createElement('div');
    loading.className = 'empty-inspector';
    loading.textContent = 'Loading saved scenes from Java Servlet...';
    listEl.appendChild(loading);
    document.getElementById('loadSceneDialog').showModal();

    try {
      const res = await fetch('/api/scenes');
      const data = await res.json();
      listEl.replaceChildren();
      const scenes = data.scenes || [];
      if (!scenes.length) {
        const empty = document.createElement('div');
        empty.className = 'empty-inspector';
        empty.textContent = 'No saved scenes in database yet.';
        listEl.appendChild(empty);
        return;
      }

      for (const s of scenes) {
        const row = document.createElement('div');
        row.className = 'saved-scene-row';
        row.dataset.sceneId = String(s.id);

        const info = document.createElement('div');
        const h3 = document.createElement('h3');
        h3.textContent = `#${s.id} • ${s.sceneName}`;
        const p = document.createElement('p');
        const dt = new Date(s.updatedAt || s.timestamp).toLocaleString();
        p.textContent = `${s.objectCount} object(s) • ${dt}${s.description ? ' • ' + s.description : ''}`;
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
    } catch (err) {
      listEl.replaceChildren();
      const fail = document.createElement('div');
      fail.className = 'empty-inspector';
      fail.textContent = `Error fetching scenes: ${err.message}`;
      listEl.appendChild(fail);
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
    try {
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
      document.getElementById('activeProjectLabel').textContent = `${this.activeSceneName} (#${this.activeSceneId})`;

      for (const obj of scene.objects || []) {
        this.addObject(obj.objectType, {
          objectName: obj.objectName,
          materialColor: obj.materialColor,
          posX: obj.posX,
          posY: obj.posY,
          posZ: obj.posZ,
          rotX: obj.rotX,
          rotY: obj.rotY,
          rotZ: obj.rotZ,
          scaleX: obj.scaleX,
          scaleY: obj.scaleY,
          scaleZ: obj.scaleZ
        }, false);
      }
      this.pushUndoState();
      document.getElementById('loadSceneDialog').close();
      this.setStatus(`Loaded "${scene.sceneName}" with ${scene.objectCount} restored 3D object(s).`, 'success');
    } catch (err) {
      this.setStatus(`Load failed: ${err.message}`, 'error');
    }
  }

  async deleteSavedScene(sceneId) {
    try {
      const res = await fetch(`/api/scenes?id=${sceneId}`, { method: 'DELETE' });
      if (!res.ok) {
        this.setStatus('Failed to delete scene from database.', 'error');
        return;
      }
      if (this.activeSceneId === sceneId) {
        this.activeSceneId = null;
        this.activeSceneName = 'Untitled Scene';
        document.getElementById('activeProjectLabel').textContent = 'Untitled Scene';
      }
      this.setStatus(`Deleted scene #${sceneId} and its objects.`, 'info');
      await Promise.all([this.openLoadDialog(), this.loadHealth()]);
    } catch (err) {
      this.setStatus(`Delete error: ${err.message}`, 'error');
    }
  }

  exportSceneJson() {
    const json = JSON.stringify(this.buildScenePayload(this.activeSceneName, this.activeSceneDesc), null, 2);
    document.getElementById('jsonTextarea').value = json;
    document.getElementById('jsonDialog').showModal();
  }

  importSceneJson() {
    const raw = document.getElementById('jsonTextarea').value;
    try {
      const parsed = JSON.parse(raw);
      if (!Array.isArray(parsed.objects)) throw new Error('JSON must include an objects array');
      this.clearAllObjects(false);
      this.activeSceneName = parsed.sceneName || 'Imported Scene';
      this.activeSceneDesc = parsed.description || '';
      document.getElementById('activeProjectLabel').textContent = this.activeSceneName;
      for (const o of parsed.objects) {
        this.addObject(o.objectType, o, false);
      }
      this.pushUndoState();
      document.getElementById('jsonDialog').close();
      this.setStatus(`Imported ${parsed.objects.length} object(s) from JSON.`, 'success');
    } catch (err) {
      this.setStatus(`Invalid JSON: ${err.message}`, 'error');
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
    // Category tabs
    document.querySelectorAll('[data-cat]').forEach((btn) => {
      btn.onclick = () => {
        this.activeCategory = btn.dataset.cat;
        document.querySelectorAll('[data-cat]').forEach((b) => b.classList.toggle('active-tool', b === btn));
        this.renderCatalog();
      };
    });

    // Top toolbar buttons
    document.getElementById('btnNewScene').onclick = () => {
      this.clearAllObjects(true);
      this.activeSceneId = null;
      this.activeSceneName = 'Untitled Scene';
      this.activeSceneDesc = '';
      document.getElementById('activeProjectLabel').textContent = 'Untitled Scene';
      this.setStatus('Started new empty scene.', 'info');
    };
    document.getElementById('btnUndo').onclick = () => this.undo();
    document.getElementById('btnRedo').onclick = () => this.redo();
    document.getElementById('btnModeTranslate').onclick = () => this.setTransformMode('translate');
    document.getElementById('btnModeRotate').onclick = () => this.setTransformMode('rotate');
    document.getElementById('btnModeScale').onclick = () => this.setTransformMode('scale');
    document.getElementById('btnFocusObj').onclick = () => this.focusSelectedObject();
    document.getElementById('btnSaveScene').onclick = () => this.openSaveDialog();
    document.getElementById('btnLoadScene').onclick = () => this.openLoadDialog();
    document.getElementById('btnJsonIo').onclick = () => this.exportSceneJson();
    document.getElementById('btnEnterAr').onclick = async () => {
      const overlay = document.getElementById('arOverlayBar');
      this.gridHelper.visible = false;
      this.axesHelper.visible = false;
      const started = await this.arController.enterAR(overlay);
      if (started) {
        overlay.classList.add('visible');
      } else {
        this.gridHelper.visible = true;
        this.axesHelper.visible = true;
      }
    };
    document.getElementById('btnExitAr').onclick = () => this.arController.exitAR();

    // Inspector fields
    document.getElementById('inspName').addEventListener('change', () => this.applyInspectorToSelected(true));
    ['posX', 'posY', 'posZ', 'rotX', 'rotY', 'rotZ', 'sclX', 'sclY', 'sclZ'].forEach((id) => {
      const el = document.getElementById(id);
      el.addEventListener('input', () => this.applyInspectorToSelected(false));
      el.addEventListener('change', () => this.applyInspectorToSelected(true));
    });
    document.getElementById('inspColor').addEventListener('input', (e) => this.applyColor(e.target.value));
    document.getElementById('inspColorHex').addEventListener('change', (e) => this.applyColor(e.target.value));

    document.getElementById('btnDuplicateObj').onclick = () => this.duplicateSelected();
    document.getElementById('btnResetTransform').onclick = () => this.resetSelectedTransform();
    document.getElementById('btnDeleteObj').onclick = () => this.deleteSelected();
    document.getElementById('btnClearScene').onclick = () => this.clearAllObjects(true);

    // Save Dialog Actions
    document.getElementById('btnSaveAsNew').onclick = () => this.persistScene(false);
    document.getElementById('btnUpdateExistingScene').onclick = () => this.persistScene(true);

    // Replace Confirmation Dialog
    const replaceDialog = document.getElementById('confirmReplaceDialog');
    replaceDialog.addEventListener('close', () => {
      const val = replaceDialog.returnValue;
      replaceDialog.returnValue = '';
      if (val === 'confirm' && this.pendingLoadSceneId !== null) {
        this.executeLoadScene(this.pendingLoadSceneId);
      }
      this.pendingLoadSceneId = null;
    });

    // JSON Import/Download
    document.getElementById('btnImportJson').onclick = () => this.importSceneJson();
    document.getElementById('btnDownloadJson').onclick = () => {
      const blob = new Blob([document.getElementById('jsonTextarea').value], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `${this.activeSceneName.toLowerCase().replace(/\s+/g, '_')}.json`;
      a.click();
      URL.revokeObjectURL(url);
    };

    // Reset returnValue on all dialogs per dialog guide
    document.querySelectorAll('dialog').forEach((dlg) => {
      dlg.addEventListener('close', () => { dlg.returnValue = ''; });
    });

    // Mobile Responsive Tabs
    const leftSide = document.getElementById('leftSidebar');
    const rightSide = document.getElementById('rightSidebar');
    document.querySelectorAll('[data-mobile-view]').forEach((btn) => {
      btn.onclick = () => {
        const view = btn.dataset.mobileView;
        leftSide.classList.toggle('mobile-open', view === 'library');
        rightSide.classList.toggle('mobile-open', view === 'inspector');
        document.querySelectorAll('[data-mobile-view]').forEach((b) => b.classList.toggle('active-tool', b === btn));
      };
    });
  }

  bindKeyboard() {
    window.addEventListener('keydown', (e) => {
      if (e.target && e.target.matches('input, textarea, select')) return;
      if (document.querySelector('dialog[open]')) return;

      const key = e.key.toLowerCase();
      if (e.ctrlKey || e.metaKey) {
        if (key === 'z' && e.shiftKey) {
          e.preventDefault();
          this.redo();
        } else if (key === 'z') {
          e.preventDefault();
          this.undo();
        }
        return;
      }

      if (e.key === 'Delete') {
        e.preventDefault();
        this.deleteSelected();
      } else if (key === 'w') {
        this.setTransformMode('translate');
      } else if (key === 'e') {
        this.setTransformMode('rotate');
      } else if (key === 'r') {
        this.setTransformMode('scale');
      } else if (key === 'f') {
        this.focusSelectedObject();
      }
    });
  }
}

window.addEventListener('DOMContentLoaded', () => {
  window.arStudio = new ARStudioEditor();
});
