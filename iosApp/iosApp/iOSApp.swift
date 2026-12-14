import SwiftUI
import ComposeApp

// The whole app is the shared Compose UI; this file only hosts it.
@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeView()
                // Compose handles the safe areas and the keyboard itself.
                .ignoresSafeArea()
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
