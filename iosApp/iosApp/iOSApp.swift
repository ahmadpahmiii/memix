import SwiftUI
import ComposeApp

@main
struct iOSApp: App {
    init() {
        MainViewControllerKt.startKoinOnIos()
    }

    var body: some Scene {
        WindowGroup {
            // Compose reads the safe areas itself; the dark scheme gives light status bar content over the dark canvas.
            ComposeView().ignoresSafeArea().preferredColorScheme(.dark)
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
