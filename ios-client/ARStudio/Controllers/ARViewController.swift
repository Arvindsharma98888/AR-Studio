import UIKit
import SceneKit
import ARKit
import AVFoundation

/// AR Camera View Controller for AR Studio iOS.
/// Provides live camera feed via ARKit, horizontal plane detection,
/// procedural 3D model placement, multi-touch gestures (drag, pinch, rotate),
/// selection controls, and comprehensive lifecycle error handling.
public final class ARViewController: UIViewController, ARSCNViewDelegate, ARSessionDelegate, UIGestureRecognizerDelegate {

    // MARK: - Properties
    public var preselectedObjectType: ARObjectType?

    private var sceneView: ARSCNView!
    private let planeManager = ARPlaneManager()

    private var currentObjectType: ARObjectType = .cube
    private var placedObjects: [SCNNode] = []
    private var selectedObjectNode: SCNNode?

    private var isSurfaceDetected: Bool = false
    private var initialPinchScale: Float = 1.0

    // MARK: - UI Elements
    private let topGlassBar = UIView()
    private let backButton = UIButton(type: .system)
    private let surfaceStatusBadge = UILabel()
    private let togglePlanesButton = UIButton(type: .system)
    private let helpButton = UIButton(type: .system)
    private let resetSceneButton = UIButton(type: .system)

    private let scanInstructionBanner = UIView()
    private let scanInstructionIcon = UIImageView()
    private let scanInstructionLabel = UILabel()

    private let selectionCard = UIView()
    private let selectedIconImageView = UIImageView()
    private let selectedNameLabel = UILabel()
    private let selectedGestureHintsLabel = UILabel()
    private let deleteButton = UIButton(type: .system)

    private let bottomCarouselContainer = UIView()
    private let carouselScrollView = UIScrollView()
    private let carouselStackView = UIStackView()
    private let placedCountLabel = UILabel()
    private var carouselItemViews: [ARObjectType: UIView] = [:]

    // MARK: - Lifecycle
    public override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black

        if let preselected = preselectedObjectType {
            currentObjectType = preselected
        }

