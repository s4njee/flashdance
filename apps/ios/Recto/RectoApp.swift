import RectoUi
import SwiftUI

@main
struct RectoApp: App {
    init() {
        MainViewControllerKt.prepareRecto()
    }

    var body: some Scene {
        WindowGroup {
            RectoView()
                .ignoresSafeArea()
                .preferredColorScheme(.dark)
                .onOpenURL { MainViewControllerKt.openFile(url: $0) }
        }
    }
}

/// The whole interface is the shared Compose one.
struct RectoView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
