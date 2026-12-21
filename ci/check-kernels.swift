// Compiles every Core Image kernel of the iOS compositor (engine/video/kernels/<name>.cikernel) the way the app does, with Core Image itself.
// A syntax slip in a kernel then fails CI instead of showing up as a clip drawn without its effect on a phone. This is a build check like the framework
// compile, not a test: it renders nothing and compares nothing.
//
// Usage: swift ci/check-kernels.swift engine/video/kernels
//
// The files hold @TOKENS@ the Kotlin code fills in; here they get dummy values of the right shape. Comment lines are dropped, as the Gradle generator does.
// First a known-good control kernel is made: if even that is refused (the runner's Core Image doesn't take kernel source at all), the check says so and
// passes, because then there is nothing to learn about the files.
import CoreImage
import Foundation

func fail(_ text: String) -> Never {
    FileHandle.standardError.write(Data((text + "\n").utf8))
    exit(1)
}

guard CommandLine.arguments.count == 2 else { fail("usage: swift ci/check-kernels.swift <kernel directory>") }
let directory = CommandLine.arguments[1]

let controlSource = "kernel vec4 control(__sample s) { return s; }"
guard CIColorKernel(source: controlSource) != nil else {
    print("warning: Core Image on this runner refuses even a trivial kernel; the kernel files were not checked")
    exit(0)
}

// A tiny literal, as the sharpen's outer taps are: the app writes plain decimals (never 7.4E-4), and this keeps the step covering that.
guard CIColorKernel(source: "kernel vec4 tiny(__sample s) { return s * 0.00074; }") != nil else { fail("a kernel with a tiny decimal literal was refused") }

let tapReads = "  blur = blur + 0.1 * unpremultiply(sample(image, samplerTransform(image, pos + vec2(0.0, 0.0)))).rgb;\n"

func prepared(_ text: String) -> String {
    let withoutComments = text.split(separator: "\n", omittingEmptySubsequences: false)
        .filter { !$0.trimmingCharacters(in: .whitespaces).hasPrefix("//") }
        .joined(separator: "\n")
    let withTaps = withoutComments.replacingOccurrences(of: "@TAPS@", with: tapReads)
    return withTaps.replacingOccurrences(of: "@[A-Z_]+@", with: "0.5", options: .regularExpression)
}

let names = ((try? FileManager.default.contentsOfDirectory(atPath: directory)) ?? []).filter { $0.hasSuffix(".cikernel") }.sorted()
if names.isEmpty { fail("no .cikernel files in \(directory)") }

var failures = 0
for name in names {
    guard let text = try? String(contentsOfFile: directory + "/" + name, encoding: .utf8) else { fail("cannot read \(name)") }
    let source = prepared(text)
    let made: AnyObject? = source.contains("__sample") ? CIColorKernel(source: source) : CIKernel(source: source)
    if made == nil {
        print("FAIL \(name): Core Image refused the kernel")
        failures += 1
    } else {
        print("ok   \(name)")
    }
}
exit(failures == 0 ? 0 : 1)
