import * as THREE from 'three';
import { disposeObject3D } from './models.js';

export const ROOM_TEMPLATES = {
  empty: {
    label: 'Empty Room',
    room: { enabled: true, width: 6.0, length: 5.0, height: 3.0, wallColor: '#1e293b', floorColor: '#334155' },
    objects: []
  },
  bedroom: {
    label: 'Bedroom Suite',
    room: { enabled: true, width: 5.5, length: 4.8, height: 3.0, wallColor: '#334155', floorColor: '#6e5038' },
    objects: [
      { objectType: 'RUG', objectName: 'Bedroom Rug', posX: 0, posY: 0, posZ: 0.25, rotY: 0, scaleX: 1.3, scaleY: 1, scaleZ: 1.3, materialColor: '#4f46e5', materialPreset: 'fabric', roughness: 0.85, metalness: 0 },
      { objectType: 'BED', objectName: 'Double Bed', posX: 0, posY: 0, posZ: -1.1, rotY: 0, materialColor: '#475569', materialPreset: 'fabric', roughness: 0.8, metalness: 0 },
      { objectType: 'WARDROBE', objectName: 'Oak Wardrobe', posX: -1.9, posY: 0, posZ: -1.8, rotY: 0, materialColor: '#78350f', materialPreset: 'walnut', roughness: 0.5, metalness: 0.08 },
      { objectType: 'CABINET', objectName: 'Nightstand', posX: 1.25, posY: 0, posZ: -1.85, rotY: 0, materialColor: '#92400e', materialPreset: 'wood', roughness: 0.65, metalness: 0.04 },
      { objectType: 'LAMP', objectName: 'Bedside Lamp', posX: 1.95, posY: 0, posZ: -1.75, rotY: 0, materialColor: '#fbbf24', materialPreset: 'plastic' },
      { objectType: 'WINDOW', objectName: 'Back Window', posX: 0, posY: 0.4, posZ: -2.35, rotY: 0, materialColor: '#7dd3fc', materialPreset: 'glass', opacity: 0.4 }
    ]
  },
  living_room: {
    label: 'Living Room',
    room: { enabled: true, width: 6.5, length: 5.5, height: 3.1, wallColor: '#1e293b', floorColor: '#3b2f26' },
    objects: [
      { objectType: 'RUG', objectName: 'Center Rug', posX: 0, posY: 0, posZ: 0.1, rotY: 0, scaleX: 1.5, scaleY: 1, scaleZ: 1.5, materialColor: '#6366f1', materialPreset: 'fabric', roughness: 0.85, metalness: 0 },
      { objectType: 'SOFA', objectName: '3-Seater Sofa', posX: 0, posY: 0, posZ: -1.35, rotY: 0, materialColor: '#0f766e', materialPreset: 'fabric', roughness: 0.85, metalness: 0 },
      { objectType: 'TABLE', objectName: 'Coffee Table', posX: 0, posY: 0, posZ: 0.1, rotY: 0, scaleX: 0.85, scaleY: 0.6, scaleZ: 0.85, materialColor: '#b45309', materialPreset: 'oak', roughness: 0.6, metalness: 0.05 },
      { objectType: 'SHELF', objectName: 'Display Shelf', posX: -2.3, posY: 0, posZ: -2.0, rotY: 35, materialColor: '#a16207', materialPreset: 'wood' },
      { objectType: 'PLANT', objectName: 'Ficus Plant', posX: 2.2, posY: 0, posZ: -1.8, rotY: 0, materialColor: '#16a34a', materialPreset: 'custom' },
      { objectType: 'LAMP', objectName: 'Corner Lamp', posX: -1.6, posY: 0, posZ: -1.6, rotY: 0, materialColor: '#fbbf24', materialPreset: 'custom' }
    ]
  },
  office: {
    label: 'Home Office',
    room: { enabled: true, width: 5.0, length: 4.5, height: 3.0, wallColor: '#172033', floorColor: '#293548' },
    objects: [
      { objectType: 'TABLE', objectName: 'Work Desk', posX: 0, posY: 0, posZ: -0.9, rotY: 0, materialColor: '#b45309', materialPreset: 'walnut', roughness: 0.5, metalness: 0.08 },
      { objectType: 'CHAIR', objectName: 'Ergonomic Chair', posX: 0, posY: 0, posZ: -0.15, rotY: 180, materialColor: '#334155', materialPreset: 'fabric' },
      { objectType: 'SHELF', objectName: 'Bookcase', posX: -1.7, posY: 0, posZ: -1.7, rotY: 0, materialColor: '#78350f', materialPreset: 'wood' },
      { objectType: 'CABINET', objectName: 'File Cabinet', posX: 1.5, posY: 0, posZ: -1.5, rotY: 0, materialColor: '#94a3b8', materialPreset: 'metal', roughness: 0.25, metalness: 0.85 },
      { objectType: 'PLANT', objectName: 'Desk Corner Plant', posX: 1.8, posY: 0, posZ: 0.8, rotY: 0, materialColor: '#16a34a' },
      { objectType: 'DOOR', objectName: 'Entry Door', posX: 2.0, posY: 0, posZ: -2.18, rotY: 0, materialColor: '#854d0e' }
    ]
  },
  kitchen: {
    label: 'Dining & Kitchen',
    room: { enabled: true, width: 5.2, length: 4.4, height: 2.9, wallColor: '#1e293b', floorColor: '#475569' },
    objects: [
      { objectType: 'TABLE', objectName: 'Dining Table', posX: 0, posY: 0, posZ: 0, rotY: 0, scaleX: 1.1, scaleY: 1, scaleZ: 1.1, materialColor: '#d97706', materialPreset: 'oak' },
      { objectType: 'CHAIR', objectName: 'Dining Chair 1', posX: -0.85, posY: 0, posZ: 0, rotY: 90, materialColor: '#334155' },
      { objectType: 'CHAIR', objectName: 'Dining Chair 2', posX: 0.85, posY: 0, posZ: 0, rotY: -90, materialColor: '#334155' },
      { objectType: 'CABINET', objectName: 'Kitchen Counter', posX: 0, posY: 0, posZ: -1.8, rotY: 0, scaleX: 1.8, scaleY: 1.1, scaleZ: 1.1, materialColor: '#64748b', materialPreset: 'concrete' },
      { objectType: 'WINDOW', objectName: 'Kitchen Window', posX: 0, posY: 0.65, posZ: -2.14, rotY: 0, materialColor: '#7dd3fc', materialPreset: 'glass', opacity: 0.38 }
    ]
  }
};

