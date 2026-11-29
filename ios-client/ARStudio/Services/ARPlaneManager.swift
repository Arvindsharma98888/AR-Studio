import UIKit
import SceneKit
import ARKit

/// Manages detected horizontal surface visualizations using ARKit ARPlaneAnchor.
public final class ARPlaneManager {

    public var isGridVisible: Bool = true {
        didSet {
            updateAllPlaneVisibility()
        }
    }

    private var planeNodes: [UUID: SCNNode] = [:]

    public init() {}

    /// Called by ARSCNViewDelegate when a new ARPlaneAnchor is detected.
    public func addPlane(for anchor: ARPlaneAnchor, on node: SCNNode, in sceneView: ARSCNView) {
        guard anchor.alignment == .horizontal else { return }

        let planeGeometry = SCNPlane(width: CGFloat(anchor.extent.x), height: CGFloat(anchor.extent.z))
        let material = SCNMaterial()
        material.diffuse.contents = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 0.28)
        material.isDoubleSided = true
        planeGeometry.materials = [material]

        let planeNode = SCNNode(geometry: planeGeometry)
        planeNode.position = SCNVector3(anchor.center.x, 0, anchor.center.z)
        // Rotate 90 degrees around X to lay flat horizontally
        planeNode.eulerAngles.x = -.pi / 2
        planeNode.isHidden = !isGridVisible

        node.addChildNode(planeNode)
        planeNodes[anchor.identifier] = planeNode
    }

    /// Called by ARSCNViewDelegate when an existing plane extends its boundaries.
    public func updatePlane(for anchor: ARPlaneAnchor) {
        guard anchor.alignment == .horizontal,
              let planeNode = planeNodes[anchor.identifier],
              let planeGeometry = planeNode.geometry as? SCNPlane else { return }

        planeGeometry.width = CGFloat(anchor.extent.x)
        planeGeometry.height = CGFloat(anchor.extent.z)
        planeNode.position = SCNVector3(anchor.center.x, 0, anchor.center.z)
    }

    /// Called by ARSCNViewDelegate when a plane anchor is removed.
    public func removePlane(for anchor: ARPlaneAnchor) {
        if let node = planeNodes.removeValue(forKey: anchor.identifier) {
            node.removeFromParentNode()
        }
    }

    /// Clears all plane nodes from memory.
    public func removeAllPlanes() {
        for node in planeNodes.values {
            node.removeFromParentNode()
        }
        planeNodes.removeAll()
    }

    private func updateAllPlaneVisibility() {
        for node in planeNodes.values {
            node.isHidden = !isGridVisible
        }
    }
}
