import UIKit
import SceneKit

/// Procedural 3D Geometry Factory for AR Studio iOS.
/// Builds genuine, mathematically defined 3D meshes using SceneKit with PBR materials.
public final class ObjectGeometryFactory {

    public static let shared = ObjectGeometryFactory()

    private init() {}

    /// Creates and returns a genuine 3D SCNNode populated with materials and components.
    public func createNode(for type: ARObjectType) -> SCNNode {
        let rootNode = SCNNode()
        rootNode.name = type.rawValue

        switch type {
        case .cube:
            buildCube(into: rootNode)
        case .sphere:
            buildSphere(into: rootNode)
        case .cylinder:
            buildCylinder(into: rootNode)
        case .chair:
            buildChair(into: rootNode)
        case .table:
            buildTable(into: rootNode)
        case .plant:
            buildPlant(into: rootNode)
        }

        return rootNode
    }

    // MARK: - 1. 3D Cube
    private func buildCube(into parent: SCNNode) {
        let box = SCNBox(width: 0.16, height: 0.16, length: 0.16, chamferRadius: 0.008)
        box.materials = [createPBRMaterial(color: UIColor(red: 0.01, green: 0.52, blue: 0.78, alpha: 1.0), roughness: 0.25, metalness: 0.15)]
        let node = SCNNode(geometry: box)
        node.position = SCNVector3(0, 0.08, 0)
        parent.addChildNode(node)
    }

    // MARK: - 2. 3D Sphere
    private func buildSphere(into parent: SCNNode) {
        let sphere = SCNSphere(radius: 0.10)
        sphere.materials = [createPBRMaterial(color: UIColor(red: 0.88, green: 0.11, blue: 0.28, alpha: 1.0), roughness: 0.18, metalness: 0.35)]
        let node = SCNNode(geometry: sphere)
        node.position = SCNVector3(0, 0.10, 0)
        parent.addChildNode(node)
    }

    // MARK: - 3. 3D Cylinder
    private func buildCylinder(into parent: SCNNode) {
        let cylinder = SCNCylinder(radius: 0.08, height: 0.20)
        cylinder.materials = [createPBRMaterial(color: UIColor(red: 0.02, green: 0.59, blue: 0.41, alpha: 1.0), roughness: 0.28, metalness: 0.12)]
        let node = SCNNode(geometry: cylinder)
        node.position = SCNVector3(0, 0.10, 0)
        parent.addChildNode(node)
    }

    // MARK: - 4. Compound 3D Chair
    private func buildChair(into parent: SCNNode) {
        let seatMat = createPBRMaterial(color: UIColor(red: 0.12, green: 0.16, blue: 0.23, alpha: 1.0), roughness: 0.35, metalness: 0.10)
        let woodMat = createPBRMaterial(color: UIColor(red: 0.24, green: 0.15, blue: 0.09, alpha: 1.0), roughness: 0.45, metalness: 0.05)

        // Seat
        let seatGeo = SCNBox(width: 0.24, height: 0.03, length: 0.24, chamferRadius: 0.005)
        seatGeo.materials = [seatMat]
        let seatNode = SCNNode(geometry: seatGeo)
        seatNode.position = SCNVector3(0, 0.20, 0)
        parent.addChildNode(seatNode)

        // Backrest
        let backGeo = SCNBox(width: 0.24, height: 0.22, length: 0.03, chamferRadius: 0.005)
        backGeo.materials = [seatMat]
        let backNode = SCNNode(geometry: backGeo)
        backNode.position = SCNVector3(0, 0.325, -0.105)
        parent.addChildNode(backNode)

        // 4 Legs
        let legPositions: [SCNVector3] = [
            SCNVector3(-0.095, 0.10, -0.095),
            SCNVector3(0.095, 0.10, -0.095),
            SCNVector3(-0.095, 0.10, 0.095),
            SCNVector3(0.095, 0.10, 0.095)
        ]

        let legGeo = SCNCylinder(radius: 0.015, height: 0.20)
        legGeo.materials = [woodMat]

        for pos in legPositions {
            let legNode = SCNNode(geometry: legGeo)
            legNode.position = pos
            parent.addChildNode(legNode)
        }
    }

