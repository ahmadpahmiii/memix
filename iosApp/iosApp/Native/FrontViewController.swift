import UIKit

/// The front-most view controller of the active window: what a full-screen ad or the consent form is shown over. A fresh controller when the app
/// has no window yet, so the SDK reports "could not present" instead of this code crashing. Main actor: UIKit's window objects are.
@MainActor
func frontViewController() -> UIViewController {
    let scene = UIApplication.shared.connectedScenes
        .compactMap { $0 as? UIWindowScene }
        .first { $0.activationState == .foregroundActive }
    var top = scene?.windows.first { $0.isKeyWindow }?.rootViewController
    while let presented = top?.presentedViewController {
        top = presented
    }
    return top ?? UIViewController()
}
