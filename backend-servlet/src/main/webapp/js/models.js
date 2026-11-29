import * as THREE from 'three';

export const MATERIAL_PRESETS = {
  custom:   { label: 'Custom',        color: null,      roughness: 0.35, metalness: 0.12, opacity: 1.0 },
  wood:     { label: 'Natural Wood',  color: '#b45309', roughness: 0.65, metalness: 0.04, opacity: 1.0 },
  dark_wood:{ label: 'Dark Wood',     color: '#451a03', roughness: 0.55, metalness: 0.06, opacity: 1.0 },
  oak:      { label: 'Natural Oak',   color: '#d97706', roughness: 0.62, metalness: 0.04, opacity: 1.0 },
  walnut:   { label: 'Walnut',        color: '#78350f', roughness: 0.50, metalness: 0.08, opacity: 1.0 },
  metal:    { label: 'Brushed Metal', color: '#94a3b8', roughness: 0.22, metalness: 0.88, opacity: 1.0 },
  glass:    { label: 'Clear Glass',   color: '#7dd3fc', roughness: 0.08, metalness: 0.10, opacity: 0.38 },
  plastic:  { label: 'Matte Plastic', color: '#0ea5e9', roughness: 0.32, metalness: 0.02, opacity: 1.0 },
  concrete: { label: 'Concrete',      color: '#64748b', roughness: 0.88, metalness: 0.00, opacity: 1.0 },
  fabric:   { label: 'Woven Fabric',  color: '#0f766e', roughness: 0.85, metalness: 0.00, opacity: 1.0 }
};

export const OBJECT_DEFAULTS = {
  CUBE:     { name: '3D Cube',         color: '#0ea5e9', category: 'Primitives' },
  SPHERE:   { name: '3D Sphere',       color: '#e11d48', category: 'Primitives' },
  CYLINDER: { name: '3D Cylinder',     color: '#10b981', category: 'Primitives' },
  CONE:     { name: '3D Cone',         color: '#f59e0b', category: 'Primitives' },
  CHAIR:    { name: 'Modern Chair',    color: '#334155', category: 'Furniture' },
  TABLE:    { name: 'Study Table',     color: '#b45309', category: 'Furniture' },
  BED:      { name: 'Double Bed',      color: '#475569', category: 'Furniture' },
  SOFA:     { name: 'Lounge Sofa',     color: '#0f766e', category: 'Furniture' },
  WARDROBE: { name: 'Wardrobe Closet', color: '#78350f', category: 'Furniture' },
  CABINET:  { name: 'Side Cabinet',    color: '#92400e', category: 'Furniture' },
  SHELF:    { name: 'Book Shelf',      color: '#a16207', category: 'Furniture' },
  DOOR:     { name: 'Room Door',       color: '#854d0e', category: 'Interior' },
  WINDOW:   { name: 'Glass Window',    color: '#38bdf8', category: 'Interior' },
  RUG:      { name: 'Area Rug',        color: '#6366f1', category: 'Interior' },
  PLANT:    { name: 'Potted Plant',    color: '#16a34a', category: 'Decorations' },
  LAMP:     { name: 'Floor Lamp',      color: '#fbbf24', category: 'Decorations' },
  GROUP:    { name: 'Group Container', color: '#22d3ee', category: 'Primitives' }
};

function makePBR(hexColor, roughness = 0.35, metalness = 0.12, opacity = 1.0) {
  return new THREE.MeshStandardMaterial({
    color: new THREE.Color(hexColor),
    roughness,
    metalness,
    opacity,
    transparent: opacity < 0.99
  });
}

function enableShadows(group) {
  group.traverse((child) => {
    if (child.isMesh) {
      child.castShadow = true;
      child.receiveShadow = true;
    }
  });
}

function addPart(group, geo, mat, x, y, z, tintable = false) {
  const m = new THREE.Mesh(geo, mat);
  m.position.set(x, y, z);
  m.userData.tintable = tintable;
  group.add(m);
  return m;
}

/**
 * Builds genuine grouped 3D procedural geometry for all 16 catalog types + Group container.
 */
