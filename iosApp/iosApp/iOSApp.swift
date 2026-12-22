import SwiftUI
import ComposeApp

@main
struct iOSApp: App {
    init() {
        // The Swift-only SDKs are handed to Kotlin before Koin builds the services that use them.
        NativeServices.install()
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
