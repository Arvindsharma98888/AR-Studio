import UIKit
import ARKit

/// Modern Home Dashboard for AR Studio iOS.
/// Provides direct navigation to Explore in AR, 3D Object Gallery, How AR Works, and About screens.
public final class HomeViewController: UIViewController {

    private let scrollView = UIScrollView()
    private let contentView = UIView()

    public override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(red: 0.97, green: 0.98, blue: 0.99, alpha: 1.0)
        setupUI()
    }

    public override var preferredStatusBarStyle: UIStatusBarStyle {
        return .lightContent
    }

    private func setupUI() {
        scrollView.translatesAutoresizingMaskIntoConstraints = false
        scrollView.showsVerticalScrollIndicator = false
        view.addSubview(scrollView)

        contentView.translatesAutoresizingMaskIntoConstraints = false
        scrollView.addSubview(contentView)

        // 1. Top Header Banner
        let headerBanner = UIView()
        headerBanner.translatesAutoresizingMaskIntoConstraints = false
        headerBanner.backgroundColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1.0)
        contentView.addSubview(headerBanner)

        let logoImageView = UIImageView(image: UIImage(systemName: "arkit"))
        logoImageView.translatesAutoresizingMaskIntoConstraints = false
        logoImageView.tintColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)
        logoImageView.contentMode = .scaleAspectFit
        headerBanner.addSubview(logoImageView)

        let titleStack = UIStackView()
        titleStack.translatesAutoresizingMaskIntoConstraints = false
        titleStack.axis = .vertical
        titleStack.spacing = 2

        let appTitleLabel = UILabel()
        appTitleLabel.text = "AR Studio"
        appTitleLabel.font = UIFont.systemFont(ofSize: 26, weight: .bold)
        appTitleLabel.textColor = .white

        let appSubtitleLabel = UILabel()
        appSubtitleLabel.text = "Augmented Reality Studio • iOS"
        appSubtitleLabel.font = UIFont.systemFont(ofSize: 13, weight: .regular)
        appSubtitleLabel.textColor = UIColor(red: 0.58, green: 0.64, blue: 0.72, alpha: 1.0)

        titleStack.addArrangedSubview(appTitleLabel)
        titleStack.addArrangedSubview(appSubtitleLabel)
        headerBanner.addSubview(titleStack)

        let versionBadge = UILabel()
        versionBadge.translatesAutoresizingMaskIntoConstraints = false
        versionBadge.text = "ARKit 6"
        versionBadge.font = UIFont.systemFont(ofSize: 11, weight: .bold)
        versionBadge.textColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)
        versionBadge.textAlignment = .center
        versionBadge.backgroundColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 0.15)
        versionBadge.layer.cornerRadius = 8
        versionBadge.clipsToBounds = true
        headerBanner.addSubview(versionBadge)

        let introLabel = UILabel()
        introLabel.translatesAutoresizingMaskIntoConstraints = false
        introLabel.text = "Transform real-world surfaces with interactive 3D spatial computing and Apple ARKit tracking."
        introLabel.font = UIFont.systemFont(ofSize: 14, weight: .regular)
        introLabel.textColor = UIColor(red: 0.80, green: 0.84, blue: 0.88, alpha: 1.0)
        introLabel.numberOfLines = 0
        introLabel.lineBreakMode = .byWordWrapping
        headerBanner.addSubview(introLabel)

        // 2. Main Content Body
        let bodyStack = UIStackView()
        bodyStack.translatesAutoresizingMaskIntoConstraints = false
        bodyStack.axis = .vertical
        bodyStack.spacing = 16
        contentView.addSubview(bodyStack)

        // Hero Card: Explore in AR
        let heroCard = createHeroCard()
        bodyStack.addArrangedSubview(heroCard)

        // Section Title
        let sectionTitle = UILabel()
        sectionTitle.text = "EXPLORE & LEARN"
        sectionTitle.font = UIFont.systemFont(ofSize: 12, weight: .bold)
        sectionTitle.textColor = UIColor(red: 0.39, green: 0.45, blue: 0.55, alpha: 1.0)
        bodyStack.addArrangedSubview(sectionTitle)

        // Card: 3D Object Gallery
        let galleryCard = createNavCard(
            title: "3D Object Gallery",
            subtitle: "Browse 6 procedural models: Cube, Sphere, Cylinder, Chair, Table, Plant",
            systemIcon: "cube.transparent.fill",
            iconColor: UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0),
            action: #selector(handleOpenGallery)
        )
        bodyStack.addArrangedSubview(galleryCard)

        // Card: How AR Works
        let howArCard = createNavCard(
            title: "How AR Works",
            subtitle: "Learn SLAM motion tracking, plane anchors & Apple Silicon VIO",
            systemIcon: "lightbulb.fill",
            iconColor: UIColor(red: 0.96, green: 0.62, blue: 0.04, alpha: 1.0),
            action: #selector(handleOpenHowArWorks)
        )
        bodyStack.addArrangedSubview(howArCard)

        // Card: About
        let aboutCard = createNavCard(
            title: "About",
            subtitle: "Architecture, SceneKit 3D Engine & iOS technical specifications",
            systemIcon: "info.circle.fill",
            iconColor: UIColor(red: 0.06, green: 0.73, blue: 0.51, alpha: 1.0),
            action: #selector(handleOpenAbout)
        )
        bodyStack.addArrangedSubview(aboutCard)

        // Constraints
        NSLayoutConstraint.activate([
            scrollView.topAnchor.constraint(equalTo: view.topAnchor),
            scrollView.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            scrollView.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            scrollView.bottomAnchor.constraint(equalTo: view.bottomAnchor),

            contentView.topAnchor.constraint(equalTo: scrollView.topAnchor),
            contentView.leadingAnchor.constraint(equalTo: scrollView.leadingAnchor),
            contentView.trailingAnchor.constraint(equalTo: scrollView.trailingAnchor),
            contentView.bottomAnchor.constraint(equalTo: scrollView.bottomAnchor),
            contentView.widthAnchor.constraint(equalTo: scrollView.widthAnchor),

            headerBanner.topAnchor.constraint(equalTo: contentView.topAnchor),
            headerBanner.leadingAnchor.constraint(equalTo: contentView.leadingAnchor),
            headerBanner.trailingAnchor.constraint(equalTo: contentView.trailingAnchor),

            logoImageView.topAnchor.constraint(equalTo: headerBanner.safeAreaLayoutGuide.topAnchor, constant: 20),
            logoImageView.leadingAnchor.constraint(equalTo: headerBanner.leadingAnchor, constant: 24),
            logoImageView.widthAnchor.constraint(equalToConstant: 44),
            logoImageView.heightAnchor.constraint(equalToConstant: 44),

            titleStack.leadingAnchor.constraint(equalTo: logoImageView.trailingAnchor, constant: 14),
            titleStack.centerYAnchor.constraint(equalTo: logoImageView.centerYAnchor),

            versionBadge.trailingAnchor.constraint(equalTo: headerBanner.trailingAnchor, constant: -24),
            versionBadge.centerYAnchor.constraint(equalTo: logoImageView.centerYAnchor),
            versionBadge.widthAnchor.constraint(equalToConstant: 62),
            versionBadge.heightAnchor.constraint(equalToConstant: 26),

            introLabel.topAnchor.constraint(equalTo: logoImageView.bottomAnchor, constant: 16),
            introLabel.leadingAnchor.constraint(equalTo: headerBanner.leadingAnchor, constant: 24),
            introLabel.trailingAnchor.constraint(equalTo: headerBanner.trailingAnchor, constant: -24),
            introLabel.bottomAnchor.constraint(equalTo: headerBanner.bottomAnchor, constant: -28),

            bodyStack.topAnchor.constraint(equalTo: headerBanner.bottomAnchor, constant: 20),
            bodyStack.leadingAnchor.constraint(equalTo: contentView.leadingAnchor, constant: 18),
            bodyStack.trailingAnchor.constraint(equalTo: contentView.trailingAnchor, constant: -18),
            bodyStack.bottomAnchor.constraint(equalTo: contentView.bottomAnchor, constant: -30)
        ])
    }

    // MARK: - Hero Card Builder
    private func createHeroCard() -> UIView {
        let card = UIView()
        card.backgroundColor = UIColor(red: 0.12, green: 0.16, blue: 0.23, alpha: 1.0)
        card.layer.cornerRadius = 20
        card.layer.shadowColor = UIColor.black.cgColor
        card.layer.shadowOpacity = 0.12
        card.layer.shadowRadius = 8
        card.layer.shadowOffset = CGSize(width: 0, height: 4)

        let icon = UIImageView(image: UIImage(systemName: "camera.viewfinder"))
        icon.translatesAutoresizingMaskIntoConstraints = false
        icon.tintColor = .white
        icon.contentMode = .scaleAspectFit

        let title = UILabel()
        title.translatesAutoresizingMaskIntoConstraints = false
        title.text = "Live AR Camera"
        title.font = UIFont.systemFont(ofSize: 18, weight: .bold)
        title.textColor = .white

        let subtitle = UILabel()
        subtitle.translatesAutoresizingMaskIntoConstraints = false
        subtitle.text = "Detect horizontal surfaces and place 3D assets"
        subtitle.font = UIFont.systemFont(ofSize: 13, weight: .regular)
        subtitle.textColor = UIColor(red: 0.65, green: 0.70, blue: 0.78, alpha: 1.0)

        let statusBadge = UILabel()
        statusBadge.translatesAutoresizingMaskIntoConstraints = false
        let isARSupported = ARWorldTrackingConfiguration.isSupported
        statusBadge.text = isARSupported ? "ARKit Ready • Hardware Supported" : "ARKit Unavailable"
        statusBadge.font = UIFont.systemFont(ofSize: 12, weight: .bold)
        statusBadge.textColor = isARSupported
            ? UIColor(red: 0.06, green: 0.73, blue: 0.51, alpha: 1.0)
            : UIColor(red: 0.96, green: 0.62, blue: 0.04, alpha: 1.0)
        statusBadge.backgroundColor = isARSupported
            ? UIColor(red: 0.06, green: 0.73, blue: 0.51, alpha: 0.18)
            : UIColor(red: 0.96, green: 0.62, blue: 0.04, alpha: 0.18)
        statusBadge.textAlignment = .center
        statusBadge.layer.cornerRadius = 10
        statusBadge.clipsToBounds = true

        let exploreButton = UIButton(type: .system)
        exploreButton.translatesAutoresizingMaskIntoConstraints = false
        exploreButton.setTitle("Explore in AR", for: .normal)
        exploreButton.setImage(UIImage(systemName: "camera.fill"), for: .normal)
        exploreButton.tintColor = .white
        exploreButton.backgroundColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)
        exploreButton.layer.cornerRadius = 14
        exploreButton.titleLabel?.font = UIFont.systemFont(ofSize: 16, weight: .bold)
        exploreButton.imageEdgeInsets = UIEdgeInsets(top: 0, left: -8, bottom: 0, right: 8)
        exploreButton.addTarget(self, action: #selector(handleExploreInAR), for: .touchUpInside)

        card.addSubview(icon)
        card.addSubview(title)
        card.addSubview(subtitle)
        card.addSubview(statusBadge)
        card.addSubview(exploreButton)

        NSLayoutConstraint.activate([
            icon.topAnchor.constraint(equalTo: card.topAnchor, constant: 20),
            icon.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 20),
            icon.widthAnchor.constraint(equalToConstant: 36),
            icon.heightAnchor.constraint(equalToConstant: 36),

            title.topAnchor.constraint(equalTo: card.topAnchor, constant: 20),
            title.leadingAnchor.constraint(equalTo: icon.trailingAnchor, constant: 12),
            title.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -20),

            subtitle.topAnchor.constraint(equalTo: title.bottomAnchor, constant: 2),
            subtitle.leadingAnchor.constraint(equalTo: icon.trailingAnchor, constant: 12),
            subtitle.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -20),

            statusBadge.topAnchor.constraint(equalTo: subtitle.bottomAnchor, constant: 14),
            statusBadge.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 20),
            statusBadge.widthAnchor.constraint(equalToConstant: 240),
            statusBadge.heightAnchor.constraint(equalToConstant: 28),

            exploreButton.topAnchor.constraint(equalTo: statusBadge.bottomAnchor, constant: 16),
            exploreButton.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 20),
            exploreButton.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -20),
            exploreButton.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -20),
            exploreButton.heightAnchor.constraint(equalToConstant: 50)
        ])

        return card
    }

    // MARK: - Navigation Card Builder
    private func createNavCard(
        title: String,
        subtitle: String,
        systemIcon: String,
        iconColor: UIColor,
        action: Selector
    ) -> UIView {
        let card = UIView()
        card.backgroundColor = .white
        card.layer.cornerRadius = 16
        card.layer.borderWidth = 1
        card.layer.borderColor = UIColor(red: 0.89, green: 0.91, blue: 0.94, alpha: 1.0).cgColor

        let iconContainer = UIView()
        iconContainer.translatesAutoresizingMaskIntoConstraints = false
        iconContainer.backgroundColor = iconColor.withAlphaComponent(0.12)
        iconContainer.layer.cornerRadius = 12

        let icon = UIImageView(image: UIImage(systemName: systemIcon))
        icon.translatesAutoresizingMaskIntoConstraints = false
        icon.tintColor = iconColor
        icon.contentMode = .scaleAspectFit
        iconContainer.addSubview(icon)

        let titleLabel = UILabel()
        titleLabel.translatesAutoresizingMaskIntoConstraints = false
        titleLabel.text = title
        titleLabel.font = UIFont.systemFont(ofSize: 16, weight: .bold)
        titleLabel.textColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1.0)

        let subtitleLabel = UILabel()
        subtitleLabel.translatesAutoresizingMaskIntoConstraints = false
        subtitleLabel.text = subtitle
        subtitleLabel.font = UIFont.systemFont(ofSize: 13, weight: .regular)
        subtitleLabel.textColor = UIColor(red: 0.39, green: 0.45, blue: 0.55, alpha: 1.0)
        subtitleLabel.numberOfLines = 2

        let chevron = UIImageView(image: UIImage(systemName: "chevron.right"))
        chevron.translatesAutoresizingMaskIntoConstraints = false
        chevron.tintColor = UIColor(red: 0.70, green: 0.75, blue: 0.80, alpha: 1.0)
        chevron.contentMode = .scaleAspectFit

        card.addSubview(iconContainer)
        card.addSubview(titleLabel)
        card.addSubview(subtitleLabel)
        card.addSubview(chevron)

        NSLayoutConstraint.activate([
            iconContainer.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 16),
            iconContainer.centerYAnchor.constraint(equalTo: card.centerYAnchor),
            iconContainer.widthAnchor.constraint(equalToConstant: 44),
            iconContainer.heightAnchor.constraint(equalToConstant: 44),

            icon.centerXAnchor.constraint(equalTo: iconContainer.centerXAnchor),
            icon.centerYAnchor.constraint(equalTo: iconContainer.centerYAnchor),
            icon.widthAnchor.constraint(equalToConstant: 22),
            icon.heightAnchor.constraint(equalToConstant: 22),

            titleLabel.topAnchor.constraint(equalTo: card.topAnchor, constant: 16),
            titleLabel.leadingAnchor.constraint(equalTo: iconContainer.trailingAnchor, constant: 14),
            titleLabel.trailingAnchor.constraint(equalTo: chevron.leadingAnchor, constant: -10),

            subtitleLabel.topAnchor.constraint(equalTo: titleLabel.bottomAnchor, constant: 3),
            subtitleLabel.leadingAnchor.constraint(equalTo: iconContainer.trailingAnchor, constant: 14),
            subtitleLabel.trailingAnchor.constraint(equalTo: chevron.leadingAnchor, constant: -10),
            subtitleLabel.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -16),

            chevron.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -16),
            chevron.centerYAnchor.constraint(equalTo: card.centerYAnchor),
            chevron.widthAnchor.constraint(equalToConstant: 14),
            chevron.heightAnchor.constraint(equalToConstant: 14)
        ])

        let tap = UITapGestureRecognizer(target: self, action: action)
        card.addGestureRecognizer(tap)
        card.isUserInteractionEnabled = true

        return card
    }

    // MARK: - Navigation Actions
    @objc private func handleExploreInAR() {
        let arVC = ARViewController()
        navigationController?.pushViewController(arVC, animated: true)
    }

    @objc private func handleOpenGallery() {
        let galleryVC = GalleryViewController()
        navigationController?.pushViewController(galleryVC, animated: true)
    }

    @objc private func handleOpenHowArWorks() {
        let howArVC = HowARWorksViewController()
        navigationController?.pushViewController(howArVC, animated: true)
    }

    @objc private func handleOpenAbout() {
        let aboutVC = AboutViewController()
        navigationController?.pushViewController(aboutVC, animated: true)
    }
}
