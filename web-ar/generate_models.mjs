import * as THREE from 'three';
import { USDZExporter } from 'three/examples/jsm/exporters/USDZExporter.js';
import { GLTFExporter } from 'three/examples/jsm/exporters/GLTFExporter.js';
import fs from 'fs';
import path from 'path';

const outDir = path.resolve('./public/models');
fs.mkdirSync(outDir, { recursive: true });

const usdzExporter = new USDZExporter();
const gltfExporter = new GLTFExporter();

function createCube() {
    const group = new THREE.Group();
    const geo = new THREE.BoxGeometry(0.18, 0.18, 0.18);
    const mat = new THREE.MeshStandardMaterial({
        color: 0x0284c7,
        roughness: 0.25,
        metalness: 0.15
    });
    const mesh = new THREE.Mesh(geo, mat);
    mesh.position.y = 0.09;
    group.add(mesh);
    return group;
}

function createSphere() {
    const group = new THREE.Group();
    const geo = new THREE.SphereGeometry(0.12, 32, 32);
    const mat = new THREE.MeshStandardMaterial({
        color: 0xe11d48,
        roughness: 0.18,
        metalness: 0.35
    });
    const mesh = new THREE.Mesh(geo, mat);
    mesh.position.y = 0.12;
    group.add(mesh);
    return group;
}

function createCylinder() {
    const group = new THREE.Group();
    const geo = new THREE.CylinderGeometry(0.09, 0.09, 0.22, 32);
    const mat = new THREE.MeshStandardMaterial({
        color: 0x059669,
        roughness: 0.28,
        metalness: 0.12
    });
    const mesh = new THREE.Mesh(geo, mat);
    mesh.position.y = 0.11;
    group.add(mesh);
    return group;
}

function createChair() {
    const group = new THREE.Group();
    const darkMat = new THREE.MeshStandardMaterial({
        color: 0x1e293b,
        roughness: 0.35,
        metalness: 0.10
    });
    const legMat = new THREE.MeshStandardMaterial({
        color: 0x3e2723,
        roughness: 0.45,
        metalness: 0.05
    });

    // Seat
    const seat = new THREE.Mesh(new THREE.BoxGeometry(0.28, 0.03, 0.28), darkMat);
    seat.position.y = 0.22;
    group.add(seat);

    // Backrest
    const back = new THREE.Mesh(new THREE.BoxGeometry(0.28, 0.24, 0.03), darkMat);
    back.position.set(0, 0.35, -0.125);
    group.add(back);

    // 4 Legs
    const legGeo = new THREE.CylinderGeometry(0.015, 0.015, 0.22, 16);
    const legPositions = [
        [-0.11, 0.11, -0.11],
        [0.11, 0.11, -0.11],
        [-0.11, 0.11, 0.11],
        [0.11, 0.11, 0.11]
    ];
    for (const [x, y, z] of legPositions) {
        const leg = new THREE.Mesh(legGeo, legMat);
        leg.position.set(x, y, z);
        group.add(leg);
    }
    return group;
}

function createTable() {
    const group = new THREE.Group();
    const deckMat = new THREE.MeshStandardMaterial({
        color: 0x92400e,
        roughness: 0.30,
        metalness: 0.08
    });
    const legMat = new THREE.MeshStandardMaterial({
        color: 0x332211,
        roughness: 0.40,
        metalness: 0.05
    });

    // Tabletop
    const deck = new THREE.Mesh(new THREE.BoxGeometry(0.48, 0.03, 0.34), deckMat);
    deck.position.y = 0.28;
    group.add(deck);

    // 4 Posts
    const postGeo = new THREE.CylinderGeometry(0.02, 0.02, 0.28, 16);
    const postPositions = [
        [-0.20, 0.14, -0.14],
        [0.20, 0.14, -0.14],
        [-0.20, 0.14, 0.14],
        [0.20, 0.14, 0.14]
    ];
    for (const [x, y, z] of postPositions) {
        const post = new THREE.Mesh(postGeo, legMat);
        post.position.set(x, y, z);
        group.add(post);
    }
    return group;
}

function createPlant() {
    const group = new THREE.Group();
    const potMat = new THREE.MeshStandardMaterial({ color: 0xea580c, roughness: 0.45 });
    const soilMat = new THREE.MeshStandardMaterial({ color: 0x27170a, roughness: 0.85 });
    const stemMat = new THREE.MeshStandardMaterial({ color: 0x15803d, roughness: 0.35 });
    const leafMat = new THREE.MeshStandardMaterial({ color: 0x16a34a, roughness: 0.25 });

    // Pot
    const pot = new THREE.Mesh(new THREE.CylinderGeometry(0.10, 0.08, 0.16, 24), potMat);
    pot.position.y = 0.08;
    group.add(pot);

    // Soil
    const soil = new THREE.Mesh(new THREE.CylinderGeometry(0.095, 0.095, 0.02, 24), soilMat);
    soil.position.y = 0.15;
    group.add(soil);

    // Stem
    const stem = new THREE.Mesh(new THREE.CylinderGeometry(0.015, 0.015, 0.15, 12), stemMat);
    stem.position.y = 0.22;
    group.add(stem);

    // Foliage canopy
    const canopy1 = new THREE.Mesh(new THREE.SphereGeometry(0.09, 20, 20), leafMat);
    canopy1.position.set(0, 0.33, 0);
    group.add(canopy1);

    const canopy2 = new THREE.Mesh(new THREE.SphereGeometry(0.07, 16, 16), leafMat);
    canopy2.position.set(0.05, 0.36, 0.04);
    group.add(canopy2);

    const canopy3 = new THREE.Mesh(new THREE.SphereGeometry(0.065, 16, 16), leafMat);
    canopy3.position.set(-0.05, 0.35, -0.04);
    group.add(canopy3);

    return group;
}

const models = [
    { name: 'cube', creator: createCube },
    { name: 'sphere', creator: createSphere },
    { name: 'cylinder', creator: createCylinder },
    { name: 'chair', creator: createChair },
    { name: 'table', creator: createTable },
    { name: 'plant', creator: createPlant }
];

async function generate() {
    console.log('Generating 3D assets (USDZ & GLB)...');
    for (const m of models) {
        const obj = m.creator();

        // 1. Export USDZ for Apple AR Quick Look on iPhone
        try {
            const usdzArrayBuffer = await usdzExporter.parseAsync(obj);
            const usdzPath = path.join(outDir, `${m.name}.usdz`);
            fs.writeFileSync(usdzPath, Buffer.from(usdzArrayBuffer));
            console.log(`Generated: ${m.name}.usdz (${usdzArrayBuffer.byteLength} bytes)`);
        } catch (e) {
            console.error(`Error exporting USDZ for ${m.name}:`, e);
        }

        // 2. Export GLB for Web 3D inspection
        try {
            const glbArrayBuffer = await new Promise((resolve, reject) => {
                gltfExporter.parse(
                    obj,
                    (glb) => resolve(glb),
                    (err) => reject(err),
                    { binary: true }
                );
            });
            const glbPath = path.join(outDir, `${m.name}.glb`);
            fs.writeFileSync(glbPath, Buffer.from(glbArrayBuffer));
            console.log(`Generated: ${m.name}.glb (${glbArrayBuffer.byteLength} bytes)`);
        } catch (e) {
            console.error(`Error exporting GLB for ${m.name}:`, e);
        }
    }
    console.log('All 3D assets successfully created in /public/models !');
}

generate();