/**
 * Builds and updates an architectural 3D Room shell (Floor + Back/Left/Right walls).
 */
export class RoomShellBuilder {
  constructor(scene) {
    this.scene = scene;
    this.group = new THREE.Group();
    this.group.name = '__roomShell';
    this.scene.add(this.group);
    this.config = { ...ROOM_TEMPLATES.empty.room, enabled: false };
  }

  applyConfig(cfg) {
    this.config = { ...this.config, ...cfg };
    this.rebuild();
  }

  rebuild() {
    while (this.group.children.length) {
      const child = this.group.children[0];
      this.group.remove(child);
      disposeObject3D(child);
    }
    if (!this.config.enabled) return;

    const w = Math.max(2, Math.min(20, Number(this.config.width) || 6));
    const l = Math.max(2, Math.min(20, Number(this.config.length) || 5));
    const h = Math.max(2, Math.min(8, Number(this.config.height) || 3));
    const t = 0.08;

    const floorMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(this.config.floorColor || '#334155'),
      roughness: 0.8,
      metalness: 0.05
    });
    const wallMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(this.config.wallColor || '#334155'),
      roughness: 0.88,
      metalness: 0.02,
      side: THREE.FrontSide
    });

    const floor = new THREE.Mesh(new THREE.BoxGeometry(w, 0.04, l), floorMat);
    floor.position.set(0, -0.021, 0);
    floor.receiveShadow = true;

    // Single-sided inward-facing planes prevent exterior walls from blocking OrbitControls views
    const backWall = new THREE.Mesh(new THREE.PlaneGeometry(w, h), wallMat);
    backWall.position.set(0, h / 2, -l / 2);
    backWall.receiveShadow = true;

    const leftWall = new THREE.Mesh(new THREE.PlaneGeometry(l, h), wallMat);
    leftWall.position.set(-w / 2, h / 2, 0);
    leftWall.rotation.y = Math.PI / 2;
    leftWall.receiveShadow = true;

    const rightWall = new THREE.Mesh(new THREE.PlaneGeometry(l, h), wallMat);
    rightWall.position.set(w / 2, h / 2, 0);
    rightWall.rotation.y = -Math.PI / 2;
    rightWall.receiveShadow = true;

    const frontWall = new THREE.Mesh(new THREE.PlaneGeometry(w, h), wallMat);
    frontWall.position.set(0, h / 2, l / 2);
    frontWall.rotation.y = Math.PI;
    frontWall.receiveShadow = true;

    this.group.add(floor, backWall, leftWall, rightWall, frontWall);
  }
}