export function buildObjectMesh(type, materialOpts = {}) {
  const key = (type || 'CUBE').toUpperCase();
  const def = OBJECT_DEFAULTS[key] || OBJECT_DEFAULTS.CUBE;
  const color = materialOpts.color || def.color;
  const roughness = materialOpts.roughness ?? 0.35;
  const metalness = materialOpts.metalness ?? 0.12;
  const opacity = materialOpts.opacity ?? 1.0;

  const group = new THREE.Group();
  const primaryMat = makePBR(color, roughness, metalness, opacity);
  const darkWood = makePBR('#3b2314', 0.55, 0.05);
  const creamMat = makePBR('#e2e8f0', 0.7, 0.02);
  const brassMat = makePBR('#d4af37', 0.25, 0.85);

  switch (key) {
    case 'GROUP':
      break;
    case 'CUBE':
      addPart(group, new THREE.BoxGeometry(0.32, 0.32, 0.32), primaryMat, 0, 0.16, 0, true);
      break;
    case 'SPHERE':
      addPart(group, new THREE.SphereGeometry(0.18, 32, 24), primaryMat, 0, 0.18, 0, true);
      break;
    case 'CYLINDER':
      addPart(group, new THREE.CylinderGeometry(0.14, 0.14, 0.36, 32), primaryMat, 0, 0.18, 0, true);
      break;
    case 'CONE':
      addPart(group, new THREE.ConeGeometry(0.18, 0.38, 32), primaryMat, 0, 0.19, 0, true);
      break;
    case 'CHAIR': {
      addPart(group, new THREE.BoxGeometry(0.42, 0.05, 0.42), primaryMat, 0, 0.42, 0, true);
      addPart(group, new THREE.BoxGeometry(0.42, 0.44, 0.05), primaryMat, 0, 0.65, -0.185, true);
      const legGeo = new THREE.CylinderGeometry(0.022, 0.018, 0.42, 14);
      for (const [x, z] of [[-0.17, -0.17], [0.17, -0.17], [-0.17, 0.17], [0.17, 0.17]]) {
        addPart(group, legGeo, darkWood, x, 0.21, z, false);
      }
      break;
    }
    case 'TABLE': {
      addPart(group, new THREE.BoxGeometry(1.20, 0.05, 0.75), primaryMat, 0, 0.74, 0, true);
      addPart(group, new THREE.BoxGeometry(1.10, 0.05, 0.65), darkWood, 0, 0.70, 0, false);
      const legGeo = new THREE.CylinderGeometry(0.03, 0.025, 0.72, 14);
      for (const [x, z] of [[-0.52, -0.30], [0.52, -0.30], [-0.52, 0.30], [0.52, 0.30]]) {
        addPart(group, legGeo, darkWood, x, 0.36, z, false);
      }
      break;
    }
    case 'BED': {
      addPart(group, new THREE.BoxGeometry(1.50, 0.22, 2.00), darkWood, 0, 0.18, 0, false);
      addPart(group, new THREE.BoxGeometry(1.42, 0.22, 1.90), creamMat, 0, 0.38, 0.02, false);
      addPart(group, new THREE.BoxGeometry(1.42, 0.12, 1.25), primaryMat, 0, 0.44, 0.34, true);
      addPart(group, new THREE.BoxGeometry(1.50, 0.90, 0.08), darkWood, 0, 0.55, -0.96, false);
      addPart(group, new THREE.BoxGeometry(0.55, 0.10, 0.34), creamMat, -0.36, 0.53, -0.68, false);
      addPart(group, new THREE.BoxGeometry(0.55, 0.10, 0.34), creamMat, 0.36, 0.53, -0.68, false);
      break;
    }
    case 'SOFA': {
      addPart(group, new THREE.BoxGeometry(1.80, 0.24, 0.85), primaryMat, 0, 0.20, 0, true);
      addPart(group, new THREE.BoxGeometry(1.80, 0.52, 0.18), primaryMat, 0, 0.54, -0.335, true);
      addPart(group, new THREE.BoxGeometry(0.18, 0.38, 0.85), primaryMat, -0.81, 0.40, 0, true);
      addPart(group, new THREE.BoxGeometry(0.18, 0.38, 0.85), primaryMat, 0.81, 0.40, 0, true);
      for (const lx of [-0.80, 0.80]) {
        for (const lz of [-0.35, 0.35]) {
          addPart(group, new THREE.CylinderGeometry(0.025, 0.02, 0.08, 12), darkWood, lx, 0.04, lz, false);
        }
      }
      break;
    }
    case 'WARDROBE': {
      addPart(group, new THREE.BoxGeometry(1.20, 2.00, 0.60), primaryMat, 0, 1.00, 0, true);
      addPart(group, new THREE.BoxGeometry(0.02, 1.92, 0.02), darkWood, 0, 1.00, 0.305, false);
      addPart(group, new THREE.BoxGeometry(0.03, 0.18, 0.03), brassMat, -0.08, 1.05, 0.32, false);
      addPart(group, new THREE.BoxGeometry(0.03, 0.18, 0.03), brassMat, 0.08, 1.05, 0.32, false);
      break;
    }
    case 'CABINET': {
      addPart(group, new THREE.BoxGeometry(0.95, 0.72, 0.45), primaryMat, 0, 0.44, 0, true);
      addPart(group, new THREE.BoxGeometry(0.98, 0.04, 0.48), darkWood, 0, 0.82, 0, false);
      addPart(group, new THREE.BoxGeometry(0.02, 0.66, 0.02), darkWood, 0, 0.44, 0.23, false);
      for (const lx of [-0.42, 0.42]) {
        for (const lz of [-0.18, 0.18]) {
          addPart(group, new THREE.CylinderGeometry(0.02, 0.015, 0.08, 10), darkWood, lx, 0.04, lz, false);
        }
      }
      break;
    }
    case 'SHELF': {
      addPart(group, new THREE.BoxGeometry(0.04, 1.60, 0.34), darkWood, -0.48, 0.80, 0, false);
      addPart(group, new THREE.BoxGeometry(0.04, 1.60, 0.34), darkWood, 0.48, 0.80, 0, false);
      for (const y of [0.12, 0.56, 1.00, 1.44]) {
        addPart(group, new THREE.BoxGeometry(0.96, 0.035, 0.34), primaryMat, 0, y, 0, true);
      }
      break;
    }
    case 'DOOR': {
      addPart(group, new THREE.BoxGeometry(0.07, 2.10, 0.12), darkWood, -0.45, 1.05, 0, false);
      addPart(group, new THREE.BoxGeometry(0.07, 2.10, 0.12), darkWood, 0.45, 1.05, 0, false);
      addPart(group, new THREE.BoxGeometry(0.97, 0.07, 0.12), darkWood, 0, 2.08, 0, false);
      addPart(group, new THREE.BoxGeometry(0.84, 2.02, 0.05), primaryMat, 0, 1.02, 0, true);
      addPart(group, new THREE.SphereGeometry(0.032, 12, 12), brassMat, 0.34, 0.98, 0.045, false);
      break;
    }
    case 'WINDOW': {
      addPart(group, new THREE.BoxGeometry(1.20, 0.06, 0.09), darkWood, 0, 1.50, 0, false);
      addPart(group, new THREE.BoxGeometry(1.20, 0.06, 0.09), darkWood, 0, 0.60, 0, false);
      addPart(group, new THREE.BoxGeometry(0.06, 0.90, 0.09), darkWood, -0.57, 1.05, 0, false);
      addPart(group, new THREE.BoxGeometry(0.06, 0.90, 0.09), darkWood, 0.57, 1.05, 0, false);
      addPart(group, new THREE.BoxGeometry(0.03, 0.88, 0.05), darkWood, 0, 1.05, 0, false);
      const glassMat = makePBR(color, 0.08, 0.1, Math.min(opacity, 0.42));
      addPart(group, new THREE.BoxGeometry(1.08, 0.84, 0.02), glassMat, 0, 1.05, 0, true);
      break;
    }
    case 'RUG':
      addPart(group, new THREE.BoxGeometry(1.80, 0.018, 1.20), primaryMat, 0, 0.009, 0, true);
      break;
    case 'PLANT': {
      const potMat = makePBR('#ea580c', 0.55, 0.04);
      const soilMat = makePBR('#3f2310', 0.9, 0);
      const stemMat = makePBR('#15803d', 0.45, 0.02);
      addPart(group, new THREE.CylinderGeometry(0.14, 0.10, 0.24, 24), potMat, 0, 0.12, 0, false);
      addPart(group, new THREE.CylinderGeometry(0.132, 0.132, 0.02, 24), soilMat, 0, 0.23, 0, false);
      addPart(group, new THREE.CylinderGeometry(0.018, 0.022, 0.24, 12), stemMat, 0, 0.34, 0, false);
      addPart(group, new THREE.SphereGeometry(0.15, 20, 20), primaryMat, 0, 0.50, 0, true);
      addPart(group, new THREE.SphereGeometry(0.11, 18, 18), primaryMat, 0.09, 0.55, 0.06, true);
      addPart(group, new THREE.SphereGeometry(0.10, 18, 18), primaryMat, -0.09, 0.53, -0.06, true);
      break;
    }
    case 'LAMP': {
      addPart(group, new THREE.CylinderGeometry(0.16, 0.18, 0.04, 24), darkWood, 0, 0.02, 0, false);
      addPart(group, new THREE.CylinderGeometry(0.022, 0.022, 1.38, 14), brassMat, 0, 0.71, 0, false);
      const shadeMat = makePBR(color, 0.35, 0.05, 0.92);
      shadeMat.emissive = new THREE.Color(color);
      shadeMat.emissiveIntensity = 0.22;
      addPart(group, new THREE.CylinderGeometry(0.14, 0.24, 0.28, 24, 1, true), shadeMat, 0, 1.46, 0, true);
      break;
    }
  }

  enableShadows(group);
  return group;
}

/**
 * Updates PBR color, roughness, metalness, and opacity across tintable child meshes.
 */
export function applyMaterialToModel(group, { color, roughness, metalness, opacity }) {
  group.traverse((child) => {
    if (child.isMesh && child.userData.tintable && child.material) {
      if (color) child.material.color.set(color);
      if (typeof roughness === 'number') child.material.roughness = roughness;
      if (typeof metalness === 'number') child.material.metalness = metalness;
      if (typeof opacity === 'number') {
        child.material.opacity = opacity;
        child.material.transparent = opacity < 0.99;
      }
      child.material.needsUpdate = true;
    }
  });
}

export function disposeObject3D(root) {
  if (!root) return;
  root.traverse((node) => {
    if (node.geometry && typeof node.geometry.dispose === 'function') {
      node.geometry.dispose();
    }
    if (node.material) {
      const mats = Array.isArray(node.material) ? node.material : [node.material];
      for (const m of mats) {
        if (m && typeof m.dispose === 'function') m.dispose();
      }
    }
  });
}