    // MARK: - 5. Compound 3D Table
    private func buildTable(into parent: SCNNode) {
        let deckMat = createPBRMaterial(color: UIColor(red: 0.57, green: 0.25, blue: 0.05, alpha: 1.0), roughness: 0.30, metalness: 0.08)
        let legMat = createPBRMaterial(color: UIColor(red: 0.20, green: 0.12, blue: 0.06, alpha: 1.0), roughness: 0.40, metalness: 0.05)

        // Tabletop deck
        let deckGeo = SCNBox(width: 0.44, height: 0.03, length: 0.32, chamferRadius: 0.005)
        deckGeo.materials = [deckMat]
        let deckNode = SCNNode(geometry: deckGeo)
        deckNode.position = SCNVector3(0, 0.26, 0)
        parent.addChildNode(deckNode)

        // 4 Table Posts
        let legPositions: [SCNVector3] = [
            SCNVector3(-0.19, 0.13, -0.13),
            SCNVector3(0.19, 0.13, -0.13),
            SCNVector3(-0.19, 0.13, 0.13),
            SCNVector3(0.19, 0.13, 0.13)
        ]

        let legGeo = SCNCylinder(radius: 0.02, height: 0.26)
        legGeo.materials = [legMat]

        for pos in legPositions {
            let legNode = SCNNode(geometry: legGeo)
            legNode.position = pos
            parent.addChildNode(legNode)
        }
    }

    // MARK: - 6. Compound 3D Plant
    private func buildPlant(into parent: SCNNode) {
        let potMat = createPBRMaterial(color: UIColor(red: 0.92, green: 0.35, blue: 0.05, alpha: 1.0), roughness: 0.45, metalness: 0.02)
        let soilMat = createPBRMaterial(color: UIColor(red: 0.24, green: 0.12, blue: 0.05, alpha: 1.0), roughness: 0.80, metalness: 0.0)
        let stemMat = createPBRMaterial(color: UIColor(red: 0.08, green: 0.50, blue: 0.24, alpha: 1.0), roughness: 0.35, metalness: 0.05)
        let leafMat = createPBRMaterial(color: UIColor(red: 0.09, green: 0.64, blue: 0.29, alpha: 1.0), roughness: 0.25, metalness: 0.08)

        // Planter pot
        let potGeo = SCNCylinder(radius: 0.09, height: 0.14)
        potGeo.materials = [potMat]
        let potNode = SCNNode(geometry: potGeo)
        potNode.position = SCNVector3(0, 0.07, 0)
        parent.addChildNode(potNode)

        // Soil
        let soilGeo = SCNCylinder(radius: 0.085, height: 0.02)
        soilGeo.materials = [soilMat]
        let soilNode = SCNNode(geometry: soilGeo)
        soilNode.position = SCNVector3(0, 0.135, 0)
        parent.addChildNode(soilNode)

        // Stem
        let stemGeo = SCNCylinder(radius: 0.014, height: 0.14)
        stemGeo.materials = [stemMat]
        let stemNode = SCNNode(geometry: stemGeo)
        stemNode.position = SCNVector3(0, 0.20, 0)
        parent.addChildNode(stemNode)

        // Canopy cluster
        let mainLeafGeo = SCNSphere(radius: 0.08)
        mainLeafGeo.materials = [leafMat]
        let mainLeafNode = SCNNode(geometry: mainLeafGeo)
        mainLeafNode.position = SCNVector3(0, 0.30, 0)
        parent.addChildNode(mainLeafNode)

        let sideLeaf1Geo = SCNSphere(radius: 0.065)
        sideLeaf1Geo.materials = [leafMat]
        let side1 = SCNNode(geometry: sideLeaf1Geo)
        side1.position = SCNVector3(0.045, 0.33, 0.035)
        parent.addChildNode(side1)

        let sideLeaf2Geo = SCNSphere(radius: 0.06)
        sideLeaf2Geo.materials = [leafMat]
        let side2 = SCNNode(geometry: sideLeaf2Geo)
        side2.position = SCNVector3(-0.045, 0.32, -0.035)
        parent.addChildNode(side2)
    }

    // MARK: - Material Helper
    private func createPBRMaterial(color: UIColor, roughness: CGFloat, metalness: CGFloat) -> SCNMaterial {
        let mat = SCNMaterial()
        mat.lightingModel = .physicallyBased
        mat.diffuse.contents = color
        mat.roughness.contents = roughness
        mat.metalness.contents = metalness
        return mat
    }
}
