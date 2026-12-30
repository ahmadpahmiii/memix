import ComposeApp
import SwiftUI
import Translation
import UIKit

/// Apple's Translation framework (L-63). It can only be reached from a SwiftUI view, so an invisible one is put over the screen while captions are translated; the system shows its own sheet over it
/// when a language has to be downloaded first. Kotlin calls every method on the main thread.
final class SystemTranslationBridge: NSObject, NativeTranslation {
    private var host: UIViewController?

    func languages(result: NativeLanguages) {
        guard #available(iOS 18.0, *) else {
            result.found(tags: [])
            return
        }
        Task {
            let languages = await LanguageAvailability().supportedLanguages
            result.found(tags: languages.map(\.minimalIdentifier))
        }
    }

    func translate(texts: [String], from: String, to: String, over: UIViewController?, result: NativeTranslated) {
        guard #available(iOS 18.0, *), let over else {
            result.finished(texts: nil, error: NativeError(offline: false, message: "Nothing to translate over, or before iOS 18"))
            return
        }
        let languages = TranslationSession.Configuration(source: Locale.Language(identifier: from), target: Locale.Language(identifier: to))
        let host = UIHostingController(rootView: TranslatingView(texts: texts, languages: languages, result: result))
        host.view.backgroundColor = .clear
        host.view.isUserInteractionEnabled = false
        host.view.frame = CGRect(x: 0, y: 0, width: 1, height: 1)
        over.addChild(host)
        over.view.addSubview(host.view)
        host.didMove(toParent: over)
        self.host = host
    }

    func stop() {
        host?.willMove(toParent: nil)
        host?.view.removeFromSuperview()
        host?.removeFromParent()
        host = nil
    }
}

@available(iOS 18.0, *)
private struct TranslatingView: View {
    let texts: [String]
    let languages: TranslationSession.Configuration
    let result: NativeTranslated

    var body: some View {
        Color.clear.translationTask(languages) { session in
            do {
                try await session.prepareTranslation()
                let answers = try await session.translations(from: texts.map { TranslationSession.Request(sourceText: $0) })
                result.finished(texts: answers.map(\.targetText), error: nil)
            } catch {
                let isClosedByUser = error is CancellationError || (error as? CocoaError)?.code == .userCancelled
                result.finished(texts: nil, error: isClosedByUser ? nil : nativeError(from: error))
            }
        }
    }
}
