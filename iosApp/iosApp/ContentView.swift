import SwiftUI
import Shared

/// The whole app is the shared Compose UI (shared/src/iosMain/.../IosPlatform.kt: MainViewController()).
struct ContentView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { IosPlatformKt.MainViewController() }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
