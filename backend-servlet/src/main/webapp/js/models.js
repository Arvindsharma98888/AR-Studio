import * as THREE from 'three';

export const OBJECT_DEFAULTS = {
  CUBE: { name: '3D Cube', color: '#0ea5e9', category: 'primitive', desc: '0.32m Geometric Cube' },
  SPHERE: { name: '3D Sphere', color: '#e11d48', category: 'primitive', desc: 'Radius 0.18m Specular Sphere' },
  CYLINDER: { name: '3D Cylinder', color: '#10b981', category: 'primitive', desc: 'Symmetric Cylinder' },
  CONE: { name: '3D Cone', color: '#f59e0b', category: 'primitive', desc: 'Tapered Geometric Cone' },
  CHAIR: { name: 'Modern Chair', color: '#334155', category: 'compound', desc: 'Seat + Backrest + 4 Legs' },
  TABLE: { name: 'Study Table', color: '#b45309', category: 'compound', desc: 'Desktop + Apron + 4 Posts' },
  PLANT: { name: 'Potted Plant', color: '#16a34a', category: 'compound', desc: 'Pot + Soil + Stem + Canopy' }
};

function makePBR(hexColor, roughness = 0.35, metalness = 0.12) {
  return new THREE.MeshStandardMaterial({
    color: new THREE.Color(hexColor),
    roughness,
    metalness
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

/**
 * Builds a genuine 3D Three.js Group for any of the 7 supported AR-Studio object types.
 * @param {string} type
 * @param {string} materialColorHex
 * @returns {THREE.Group}
 */
export function buildObjectMesh(type, materialColorHex) {
  const key = (type || 'CUBE').toUpperCase();
  const def = OBJECT_DEFAULTS[key] || OBJECT_DEFAULTS.CUBE;
  const color = materialColorHex || def.color;
  const group = new THREE.Group();

  switch (key) {
    case 'CUBE': {
      const mesh = new THREE.Mesh(new THREE.BoxGeometry(0.32, 0.32, 0.32), makePBR(color, 0.28, 0.15));
      mesh.position.y = 0.16;
      mesh.userData.tintable = true;
      group.add(mesh);
      break;
    }
    case 'SPHERE': {
      const mesh = new THREE.Mesh(new THREE.SphereGeometry(0.18, 32, 24), makePBR(color, 0.2, 0.32));
      mesh.position.y = 0.18;
      mesh.userData.tintable = true;
      group.add(mesh);
      break;
    }
    case 'CYLINDER': {
      const mesh = new THREE.Mesh(new THREE.CylinderGeometry(0.14, 0.14, 0.36, 32), makePBR(color, 0.3, 0.14));
      mesh.position.y = 0.18;
      mesh.userData.tintable = true;
      group.add(mesh);
      break;
    }
    case 'CONE': {
      const mesh = new THREE.Mesh(new THREE.ConeGeometry(0.18, 0.38, 32), makePBR(color, 0.28, 0.18));
      mesh.position.y = 0.19;
      mesh.userData.tintable = true;
      group.add(mesh);
      break;
    }
    case 'CHAIR': {
      const seatMat = makePBR(color, 0.4, 0.08);
      const legMat = makePBR('#4b2e1e', 0.5, 0.05);

      const seat = new THREE.Mesh(new THREE.BoxGeometry(0.38, 0.045, 0.38), seatMat);
      seat.position.y = 0.28;
      seat.userData.tintable = true;

      const back = new THREE.Mesh(new THREE.BoxGeometry(0.38, 0.34, 0.045), seatMat);
      back.position.set(0, 0.46, -0.167);
      back.userData.tintable = true;

      group.add(seat, back);
      const legGeo = new THREE.CylinderGeometry(0.02, 0.016, 0.28, 16);
      for (const [x, z] of [[-0.15, -0.15], [0.15, -0.15], [-0.15, 0.15], [0.15, 0.15]]) {
        const leg = new THREE.Mesh(legGeo, legMat);
        leg.position.set(x, 0.14, z);
        group.add(leg);
      }
      break;
    }
    case 'TABLE': {
      const topMat = makePBR(color, 0.32, 0.08);
      const legMat = makePBR('#3b2314', 0.48, 0.05);

      const deck = new THREE.Mesh(new THREE.BoxGeometry(0.68, 0.045, 0.46), topMat);
      deck.position.y = 0.38;
      deck.userData.tintable = true;

      const apron = new THREE.Mesh(new THREE.BoxGeometry(0.60, 0.035, 0.38), legMat);
      apron.position.y = 0.345;

      group.add(deck, apron);
      const postGeo = new THREE.CylinderGeometry(0.024, 0.02, 0.36, 16);
      for (const [x, z] of [[-0.28, -0.17], [0.28, -0.17], [-0.28, 0.17], [0.28, 0.17]]) {
        const post = new THREE.Mesh(postGeo, legMat);
        post.position.set(x, 0.18, z);
        group.add(post);
      }
      break;
    }
    case 'PLANT': {
      const leafMat = makePBR(color, 0.3, 0.04);
      const potMat = makePBR('#ea580c', 0.55, 0.05);
      const soilMat = makePBR('#3f2310', 0.9, 0.0);
      const stemMat = makePBR('#15803d', 0.45, 0.02);

      const pot = new THREE.Mesh(new THREE.CylinderGeometry(0.14, 0.10, 0.22, 24), potMat);
      pot.position.y = 0.11;
      const soil = new THREE.Mesh(new THREE.CylinderGeometry(0.132, 0.132, 0.02, 24), soilMat);
      soil.position.y = 0.21;
      const stem = new THREE.Mesh(new THREE.CylinderGeometry(0.018, 0.022, 0.20, 12), stemMat);
      stem.position.y = 0.30;

      const c1 = new THREE.Mesh(new THREE.SphereGeometry(0.13, 20, 20), leafMat);
      c1.position.set(0, 0.44, 0);
      c1.userData.tintable = true;

      const c2 = new THREE.Mesh(new THREE.SphereGeometry(0.095, 18, 18), leafMat);
      c2.position.set(0.08, 0.48, 0.05);
      c2.userData.tintable = true;

      const c3 = new THREE.Mesh(new THREE.SphereGeometry(0.09, 18, 18), leafMat);
      c3.position.set(-0.08, 0.46, -0.05);
      c3.userData.tintable = true;

      group.add(pot, soil, stem, c1, c2, c3);
      break;
    }
  }

  enableShadows(group);
  return group;
}

/**
 * Updates the tintable primary material color of a placed 3D object mesh.
 * @param {THREE.Group} group
 * @param {string} hexColor
 */
export function applyColorToModel(group, hexColor) {
  const color = new THREE.Color(hexColor);
  group.traverse((child) => {
    if (child.isMesh && child.userData.tintable && child.material) {
      child.material.color.copy(color);
    }
  });
}
