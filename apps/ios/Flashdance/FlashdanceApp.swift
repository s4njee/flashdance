import FlashdanceUi
import SwiftUI

@main
struct FlashdanceApp: App {
    init() {
        MainViewControllerKt.prepareFlashdance()
    }

    var body: some Scene {
        WindowGroup {
            FlashdanceView()
                .ignoresSafeArea()
                .preferredColorScheme(.dark)
                .onOpenURL { MainViewControllerKt.openFile(url: $0) }
        }
    }
}

/// The whole interface is the shared Compose one.
struct FlashdanceView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
