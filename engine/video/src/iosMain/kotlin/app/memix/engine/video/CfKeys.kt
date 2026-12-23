package app.memix.engine.video

import kotlinx.cinterop.CPointed
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreFoundation.CFRetain
import platform.Foundation.CFBridgingRelease

/**
 * A CoreFoundation string constant as the Foundation object a Kotlin map must hold as a key: the constants of CoreVideo come as `CFStringRef` pointers, which
 * Kotlin would box as a pointer value, not as the `NSString` the dictionary needs. Used wherever a Kotlin map becomes a pixel buffer or reader setting.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun cfKey(constant: CPointer<out CPointed>?): Any? = CFBridgingRelease(CFRetain(constant))
