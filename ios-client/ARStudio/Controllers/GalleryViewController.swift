import UIKit

/// 3D Object Gallery View Controller for AR Studio iOS.
/// Presents interactive catalog of all procedural 3D assets with
/// physical specs and direct launch into AR mode.
public final class GalleryViewController: UIViewController {

    private let scrollView = UIScrollView()
    private let stackView = UIStackView()

    public override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(red: 0.97, green: 0.98, blue: 0.99, alpha: 1.0)
        setupHeader()
        setupGalleryList()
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
        titleLabel.text = "3D Object Gallery"
        titleLabel.font = UIFont.systemFont(ofSize: 20, weight: .bold)
        titleLabel.textColor = .white
        header.addSubview(titleLabel)

        let subBanner = UIView()
        subBanner.translatesAutoresizingMaskIntoConstraints = false
        subBanner.backgroundColor = UIColor(red: 0.12, green: 0.16, blue: 0.23, alpha: 1.0)
        view.addSubview(subBanner)

        let infoLabel = UILabel()
        infoLabel.translatesAutoresizingMaskIntoConstraints = false
        infoLabel.text = "Browse available 3D procedural models. Tap 'Place in AR' to spawn in your physical room."
        infoLabel.font = UIFont.systemFont(ofSize: 13, weight: .regular)
        infoLabel.textColor = UIColor(red: 0.80, green: 0.84, blue: 0.88, alpha: 1.0)
        infoLabel.numberOfLines = 0
        subBanner.addSubview(infoLabel)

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
            titleLabel.leadingAnchor.constraint(equalTo: backButton.trailingAnchor, constant: 12),

            subBanner.topAnchor.constraint(equalTo: header.bottomAnchor),
            subBanner.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            subBanner.trailingAnchor.constraint(equalTo: view.trailingAnchor),

