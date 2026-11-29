import UIKit

public enum ARObjectType: String, CaseIterable {
    case cube = "Cube"
    case sphere = "Sphere"
    case cylinder = "Cylinder"
    case chair = "Chair"
    case table = "Table"
    case plant = "Plant"

    public var displayName: String {
        switch self {
        case .cube: return "3D Cube"
        case .sphere: return "3D Sphere"
        case .cylinder: return "3D Cylinder"
        case .chair: return "Modern Chair"
        case .table: return "Study Table"
        case .plant: return "Potted Plant"
        }
    }

    public var category: String {
        switch self {
        case .cube, .sphere, .cylinder:
            return "Procedural Primitive"
        case .chair, .table:
            return "Compound 3D Furniture"
        case .plant:
            return "Organic Compound 3D"
        }
    }

    public var details: String {
        switch self {
        case .cube:
            return "Geometric precision cube with uniform face lighting and specular shading (0.16m³)."
        case .sphere:
            return "Smooth reflective sphere with specular PBR highlights and true normals (r = 0.10m)."
        case .cylinder:
            return "Rotational symmetry cylinder with planar end caps and smooth wall curvature (0.20m)."
        case .chair:
            return "Architectural chair with 4 structural legs, supportive seat deck, and comfort backrest."
        case .table:
            return "Sturdy surface table with 4 cylindrical posts and broad desktop surface deck."
        case .plant:
            return "Terracotta ceramic planter with organic dark soil, central stem, and clustered green foliage canopy."
        }
    }

    public var specs: String {
        switch self {
        case .cube:
            return "0.16m × 0.16m × 0.16m • Sky Blue PBR Shading"
        case .sphere:
            return "Radius: 0.10m • Ruby Specular PBR"
        case .cylinder:
            return "Radius: 0.08m • Height: 0.20m • Emerald Green PBR"
        case .chair:
            return "Seat: 0.26m • 4 Turned Legs • Charcoal Matte Finish"
        case .table:
            return "Deck: 0.44m × 0.32m • 4 Posts • Walnut Wood Finish"
        case .plant:
            return "Planter Pot + Soil + Stem + Canopy Spheres"
        }
    }

    public var systemIconName: String {
        switch self {
        case .cube: return "cube.fill"
        case .sphere: return "circle.circle.fill"
        case .cylinder: return "cylinder.split.1x2.fill"
        case .chair: return "chair.lounge.fill"
        case .table: return "table.furniture.fill"
        case .plant: return "leaf.fill"
        }
    }
}
