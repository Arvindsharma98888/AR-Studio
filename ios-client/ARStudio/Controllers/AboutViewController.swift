import UIKit

/// About View Controller displaying architectural specifications,
/// iOS ARKit technology stack details, and stability features.
public final class AboutViewController: UIViewController {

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
        titleLabel.text = "About"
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
        stackView.spacing = 16
        scrollView.addSubview(stackView)

        // 1. App Identity Card
        let appCard = UIView()
        appCard.backgroundColor = .white
        appCard.layer.cornerRadius = 18
        appCard.layer.borderWidth = 1
        appCard.layer.borderColor = UIColor(red: 0.89, green: 0.91, blue: 0.94, alpha: 1.0).cgColor

        let appIcon = UIImageView(image: UIImage(systemName: "arkit"))
        appIcon.translatesAutoresizingMaskIntoConstraints = false
        appIcon.tintColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)
        appIcon.contentMode = .scaleAspectFit

        let appName = UILabel()
        appName.translatesAutoresizingMaskIntoConstraints = false
        appName.text = "AR Studio (iOS)"
        appName.font = UIFont.systemFont(ofSize: 22, weight: .bold)
        appName.textColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1.0)

        let appVersion = UILabel()
        appVersion.translatesAutoresizingMaskIntoConstraints = false
        appVersion.text = "Version 1.0.0 • Apple ARKit & SceneKit"
        appVersion.font = UIFont.systemFont(ofSize: 13, weight: .regular)
        appVersion.textColor = UIColor(red: 0.39, green: 0.45, blue: 0.55, alpha: 1.0)

        appCard.addSubview(appIcon)
        appCard.addSubview(appName)
        appCard.addSubview(appVersion)

        NSLayoutConstraint.activate([
            appIcon.topAnchor.constraint(equalTo: appCard.topAnchor, constant: 22),
            appIcon.centerXAnchor.constraint(equalTo: appCard.centerXAnchor),
            appIcon.widthAnchor.constraint(equalToConstant: 54),
            appIcon.heightAnchor.constraint(equalToConstant: 54),

            appName.topAnchor.constraint(equalTo: appIcon.bottomAnchor, constant: 12),
            appName.centerXAnchor.constraint(equalTo: appCard.centerXAnchor),

            appVersion.topAnchor.constraint(equalTo: appName.bottomAnchor, constant: 4),
            appVersion.centerXAnchor.constraint(equalTo: appCard.centerXAnchor),
            appVersion.bottomAnchor.constraint(equalTo: appCard.bottomAnchor, constant: -22)
        ])
        stackView.addArrangedSubview(appCard)

        // 2. Technical Stack Card
        let techCard = createInfoCard(
            title: "Technology Stack",
            items: [
                "• Platform: Apple iOS 14.0+ (iPhone & iPad)",
                "• Core Tracking: Apple ARKit (World Tracking, VIO, 6DoF)",
                "• 3D Engine: Apple SceneKit (Physically Based Rendering)",
                "• Language: Swift (Type-safe & crash-resistant)",
                "• User Interface: UIKit with programmatic Auto Layout",
                "• Target Hardware: Apple A9 Bionic and newer (iPhone 6s to 16 Pro)"
            ]
        )
        stackView.addArrangedSubview(techCard)

        // 3. Why iOS Solves Camera & Tracking Stability
        let stabilityCard = createInfoCard(
            title: "Camera Stability on iOS",
            items: [
                "• Zero External APKs: Unlike Android ARCore which requires Google Play Services for AR to be installed, Apple ARKit is built directly into iOS at the kernel level.",
                "• Unified Hardware Pipeline: iOS camera frames feed directly into Apple Neural Engine and Metal GPU shaders at a steady 60 FPS without driver mismatches.",
                "• Native Horizontal Tracking: Dedicated surface regression and raycasting deliver jitter-free surface locks.",
                "• Graceful Session Interruption: Phone calls or switching apps pause and resume tracking safely without crashing."
            ]
        )
        stackView.addArrangedSubview(stabilityCard)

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

    private func createInfoCard(title: String, items: [String]) -> UIView {
        let card = UIView()
        card.backgroundColor = .white
        card.layer.cornerRadius = 18
        card.layer.borderWidth = 1
        card.layer.borderColor = UIColor(red: 0.89, green: 0.91, blue: 0.94, alpha: 1.0).cgColor

        let titleLabel = UILabel()
        titleLabel.translatesAutoresizingMaskIntoConstraints = false
        titleLabel.text = title
        titleLabel.font = UIFont.systemFont(ofSize: 16, weight: .bold)
        titleLabel.textColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1.0)
        card.addSubview(titleLabel)

        let itemsStack = UIStackView()
        itemsStack.translatesAutoresizingMaskIntoConstraints = false
        itemsStack.axis = .vertical
        itemsStack.spacing = 8
        card.addSubview(itemsStack)

        for item in items {
            let itemLabel = UILabel()
            itemLabel.text = item
            itemLabel.font = UIFont.systemFont(ofSize: 13, weight: .regular)
            itemLabel.textColor = UIColor(red: 0.39, green: 0.45, blue: 0.55, alpha: 1.0)
            itemLabel.numberOfLines = 0
            itemsStack.addArrangedSubview(itemLabel)
        }

        NSLayoutConstraint.activate([
            titleLabel.topAnchor.constraint(equalTo: card.topAnchor, constant: 18),
            titleLabel.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 18),
            titleLabel.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -18),

            itemsStack.topAnchor.constraint(equalTo: titleLabel.bottomAnchor, constant: 12),
            itemsStack.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 18),
            itemsStack.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -18),
            itemsStack.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -18)
        ])

        return card
    }

    @objc private func handleBack() {
        navigationController?.popViewController(animated: true)
    }
}