        setupSceneView()
        setupUI()
        setupGestureRecognizers()
        setupCarousel()
    }

    public override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        ensureCameraPermissionAndStartSession()
    }

    public override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        sceneView.session.pause()
    }

    public override var preferredStatusBarStyle: UIStatusBarStyle {
        return .lightContent
    }

    // MARK: - Setup SceneView
    private func setupSceneView() {
        sceneView = ARSCNView(frame: view.bounds)
        sceneView.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        sceneView.delegate = self
        sceneView.session.delegate = self
        sceneView.autoenablesDefaultLighting = true
        sceneView.automaticallyUpdatesLighting = true
        view.addSubview(sceneView)
    }

    private func startARSession() {
        guard ARWorldTrackingConfiguration.isSupported else {
            showCompatibilityAlert()
            return
        }

        let configuration = ARWorldTrackingConfiguration()
        configuration.planeDetection = [.horizontal]
        configuration.environmentTexturing = .automatic
        configuration.isLightEstimationEnabled = true

        sceneView.session.run(configuration, options: [.resetTracking, .removeExistingAnchors])
    }

    private func ensureCameraPermissionAndStartSession() {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            startARSession()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
                DispatchQueue.main.async {
                    if granted {
                        self?.startARSession()
                    } else {
                        self?.showCameraPermissionDeniedAlert()
                    }
                }
            }
        case .denied, .restricted:
            showCameraPermissionDeniedAlert()
        @unknown default:
            break
        }
    }

    // MARK: - Setup UI Elements
    private func setupUI() {
        // Top Glass Bar
        topGlassBar.translatesAutoresizingMaskIntoConstraints = false
        topGlassBar.backgroundColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 0.85)
        topGlassBar.layer.cornerRadius = 20
        topGlassBar.layer.borderWidth = 1
        topGlassBar.layer.borderColor = UIColor.white.withAlphaComponent(0.2).cgColor
        topGlassBar.clipsToBounds = true
        view.addSubview(topGlassBar)

        // Back Button
        backButton.translatesAutoresizingMaskIntoConstraints = false
        backButton.setImage(UIImage(systemName: "chevron.left"), for: .normal)
        backButton.tintColor = .white
        backButton.addTarget(self, action: #selector(handleBack), for: .touchUpInside)
        topGlassBar.addSubview(backButton)

        // Surface Status Badge
        surfaceStatusBadge.translatesAutoresizingMaskIntoConstraints = false
        surfaceStatusBadge.text = "Searching for surfaces…"
        surfaceStatusBadge.font = UIFont.systemFont(ofSize: 12, weight: .bold)
        surfaceStatusBadge.textColor = UIColor(red: 0.96, green: 0.62, blue: 0.04, alpha: 1.0)
        surfaceStatusBadge.textAlignment = .center
        surfaceStatusBadge.backgroundColor = UIColor(red: 0.96, green: 0.62, blue: 0.04, alpha: 0.20)
        surfaceStatusBadge.layer.cornerRadius = 10
        surfaceStatusBadge.layer.borderWidth = 1
        surfaceStatusBadge.layer.borderColor = UIColor(red: 0.96, green: 0.62, blue: 0.04, alpha: 0.6).cgColor
        surfaceStatusBadge.clipsToBounds = true
        topGlassBar.addSubview(surfaceStatusBadge)

        // Toggle Planes Button
        togglePlanesButton.translatesAutoresizingMaskIntoConstraints = false
        togglePlanesButton.setImage(UIImage(systemName: "grid"), for: .normal)
        togglePlanesButton.tintColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)
        togglePlanesButton.addTarget(self, action: #selector(handleTogglePlanes), for: .touchUpInside)
        topGlassBar.addSubview(togglePlanesButton)

        // Help Button
        helpButton.translatesAutoresizingMaskIntoConstraints = false
        helpButton.setImage(UIImage(systemName: "questionmark.circle"), for: .normal)
        helpButton.tintColor = .white
        helpButton.addTarget(self, action: #selector(handleHelp), for: .touchUpInside)
        topGlassBar.addSubview(helpButton)

        // Reset Scene Button
        resetSceneButton.translatesAutoresizingMaskIntoConstraints = false
        resetSceneButton.setImage(UIImage(systemName: "arrow.counterclockwise"), for: .normal)
        resetSceneButton.tintColor = .white
        resetSceneButton.addTarget(self, action: #selector(handleResetScene), for: .touchUpInside)
        topGlassBar.addSubview(resetSceneButton)

        // Scanning Guidance Banner
        scanInstructionBanner.translatesAutoresizingMaskIntoConstraints = false
        scanInstructionBanner.backgroundColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 0.85)
        scanInstructionBanner.layer.cornerRadius = 16
        scanInstructionBanner.layer.borderWidth = 1
        scanInstructionBanner.layer.borderColor = UIColor.white.withAlphaComponent(0.15).cgColor
        scanInstructionBanner.clipsToBounds = true
        view.addSubview(scanInstructionBanner)

        scanInstructionIcon.translatesAutoresizingMaskIntoConstraints = false
        scanInstructionIcon.image = UIImage(systemName: "viewfinder")
        scanInstructionIcon.tintColor = UIColor(red: 0.96, green: 0.62, blue: 0.04, alpha: 1.0)
        scanInstructionBanner.addSubview(scanInstructionIcon)

        scanInstructionLabel.translatesAutoresizingMaskIntoConstraints = false
        scanInstructionLabel.text = "Move your iPhone slowly across flat surfaces"
        scanInstructionLabel.font = UIFont.systemFont(ofSize: 13, weight: .medium)
        scanInstructionLabel.textColor = .white
        scanInstructionBanner.addSubview(scanInstructionLabel)

        // Active Selection Card
        selectionCard.translatesAutoresizingMaskIntoConstraints = false
        selectionCard.backgroundColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 0.90)
        selectionCard.layer.cornerRadius = 18
        selectionCard.layer.borderWidth = 1
        selectionCard.layer.borderColor = UIColor.white.withAlphaComponent(0.2).cgColor
        selectionCard.isHidden = true
        view.addSubview(selectionCard)

        selectedIconImageView.translatesAutoresizingMaskIntoConstraints = false
        selectedIconImageView.tintColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)
        selectedIconImageView.contentMode = .scaleAspectFit
        selectionCard.addSubview(selectedIconImageView)

        selectedNameLabel.translatesAutoresizingMaskIntoConstraints = false
        selectedNameLabel.font = UIFont.systemFont(ofSize: 14, weight: .bold)
        selectedNameLabel.textColor = .white
        selectionCard.addSubview(selectedNameLabel)

        selectedGestureHintsLabel.translatesAutoresizingMaskIntoConstraints = false
        selectedGestureHintsLabel.font = UIFont.systemFont(ofSize: 11, weight: .regular)
        selectedGestureHintsLabel.textColor = UIColor(white: 0.75, alpha: 1.0)
        selectedGestureHintsLabel.text = "1-finger drag • 2-finger pinch/rotate"
        selectionCard.addSubview(selectedGestureHintsLabel)

        deleteButton.translatesAutoresizingMaskIntoConstraints = false
        deleteButton.setTitle("Delete", for: .normal)
        deleteButton.setImage(UIImage(systemName: "trash.fill"), for: .normal)
        deleteButton.tintColor = .white
        deleteButton.backgroundColor = UIColor(red: 0.93, green: 0.27, blue: 0.27, alpha: 1.0)
        deleteButton.layer.cornerRadius = 10
        deleteButton.titleLabel?.font = UIFont.systemFont(ofSize: 12, weight: .bold)
        deleteButton.contentEdgeInsets = UIEdgeInsets(top: 6, left: 10, bottom: 6, right: 10)
        deleteButton.addTarget(self, action: #selector(handleDeleteSelected), for: .touchUpInside)
        selectionCard.addSubview(deleteButton)

        // Bottom Carousel Container
        bottomCarouselContainer.translatesAutoresizingMaskIntoConstraints = false
        bottomCarouselContainer.backgroundColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 0.88)
        bottomCarouselContainer.layer.cornerRadius = 20
        bottomCarouselContainer.layer.borderWidth = 1
        bottomCarouselContainer.layer.borderColor = UIColor.white.withAlphaComponent(0.2).cgColor
        view.addSubview(bottomCarouselContainer)

        let carouselHeaderStack = UIStackView()
        carouselHeaderStack.translatesAutoresizingMaskIntoConstraints = false
        carouselHeaderStack.axis = .horizontal
        carouselHeaderStack.distribution = .equalSpacing

        let promptLabel = UILabel()
        promptLabel.text = "Select 3D Object to Place"
        promptLabel.font = UIFont.systemFont(ofSize: 12, weight: .bold)
        promptLabel.textColor = UIColor(white: 0.7, alpha: 1.0)

        placedCountLabel.text = "Placed: 0"
        placedCountLabel.font = UIFont.systemFont(ofSize: 12, weight: .bold)
        placedCountLabel.textColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)

        carouselHeaderStack.addArrangedSubview(promptLabel)
        carouselHeaderStack.addArrangedSubview(placedCountLabel)
        bottomCarouselContainer.addSubview(carouselHeaderStack)

        carouselScrollView.translatesAutoresizingMaskIntoConstraints = false
        carouselScrollView.showsHorizontalScrollIndicator = false
        bottomCarouselContainer.addSubview(carouselScrollView)

        carouselStackView.translatesAutoresizingMaskIntoConstraints = false
        carouselStackView.axis = .horizontal
        carouselStackView.spacing = 10
        carouselScrollView.addSubview(carouselStackView)

        // Layout Constraints
        NSLayoutConstraint.activate([
            // Top Bar
            topGlassBar.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor, constant: 10),
            topGlassBar.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 14),
            topGlassBar.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -14),
            topGlassBar.heightAnchor.constraint(equalToConstant: 52),

            backButton.leadingAnchor.constraint(equalTo: topGlassBar.leadingAnchor, constant: 8),
            backButton.centerYAnchor.constraint(equalTo: topGlassBar.centerYAnchor),
            backButton.widthAnchor.constraint(equalToConstant: 36),
            backButton.heightAnchor.constraint(equalToConstant: 36),

            surfaceStatusBadge.leadingAnchor.constraint(equalTo: backButton.trailingAnchor, constant: 6),
            surfaceStatusBadge.centerYAnchor.constraint(equalTo: topGlassBar.centerYAnchor),
            surfaceStatusBadge.heightAnchor.constraint(equalToConstant: 28),

            togglePlanesButton.leadingAnchor.constraint(equalTo: surfaceStatusBadge.trailingAnchor, constant: 6),
            togglePlanesButton.centerYAnchor.constraint(equalTo: topGlassBar.centerYAnchor),
            togglePlanesButton.widthAnchor.constraint(equalToConstant: 34),

            helpButton.leadingAnchor.constraint(equalTo: togglePlanesButton.trailingAnchor, constant: 4),
            helpButton.centerYAnchor.constraint(equalTo: topGlassBar.centerYAnchor),
            helpButton.widthAnchor.constraint(equalToConstant: 34),

            resetSceneButton.leadingAnchor.constraint(equalTo: helpButton.trailingAnchor, constant: 4),
            resetSceneButton.trailingAnchor.constraint(equalTo: topGlassBar.trailingAnchor, constant: -8),
            resetSceneButton.centerYAnchor.constraint(equalTo: topGlassBar.centerYAnchor),
            resetSceneButton.widthAnchor.constraint(equalToConstant: 34),

            // Scan Guidance Banner
            scanInstructionBanner.topAnchor.constraint(equalTo: topGlassBar.bottomAnchor, constant: 14),
            scanInstructionBanner.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            scanInstructionBanner.leadingAnchor.constraint(greaterThanOrEqualTo: view.leadingAnchor, constant: 20),
            scanInstructionBanner.trailingAnchor.constraint(lessThanOrEqualTo: view.trailingAnchor, constant: -20),
            scanInstructionBanner.heightAnchor.constraint(equalToConstant: 38),

            scanInstructionIcon.leadingAnchor.constraint(equalTo: scanInstructionBanner.leadingAnchor, constant: 12),
            scanInstructionIcon.centerYAnchor.constraint(equalTo: scanInstructionBanner.centerYAnchor),
            scanInstructionIcon.widthAnchor.constraint(equalToConstant: 18),
            scanInstructionIcon.heightAnchor.constraint(equalToConstant: 18),

            scanInstructionLabel.leadingAnchor.constraint(equalTo: scanInstructionIcon.trailingAnchor, constant: 8),
            scanInstructionLabel.trailingAnchor.constraint(equalTo: scanInstructionBanner.trailingAnchor, constant: -14),
            scanInstructionLabel.centerYAnchor.constraint(equalTo: scanInstructionBanner.centerYAnchor),

            // Selection Card
            selectionCard.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 16),
            selectionCard.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -16),
            selectionCard.bottomAnchor.constraint(equalTo: bottomCarouselContainer.topAnchor, constant: -12),
            selectionCard.heightAnchor.constraint(equalToConstant: 64),

            selectedIconImageView.leadingAnchor.constraint(equalTo: selectionCard.leadingAnchor, constant: 14),
            selectedIconImageView.centerYAnchor.constraint(equalTo: selectionCard.centerYAnchor),
            selectedIconImageView.widthAnchor.constraint(equalToConstant: 32),
            selectedIconImageView.heightAnchor.constraint(equalToConstant: 32),

            selectedNameLabel.leadingAnchor.constraint(equalTo: selectedIconImageView.trailingAnchor, constant: 10),
            selectedNameLabel.topAnchor.constraint(equalTo: selectionCard.topAnchor, constant: 12),

            selectedGestureHintsLabel.leadingAnchor.constraint(equalTo: selectedIconImageView.trailingAnchor, constant: 10),
            selectedGestureHintsLabel.topAnchor.constraint(equalTo: selectedNameLabel.bottomAnchor, constant: 2),

            deleteButton.trailingAnchor.constraint(equalTo: selectionCard.trailingAnchor, constant: -12),
            deleteButton.centerYAnchor.constraint(equalTo: selectionCard.centerYAnchor),

            // Bottom Carousel
            bottomCarouselContainer.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 12),
            bottomCarouselContainer.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -12),
            bottomCarouselContainer.bottomAnchor.constraint(equalTo: view.safeAreaLayoutGuide.bottomAnchor, constant: -10),
            bottomCarouselContainer.heightAnchor.constraint(equalToConstant: 124),

            carouselHeaderStack.topAnchor.constraint(equalTo: bottomCarouselContainer.topAnchor, constant: 10),
            carouselHeaderStack.leadingAnchor.constraint(equalTo: bottomCarouselContainer.leadingAnchor, constant: 14),
            carouselHeaderStack.trailingAnchor.constraint(equalTo: bottomCarouselContainer.trailingAnchor, constant: -14),

            carouselScrollView.topAnchor.constraint(equalTo: carouselHeaderStack.bottomAnchor, constant: 8),
            carouselScrollView.leadingAnchor.constraint(equalTo: bottomCarouselContainer.leadingAnchor, constant: 10),
            carouselScrollView.trailingAnchor.constraint(equalTo: bottomCarouselContainer.trailingAnchor, constant: -10),
            carouselScrollView.bottomAnchor.constraint(equalTo: bottomCarouselContainer.bottomAnchor, constant: -10),

            carouselStackView.topAnchor.constraint(equalTo: carouselScrollView.topAnchor),
            carouselStackView.leadingAnchor.constraint(equalTo: carouselScrollView.leadingAnchor),
            carouselStackView.trailingAnchor.constraint(equalTo: carouselScrollView.trailingAnchor),
            carouselStackView.bottomAnchor.constraint(equalTo: carouselScrollView.bottomAnchor),
            carouselStackView.heightAnchor.constraint(equalTo: carouselScrollView.heightAnchor)
        ])
    }

    // MARK: - Setup Carousel
    private func setupCarousel() {
        carouselStackView.arrangedSubviews.forEach { $0.removeFromSuperview() }
        carouselItemViews.removeAll()

        for type in ARObjectType.allCases {
            let itemCard = UIView()
            itemCard.translatesAutoresizingMaskIntoConstraints = false
            itemCard.layer.cornerRadius = 14
            itemCard.layer.borderWidth = 1.5
            itemCard.clipsToBounds = true

            let stack = UIStackView()
            stack.translatesAutoresizingMaskIntoConstraints = false
            stack.axis = .vertical
            stack.alignment = .center
            stack.spacing = 4

            let iconView = UIImageView(image: UIImage(systemName: type.systemIconName))
            iconView.translatesAutoresizingMaskIntoConstraints = false
            iconView.contentMode = .scaleAspectFit
            iconView.heightAnchor.constraint(equalToConstant: 26).isActive = true
            iconView.widthAnchor.constraint(equalToConstant: 26).isActive = true

            let nameLabel = UILabel()
            nameLabel.text = type.displayName.replacingOccurrences(of: "3D ", with: "")
            nameLabel.font = UIFont.systemFont(ofSize: 11, weight: .bold)
            nameLabel.textColor = .white

            stack.addArrangedSubview(iconView)
            stack.addArrangedSubview(nameLabel)
            itemCard.addSubview(stack)

            NSLayoutConstraint.activate([
                itemCard.widthAnchor.constraint(equalToConstant: 72),
                itemCard.heightAnchor.constraint(equalToConstant: 68),
                stack.centerXAnchor.constraint(equalTo: itemCard.centerXAnchor),
                stack.centerYAnchor.constraint(equalTo: itemCard.centerYAnchor)
            ])

            let tap = UITapGestureRecognizer(target: self, action: #selector(handleCarouselItemTapped(_:)))
            itemCard.addGestureRecognizer(tap)
            itemCard.tag = ARObjectType.allCases.firstIndex(of: type) ?? 0

            carouselStackView.addArrangedSubview(itemCard)
            carouselItemViews[type] = itemCard
        }

        updateCarouselSelection()
    }

    @objc private func handleCarouselItemTapped(_ sender: UITapGestureRecognizer) {
        guard let view = sender.view, view.tag < ARObjectType.allCases.count else { return }
        currentObjectType = ARObjectType.allCases[view.tag]
        updateCarouselSelection()
    }

    private func updateCarouselSelection() {
        for (type, view) in carouselItemViews {
            let isSelected = (type == currentObjectType)
            view.backgroundColor = isSelected
                ? UIColor(red: 0.12, green: 0.16, blue: 0.23, alpha: 1.0)
                : UIColor.white.withAlphaComponent(0.06)
            view.layer.borderColor = isSelected
                ? UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0).cgColor
                : UIColor.white.withAlphaComponent(0.15).cgColor

            if let stack = view.subviews.first as? UIStackView,
               let icon = stack.arrangedSubviews.first as? UIImageView {
                icon.tintColor = isSelected
                    ? UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)
                    : UIColor(white: 0.65, alpha: 1.0)
            }
        }
    }

    // MARK: - Gesture Recognizers
    private func setupGestureRecognizers() {
        // Tap: Place new object OR select existing object
        let tapGesture = UITapGestureRecognizer(target: self, action: #selector(handleTap(_:)))
        tapGesture.delegate = self
        sceneView.addGestureRecognizer(tapGesture)

        // Pan: 1-finger move selected object along detected surface (avoids conflict with 2-finger pinch/rotate)
        let panGesture = UIPanGestureRecognizer(target: self, action: #selector(handlePan(_:)))
        panGesture.maximumNumberOfTouches = 1
        panGesture.delegate = self
        sceneView.addGestureRecognizer(panGesture)

        // Pinch: Resize selected object
        let pinchGesture = UIPinchGestureRecognizer(target: self, action: #selector(handlePinch(_:)))
        pinchGesture.delegate = self
        sceneView.addGestureRecognizer(pinchGesture)

        // Rotation: Rotate selected object
        let rotateGesture = UIRotationGestureRecognizer(target: self, action: #selector(handleRotation(_:)))
        rotateGesture.delegate = self
        sceneView.addGestureRecognizer(rotateGesture)
    }

    public func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
        // Prevent AR scene gestures from firing when user taps HUD overlays
        let hudViews = [topGlassBar, scanInstructionBanner, selectionCard, bottomCarouselContainer]
        for hud in hudViews where !hud.isHidden {
            if hud.bounds.contains(touch.location(in: hud)) {
                return false
            }
        }
        return true
    }

    public func gestureRecognizer(
        _ gestureRecognizer: UIGestureRecognizer,
        shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer
    ) -> Bool {
        // Only allow simultaneous 2-finger pinch and rotation (keep 1-finger pan isolated)
        let isPinchOrRotateA = gestureRecognizer is UIPinchGestureRecognizer || gestureRecognizer is UIRotationGestureRecognizer
        let isPinchOrRotateB = otherGestureRecognizer is UIPinchGestureRecognizer || otherGestureRecognizer is UIRotationGestureRecognizer
        return isPinchOrRotateA && isPinchOrRotateB
    }

    // MARK: - Tap Interaction (Placement & Selection)
    @objc private func handleTap(_ gesture: UITapGestureRecognizer) {
        let touchLocation = gesture.location(in: sceneView)

        // 1. Check if user tapped an existing placed object to select it
        let hitResults = sceneView.hitTest(touchLocation, options: [
            SCNHitTestOption.searchMode: SCNHitTestSearchMode.all.rawValue
        ])

        if let hit = hitResults.first(where: { isPlacedObjectNode($0.node) }) {
            let rootNode = getRootPlacedNode(for: hit.node)
            selectNode(rootNode)
            return
        }

        // 2. Otherwise, raycast against detected horizontal surfaces to place the selected object
        let raycastQuery = sceneView.raycastQuery(
            from: touchLocation,
            allowing: .estimatedPlane,
            alignment: .horizontal
        )

        guard let query = raycastQuery else { return }
        let results = sceneView.session.raycast(query)

        guard let firstResult = results.first else {
            showToast("Tap on detected plane dots to place object")
            return
        }

        placeObject(at: firstResult.worldTransform)
    }

    private func placeObject(at transform: simd_float4x4) {
        let modelNode = ObjectGeometryFactory.shared.createNode(for: currentObjectType)

        // Position model in 3D world space
        modelNode.simdTransform = transform

        // Add to scene graph
        sceneView.scene.rootNode.addChildNode(modelNode)
        placedObjects.append(modelNode)
        updatePlacedCount()

        // Automatically select the newly placed object
        selectNode(modelNode)

        // Haptic feedback
        let feedback = UIImpactFeedbackGenerator(style: .medium)
        feedback.impactOccurred()
    }

    // MARK: - Node Selection
    private func selectNode(_ node: SCNNode?) {
        selectedObjectNode = node

        guard let node = node, let typeName = node.name, let type = ARObjectType(rawValue: typeName) else {
            selectionCard.isHidden = true
            return
        }

        selectionCard.isHidden = false
        selectedIconImageView.image = UIImage(systemName: type.systemIconName)
        selectedNameLabel.text = "Selected: \(type.displayName)"

        // Subtle pop animation
        selectionCard.transform = CGAffineTransform(scaleX: 0.95, y: 0.95)
        UIView.animate(withDuration: 0.2) {
            self.selectionCard.transform = .identity
        }
    }

    private func isPlacedObjectNode(_ node: SCNNode) -> Bool {
        return getRootPlacedNode(for: node) != nil
    }

    private func getRootPlacedNode(for node: SCNNode) -> SCNNode? {
        var current: SCNNode? = node
        while let n = current {
            if placedObjects.contains(n) {
                return n
            }
            current = n.parent
        }
        return nil
    }

    // MARK: - Gestures: Pan / Move
    @objc private func handlePan(_ gesture: UIPanGestureRecognizer) {
        guard let selected = selectedObjectNode else { return }
        let touchLocation = gesture.location(in: sceneView)

        let query = sceneView.raycastQuery(
            from: touchLocation,
            allowing: .estimatedPlane,
            alignment: .horizontal
        )

        guard let q = query, let result = sceneView.session.raycast(q).first else { return }

        // Update only world translation so scale and user Y-rotation stay intact without tilt glitches
        let col3 = result.worldTransform.columns.3
        selected.simdWorldPosition = SIMD3<Float>(col3.x, col3.y, col3.z)
    }

    // MARK: - Gestures: Pinch / Resize
    @objc private func handlePinch(_ gesture: UIPinchGestureRecognizer) {
        guard let selected = selectedObjectNode else { return }

        switch gesture.state {
        case .began:
            initialPinchScale = selected.scale.x
        case .changed:
            var newScale = initialPinchScale * Float(gesture.scale)
            // Clamp scale between 0.2x and 3.5x
            newScale = max(0.2, min(3.5, newScale))
            selected.scale = SCNVector3(newScale, newScale, newScale)
        default:
            break
        }
    }

    // MARK: - Gestures: Rotate
    @objc private func handleRotation(_ gesture: UIRotationGestureRecognizer) {
        guard let selected = selectedObjectNode else { return }
        selected.eulerAngles.y -= Float(gesture.rotation)
        gesture.rotation = 0
    }

    // MARK: - Action Handlers
    @objc private func handleDeleteSelected() {
        guard let selected = selectedObjectNode else { return }

        selected.removeFromParentNode()
        placedObjects.removeAll { $0 == selected }
        selectNode(nil)
        updatePlacedCount()

        showToast("Object deleted")
    }

    @objc private func handleResetScene() {
        guard !placedObjects.isEmpty else {
            showToast("Scene is already empty")
            return
        }

        let alert = UIAlertController(
            title: "Reset Scene",
            message: "Remove all \(placedObjects.count) placed 3D objects from the AR scene?",
            preferredStyle: .alert
        )

        alert.addAction(UIAlertAction(title: "Reset All", style: .destructive, handler: { [weak self] _ in
            guard let self = self else { return }
            for node in self.placedObjects {
                node.removeFromParentNode()
            }
            self.placedObjects.removeAll()
            self.selectNode(nil)
            self.updatePlacedCount()
            self.showToast("Scene cleared")
        }))

        alert.addAction(UIAlertAction(title: "Cancel", style: .cancel))
        present(alert, animated: true)
    }

    @objc private func handleTogglePlanes() {
        planeManager.isGridVisible.toggle()
        togglePlanesButton.tintColor = planeManager.isGridVisible
            ? UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)
            : UIColor(white: 0.6, alpha: 1.0)
        showToast("Plane Grid: \(planeManager.isGridVisible ? "Visible" : "Hidden")")
    }

    @objc private func handleHelp() {
        let alert = UIAlertController(
            title: "AR Studio Guide",
            message: """
            How to use Augmented Reality on iOS:

            1. Scan Surfaces: Move iPhone slowly over flat desks, tables, or floors under normal lighting.
            2. Plane Grid: Cyan grid indicates tracked horizontal surfaces.
            3. Place Objects: Tap any 3D asset from the bottom carousel, then tap the surface to place it.
            4. Move: Drag an object with 1 finger across the surface.
            5. Resize: Pinch in or out with 2 fingers to scale.
            6. Rotate: Twist with 2 fingers to rotate.
            7. Delete: Tap an object to show the delete card, or tap Reset in the top bar.
            """,
            preferredStyle: .alert
        )
        alert.addAction(UIAlertAction(title: "Got It", style: .default))
        present(alert, animated: true)
    }

    @objc private func handleBack() {
        navigationController?.popViewController(animated: true)
    }

    private func updatePlacedCount() {
        placedCountLabel.text = "Placed: \(placedObjects.count)"
    }

    private func showToast(_ message: String) {
        let toast = UILabel()
        toast.text = message
        toast.textColor = .white
        toast.font = UIFont.systemFont(ofSize: 13, weight: .semibold)
        toast.textAlignment = .center
        toast.backgroundColor = UIColor(white: 0.1, alpha: 0.9)
        toast.layer.cornerRadius = 14
        toast.clipsToBounds = true
        toast.translatesAutoresizingMaskIntoConstraints = false

        view.addSubview(toast)
        NSLayoutConstraint.activate([
            toast.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            toast.bottomAnchor.constraint(equalTo: selectionCard.isHidden ? bottomCarouselContainer.topAnchor : selectionCard.topAnchor, constant: -12),
            toast.heightAnchor.constraint(equalToConstant: 32),
            toast.widthAnchor.constraint(greaterThanOrEqualToConstant: 180)
        ])

        toast.alpha = 0
        UIView.animate(withDuration: 0.25, animations: { toast.alpha = 1 }) { _ in
            UIView.animate(withDuration: 0.3, delay: 1.5, options: [], animations: {
                toast.alpha = 0
            }) { _ in
                toast.removeFromSuperview()
            }
        }
    }

    // MARK: - ARSCNViewDelegate
    public func renderer(_ renderer: SCNSceneRenderer, didAdd node: SCNNode, for anchor: ARAnchor) {
        guard let planeAnchor = anchor as? ARPlaneAnchor else { return }
        planeManager.addPlane(for: planeAnchor, on: node, in: sceneView)

        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            if !self.isSurfaceDetected {
                self.isSurfaceDetected = true
                self.surfaceStatusBadge.text = "Surface Detected • Ready"
                self.surfaceStatusBadge.textColor = UIColor(red: 0.06, green: 0.73, blue: 0.51, alpha: 1.0)
                self.surfaceStatusBadge.backgroundColor = UIColor(red: 0.06, green: 0.73, blue: 0.51, alpha: 0.20)
                self.surfaceStatusBadge.layer.borderColor = UIColor(red: 0.06, green: 0.73, blue: 0.51, alpha: 0.6).cgColor

                self.scanInstructionLabel.text = "Surface Detected • Tap plane to place \(self.currentObjectType.displayName)"
                self.scanInstructionIcon.tintColor = UIColor(red: 0.06, green: 0.73, blue: 0.51, alpha: 1.0)
            }
        }
    }

    public func renderer(_ renderer: SCNSceneRenderer, didUpdate node: SCNNode, for anchor: ARAnchor) {
        guard let planeAnchor = anchor as? ARPlaneAnchor else { return }
        planeManager.updatePlane(for: planeAnchor)
    }

    public func renderer(_ renderer: SCNSceneRenderer, didRemove node: SCNNode, for anchor: ARAnchor) {
        guard let planeAnchor = anchor as? ARPlaneAnchor else { return }
        planeManager.removePlane(for: planeAnchor)
    }

    // MARK: - ARSessionDelegate Lifecycle & Error Handling
    public func session(_ session: ARSession, didFailWithError error: Error) {
        DispatchQueue.main.async { [weak self] in
            let alert = UIAlertController(
                title: "AR Tracking Notice",
                message: "ARKit session encountered a tracking notice: \(error.localizedDescription)",
                preferredStyle: .alert
            )
            alert.addAction(UIAlertAction(title: "OK", style: .default))
            self?.present(alert, animated: true)
        }
    }

    public func sessionWasInterrupted(_ session: ARSession) {
        scanInstructionLabel.text = "AR Session Interrupted (e.g. phone call or background)"
    }

    public func sessionInterruptionEnded(_ session: ARSession) {
        scanInstructionLabel.text = "Resuming AR tracking…"
        startARSession()
    }

    private func showCompatibilityAlert() {
        let alert = UIAlertController(
            title: "ARKit Unsupported",
            message: "ARKit requires an iOS device with an A9 chip or later (iPhone 6s or newer).",
            preferredStyle: .alert
        )
        alert.addAction(UIAlertAction(title: "OK", style: .default) { [weak self] _ in
            self?.handleBack()
        })
        present(alert, animated: true)
    }

    private func showCameraPermissionDeniedAlert() {
        let alert = UIAlertController(
            title: "Camera Permission Needed",
            message: "AR Studio requires camera access to track real-world horizontal surfaces and display 3D spatial models. Please enable Camera in Settings.",
            preferredStyle: .alert
        )
        alert.addAction(UIAlertAction(title: "Open Settings", style: .default) { _ in
            if let settingsURL = URL(string: UIApplication.openSettingsURLString) {
                UIApplication.shared.open(settingsURL)
            }
        })
        alert.addAction(UIAlertAction(title: "Cancel", style: .cancel) { [weak self] _ in
            self?.handleBack()
        })
        present(alert, animated: true)
    }
}
