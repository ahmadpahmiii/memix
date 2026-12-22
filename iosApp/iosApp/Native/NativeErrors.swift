import ComposeApp
import Foundation

/// An SDK error as the Kotlin side wants it: "offline" is told apart because the About sheet words it differently.
func nativeError(from error: Error) -> NativeError {
    let nsError = error as NSError
    let offlineCodes = [
        NSURLErrorNotConnectedToInternet, NSURLErrorTimedOut, NSURLErrorNetworkConnectionLost, NSURLErrorCannotConnectToHost,
    ]
    let offline = nsError.domain == NSURLErrorDomain && offlineCodes.contains(nsError.code)
    return NativeError(offline: offline, message: "\(nsError.domain) \(nsError.code): \(nsError.localizedDescription)")
}
