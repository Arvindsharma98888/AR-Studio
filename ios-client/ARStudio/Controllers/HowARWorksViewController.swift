import UIKit

/// Educational View Controller explaining Apple ARKit engineering principles:
/// SLAM, Visual-Inertial Odometry (VIO), horizontal surface detection, and PBR lighting.
public final class HowARWorksViewController: UIViewController {

    private let scrollView = UIScrollView()
    private let stackView = UIStackView()

    public override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(red: 0.97, green: 0.98, blue: 0.99, alpha: 1.0)
        setupHeader()
        setupContent()
    }

    public override var preferredStatusBarStyle: UIStatusBarStyle {
        return .lightContent
    }

    private func setupHeader() {
        let header = UIView()
        header.translatesAutoresizingMaskIntoConstraints = false
        header.backgroundColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1.0)
        view.addSubview(header)

        let backButton = UIButton(type: .system)
        backButton.translatesAutoresizingMaskIntoConstraints = false
        backButton.setImage(UIImage(systemName: "chevron.left"), for: .normal)
        backButton.tintColor = .white
        backButton.addTarget(self, action: #selector(handleBack), for: .touchUpInside)
        header.addSubview(backButton)

        let titleLabel = UILabel()
        titleLabel.translatesAutoresizingMaskIntoConstraints = false
        titleLabel.text = "How AR Works"
        titleLabel.font = UIFont.systemFont(ofSize: 20, weight: .bold)
        titleLabel.textColor = .white
        header.addSubview(titleLabel)

        NSLayoutConstraint.activate([
            header.topAnchor.constraint(equalTo: view.topAnchor),
            header.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            header.trailingAnchor.constraint(equalTo: view.trailingAnchor),

            backButton.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor, constant: 10),
            backButton.leadingAnchor.constraint(equalTo: header.leadingAnchor, constant: 16),
            backButton.widthAnchor.constraint(equalToConstant: 36),
            backButton.heightAnchor.constraint(equalToConstant: 36),
            backButton.bottomAnchor.constraint(equalTo: header.bottomAnchor, constant: -16),

            titleLabel.centerYAnchor.constraint(equalTo: backButton.centerYAnchor),
            titleLabel.leadingAnchor.constraint(equalTo: backButton.trailingAnchor, constant: 12)
        ])
    }

    private func setupContent() {
        scrollView.translatesAutoresizingMaskIntoConstraints = false
        scrollView.showsVerticalScrollIndicator = false
        view.addSubview(scrollView)

        stackView.translatesAutoresizingMaskIntoConstraints = false
        stackView.axis = .vertical
        stackView.spacing = 14
        scrollView.addSubview(stackView)

        // Banner Card
        let bannerCard = createBannerCard()
        stackView.addArrangedSubview(bannerCard)

        // Topics
        stackView.addArrangedSubview(createTopicCard(
            number: "1",
            title: "Motion Tracking (SLAM & VIO)",
            description: "Visual-Inertial Odometry (VIO) fuses optical feature point tracking from the iPhone camera with high-frequency IMU sensors (accelerometer and gyroscope). Apple Silicon calculates the iPhone's exact 6DoF position (X, Y, Z + Roll, Pitch, Yaw) with millimeter accuracy."
        ))

        stackView.addArrangedSubview(createTopicCard(
            number: "2",
            title: "Horizontal Surface Detection",
            description: "As you point your iPhone, ARKit analyzes clusters of high-contrast visual feature points that lie on common planar planes (floors, desks, tables). ARKit generates an ARPlaneAnchor that adapts and expands as you walk around."
        ))

        stackView.addArrangedSubview(createTopicCard(
            number: "3",
            title: "Anchors & Coordinate Stability",
            description: "Real-world coordinates drift slightly over long sessions. ARKit anchors tie a virtual 3D position to real physical landmarks. When ARKit refines its internal coordinate map, anchored objects automatically stay pinned in place."
        ))

        stackView.addArrangedSubview(createTopicCard(
            number: "4",
            title: "Environmental Lighting & PBR Shading",
            description: "ARKit continuously samples ambient color temperature and spherical intensity from the camera feed. SceneKit uses Physically Based Rendering (PBR) to cast realistic diffuse shadows and specular highlights matching your room."
        ))

        stackView.addArrangedSubview(createTopicCard(
            number: "5",
            title: "Screen Raycasting & Gestures",
            description: "When you tap or drag on the 2D glass screen, ARKit shoots a 3D ray from the camera lens through your finger position into the 3D scene, finding the exact intersection with detected horizontal surfaces."
        ))

        NSLayoutConstraint.activate([
            scrollView.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor, constant: 56),
            scrollView.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 16),
            scrollView.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -16),
            scrollView.bottomAnchor.constraint(equalTo: view.bottomAnchor),

            stackView.topAnchor.constraint(equalTo: scrollView.topAnchor, constant: 16),
            stackView.leadingAnchor.constraint(equalTo: scrollView.leadingAnchor),
            stackView.trailingAnchor.constraint(equalTo: scrollView.trailingAnchor),
            stackView.bottomAnchor.constraint(equalTo: scrollView.bottomAnchor, constant: -24),
            stackView.widthAnchor.constraint(equalTo: scrollView.widthAnchor)
        ])
    }

    private func createBannerCard() -> UIView {
        let card = UIView()
        card.backgroundColor = UIColor(red: 0.12, green: 0.16, blue: 0.23, alpha: 1.0)
        card.layer.cornerRadius = 18

        let title = UILabel()
        title.translatesAutoresizingMaskIntoConstraints = false
        title.text = "The Science of Apple ARKit"
        title.font = UIFont.systemFont(ofSize: 17, weight: .bold)
        title.textColor = .white

        let body = UILabel()
        body.translatesAutoresizingMaskIntoConstraints = false
        body.text = "Apple ARKit combines camera vision, sensory hardware fusion, and SceneKit 3D graphics to deliver stable, jitter-free Augmented Reality."
        body.font = UIFont.systemFont(ofSize: 13, weight: .regular)
        body.textColor = UIColor(red: 0.80, green: 0.84, blue: 0.88, alpha: 1.0)
        body.numberOfLines = 0

        card.addSubview(title)
        card.addSubview(body)

        NSLayoutConstraint.activate([
            title.topAnchor.constraint(equalTo: card.topAnchor, constant: 18),
            title.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 18),
            title.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -18),

            body.topAnchor.constraint(equalTo: title.bottomAnchor, constant: 8),
            body.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 18),
            body.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -18),
            body.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -18)
        ])

        return card
    }

    private func createTopicCard(number: String, title: String, description: String) -> UIView {
        let card = UIView()
        card.backgroundColor = .white
        card.layer.cornerRadius = 16
        card.layer.borderWidth = 1
        card.layer.borderColor = UIColor(red: 0.89, green: 0.91, blue: 0.94, alpha: 1.0).cgColor

        let numberBadge = UILabel()
        numberBadge.translatesAutoresizingMaskIntoConstraints = false
        numberBadge.text = number
        numberBadge.font = UIFont.systemFont(ofSize: 13, weight: .bold)
        numberBadge.textColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)
        numberBadge.textAlignment = .center
        numberBadge.backgroundColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 0.12)
        numberBadge.layer.cornerRadius = 12
        numberBadge.clipsToBounds = true

        let titleLabel = UILabel()
        titleLabel.translatesAutoresizingMaskIntoConstraints = false
        titleLabel.text = title
        titleLabel.font = UIFont.systemFont(ofSize: 15, weight: .bold)
        titleLabel.textColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1.0)

        let descLabel = UILabel()
        descLabel.translatesAutoresizingMaskIntoConstraints = false
        descLabel.text = description
        descLabel.font = UIFont.systemFont(ofSize: 13, weight: .regular)
        descLabel.textColor = UIColor(red: 0.39, green: 0.45, blue: 0.55, alpha: 1.0)
        descLabel.numberOfLines = 0

        card.addSubview(numberBadge)
        card.addSubview(titleLabel)
        card.addSubview(descLabel)

        NSLayoutConstraint.activate([
            numberBadge.topAnchor.constraint(equalTo: card.topAnchor, constant: 16),
            numberBadge.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 16),
            numberBadge.widthAnchor.constraint(equalToConstant: 24),
            numberBadge.heightAnchor.constraint(equalToConstant: 24),

            titleLabel.centerYAnchor.constraint(equalTo: numberBadge.centerYAnchor),
            titleLabel.leadingAnchor.constraint(equalTo: numberBadge.trailingAnchor, constant: 10),
            titleLabel.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -16),

            descLabel.topAnchor.constraint(equalTo: numberBadge.bottomAnchor, constant: 10),
            descLabel.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 16),
            descLabel.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -16),
            descLabel.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -16)
        ])

        return card
    }

    @objc private func handleBack() {
        navigationController?.popViewController(animated: true)
    }
}