            infoLabel.topAnchor.constraint(equalTo: subBanner.topAnchor, constant: 10),
            infoLabel.leadingAnchor.constraint(equalTo: subBanner.leadingAnchor, constant: 20),
            infoLabel.trailingAnchor.constraint(equalTo: subBanner.trailingAnchor, constant: -20),
            infoLabel.bottomAnchor.constraint(equalTo: subBanner.bottomAnchor, constant: -12)
        ])
    }

    private func setupGalleryList() {
        scrollView.translatesAutoresizingMaskIntoConstraints = false
        scrollView.showsVerticalScrollIndicator = false
        view.addSubview(scrollView)

        stackView.translatesAutoresizingMaskIntoConstraints = false
        stackView.axis = .vertical
        stackView.spacing = 16
        scrollView.addSubview(stackView)

        for type in ARObjectType.allCases {
            let card = createObjectCard(for: type)
            stackView.addArrangedSubview(card)
        }

        NSLayoutConstraint.activate([
            scrollView.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor, constant: 94),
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

    private func createObjectCard(for type: ARObjectType) -> UIView {
        let card = UIView()
        card.backgroundColor = .white
        card.layer.cornerRadius = 18
        card.layer.borderWidth = 1
        card.layer.borderColor = UIColor(red: 0.89, green: 0.91, blue: 0.94, alpha: 1.0).cgColor

        let iconContainer = UIView()
        iconContainer.translatesAutoresizingMaskIntoConstraints = false
        iconContainer.backgroundColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 0.12)
        iconContainer.layer.cornerRadius = 14

        let icon = UIImageView(image: UIImage(systemName: type.systemIconName))
        icon.translatesAutoresizingMaskIntoConstraints = false
        icon.tintColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)
        icon.contentMode = .scaleAspectFit
        iconContainer.addSubview(icon)

        let titleLabel = UILabel()
        titleLabel.translatesAutoresizingMaskIntoConstraints = false
        titleLabel.text = type.displayName
        titleLabel.font = UIFont.systemFont(ofSize: 17, weight: .bold)
        titleLabel.textColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1.0)

        let categoryLabel = UILabel()
        categoryLabel.translatesAutoresizingMaskIntoConstraints = false
        categoryLabel.text = type.category
        categoryLabel.font = UIFont.systemFont(ofSize: 12, weight: .bold)
        categoryLabel.textColor = UIColor(red: 0.05, green: 0.65, blue: 0.95, alpha: 1.0)

        let descLabel = UILabel()
        descLabel.translatesAutoresizingMaskIntoConstraints = false
        descLabel.text = type.details
        descLabel.font = UIFont.systemFont(ofSize: 13, weight: .regular)
        descLabel.textColor = UIColor(red: 0.39, green: 0.45, blue: 0.55, alpha: 1.0)
        descLabel.numberOfLines = 0

        let specsBox = UIView()
        specsBox.translatesAutoresizingMaskIntoConstraints = false
        specsBox.backgroundColor = UIColor(red: 0.95, green: 0.96, blue: 0.98, alpha: 1.0)
        specsBox.layer.cornerRadius = 8

        let specsLabel = UILabel()
        specsLabel.translatesAutoresizingMaskIntoConstraints = false
        specsLabel.text = type.specs
        specsLabel.font = UIFont.systemFont(ofSize: 11, weight: .medium)
        specsLabel.textColor = UIColor(red: 0.20, green: 0.25, blue: 0.33, alpha: 1.0)
        specsBox.addSubview(specsLabel)

        let placeButton = UIButton(type: .system)
        placeButton.translatesAutoresizingMaskIntoConstraints = false
        placeButton.setTitle("Place in AR", for: .normal)
        placeButton.setImage(UIImage(systemName: "camera.fill"), for: .normal)
        placeButton.tintColor = .white
        placeButton.backgroundColor = UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 1.0)
        placeButton.layer.cornerRadius = 12
        placeButton.titleLabel?.font = UIFont.systemFont(ofSize: 14, weight: .bold)
        placeButton.imageEdgeInsets = UIEdgeInsets(top: 0, left: -6, bottom: 0, right: 6)
        placeButton.tag = ARObjectType.allCases.firstIndex(of: type) ?? 0
        placeButton.addTarget(self, action: #selector(handlePlaceInAR(_:)), for: .touchUpInside)

        card.addSubview(iconContainer)
        card.addSubview(titleLabel)
        card.addSubview(categoryLabel)
        card.addSubview(descLabel)
        card.addSubview(specsBox)
        card.addSubview(placeButton)

        NSLayoutConstraint.activate([
            iconContainer.topAnchor.constraint(equalTo: card.topAnchor, constant: 18),
            iconContainer.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 18),
            iconContainer.widthAnchor.constraint(equalToConstant: 48),
            iconContainer.heightAnchor.constraint(equalToConstant: 48),

            icon.centerXAnchor.constraint(equalTo: iconContainer.centerXAnchor),
            icon.centerYAnchor.constraint(equalTo: iconContainer.centerYAnchor),
            icon.widthAnchor.constraint(equalToConstant: 26),
            icon.heightAnchor.constraint(equalToConstant: 26),

            titleLabel.topAnchor.constraint(equalTo: card.topAnchor, constant: 18),
            titleLabel.leadingAnchor.constraint(equalTo: iconContainer.trailingAnchor, constant: 14),
            titleLabel.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -18),

            categoryLabel.topAnchor.constraint(equalTo: titleLabel.bottomAnchor, constant: 2),
            categoryLabel.leadingAnchor.constraint(equalTo: iconContainer.trailingAnchor, constant: 14),
            categoryLabel.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -18),

            descLabel.topAnchor.constraint(equalTo: iconContainer.bottomAnchor, constant: 14),
            descLabel.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 18),
            descLabel.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -18),

            specsBox.topAnchor.constraint(equalTo: descLabel.bottomAnchor, constant: 12),
            specsBox.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 18),
            specsBox.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -18),

            specsLabel.topAnchor.constraint(equalTo: specsBox.topAnchor, constant: 8),
            specsLabel.bottomAnchor.constraint(equalTo: specsBox.bottomAnchor, constant: -8),
            specsLabel.leadingAnchor.constraint(equalTo: specsBox.leadingAnchor, constant: 10),
            specsLabel.trailingAnchor.constraint(equalTo: specsBox.trailingAnchor, constant: -10),

            placeButton.topAnchor.constraint(equalTo: specsBox.bottomAnchor, constant: 14),
            placeButton.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 18),
            placeButton.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -18),
            placeButton.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -18),
            placeButton.heightAnchor.constraint(equalToConstant: 44)
        ])

        return card
    }

    @objc private func handlePlaceInAR(_ sender: UIButton) {
        guard sender.tag < ARObjectType.allCases.count else { return }
        let selectedType = ARObjectType.allCases[sender.tag]

        let arVC = ARViewController()
        arVC.preselectedObjectType = selectedType
        navigationController?.pushViewController(arVC, animated: true)
    }

    @objc private func handleBack() {
        navigationController?.popViewController(animated: true)
    }
}
