package app.memix.engine.video.compositor

import app.memix.engine.video.cmTimeToMicros
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import platform.AVFoundation.AVAsynchronousVideoCompositionRequest
import platform.AVFoundation.AVVideoCompositingProtocol
import platform.AVFoundation.AVVideoCompositionRenderContext
import platform.CoreGraphics.CGRectMake
import platform.CoreVideo.CVBufferSetAttachment
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.kCVAttachmentMode_ShouldPropagate
import platform.CoreVideo.kCVImageBufferColorPrimaries_ITU_R_709_2
import platform.CoreVideo.kCVImageBufferColorPrimariesKey
import platform.CoreVideo.kCVImageBufferTransferFunction_ITU_R_709_2
import platform.CoreVideo.kCVImageBufferTransferFunctionKey
import platform.CoreVideo.kCVImageBufferYCbCrMatrix_ITU_R_709_2
import platform.CoreVideo.kCVImageBufferYCbCrMatrixKey
import platform.CoreVideo.kCVPixelBufferIOSurfacePropertiesKey
import platform.CoreVideo.kCVPixelBufferMetalCompatibilityKey
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSError
import platform.darwin.NSObject

/**
 * The custom `AVVideoCompositing` of Memix (P7-04a1a): AVFoundation asks it for each frame of the composition, in the preview (`AVPlayerItem`) and in the export
 * (`AVAssetReaderVideoCompositionOutput`) alike, and it answers with a BGRA picture drawn by [FrameRenderer].
 *
 * It holds no state of its own on purpose: AVFoundation creates it with a bare `init`, which does not run a Kotlin initializer, so the instruction of each
 * request ([MemixInstruction]) carries the recipe. Every request is finished exactly once, as a frame, an error or cancelled.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class, NativeRuntimeApi::class)
internal class MemixCompositor : NSObject(), AVVideoCompositingProtocol {
    // BGRA: the simplest format for Core Image and for alpha; the decoder converts from the file's 4:2:0 for us.
    override fun sourcePixelBufferAttributes(): Map<Any?, *> = pixelBufferAttributes()

    override fun requiredPixelBufferAttributesForRenderContext(): Map<Any?, *> = pixelBufferAttributes()

    // The render context is read from each request, so there is nothing to keep.
    override fun renderContextChanged(newRenderContext: AVVideoCompositionRenderContext) = Unit

    override fun startVideoCompositionRequest(asyncVideoCompositionRequest: AVAsynchronousVideoCompositionRequest) {
        val request = asyncVideoCompositionRequest
        val queuedUnder = CompositorQueue.currentGeneration()
        CompositorQueue.run {
            autoreleasepool {
                if (CompositorQueue.isCancelled(queuedUnder)) request.finishCancelledRequest() else compose(request)
            }
        }
    }

    override fun cancelAllPendingVideoCompositionRequests() = CompositorQueue.cancelAll()

    private fun compose(request: AVAsynchronousVideoCompositionRequest) {
        val instruction = request.videoCompositionInstruction as? MemixInstruction
        val output = request.renderContext.newPixelBuffer()
        if (instruction == null || output == null) {
            if (output != null) CVPixelBufferRelease(output)
            return request.finishWithError(failure("No picture could be started"))
        }
        try {
            val timeUs = cmTimeToMicros(request.compositionTime)
            render(request, instruction, timeUs, output)
            request.finishWithComposedVideoFrame(output)
        } catch (e: Exception) {
            request.finishWithError(failure(e.message ?: "The frame couldn't be drawn"))
        } finally {
            CVPixelBufferRelease(output)
        }
        // Each frame leaves Core Image wrappers that hold decoded buffers until Kotlin's collector runs; asking now and then keeps them from piling up.
        framesSinceCollection += 1
        if (framesSinceCollection >= FRAMES_PER_COLLECTION) {
            framesSinceCollection = 0
            GC.schedule()
        }
    }

    private fun render(request: AVAsynchronousVideoCompositionRequest, instruction: MemixInstruction, timeUs: Long, output: CVPixelBufferRef) {
        val recipe = instruction.recipe
        val frame = recipe.frame
        val picture = recipe.renderer.draw(request, instruction.segment, timeUs)
        val bounds = CGRectMake(0.0, 0.0, frame.widthPx.toDouble(), frame.heightPx.toDouble())
        // No colour space: the values are written as they are (the context does no colour management), then stated as BT.709.
        SharedCoreImage.context.render(picture.imageByCroppingToRect(bounds), toCVPixelBuffer = output, bounds = bounds, colorSpace = null)
        tagAsRec709(output)
    }

    private fun tagAsRec709(buffer: CVPixelBufferRef) {
        CVBufferSetAttachment(buffer, kCVImageBufferColorPrimariesKey, kCVImageBufferColorPrimaries_ITU_R_709_2, kCVAttachmentMode_ShouldPropagate)
        CVBufferSetAttachment(buffer, kCVImageBufferTransferFunctionKey, kCVImageBufferTransferFunction_ITU_R_709_2, kCVAttachmentMode_ShouldPropagate)
        CVBufferSetAttachment(buffer, kCVImageBufferYCbCrMatrixKey, kCVImageBufferYCbCrMatrix_ITU_R_709_2, kCVAttachmentMode_ShouldPropagate)
    }

    private fun failure(text: String): NSError = NSError.errorWithDomain(ERROR_DOMAIN, 1, mapOf<Any?, Any?>("NSLocalizedDescription" to text))

    private fun pixelBufferAttributes(): Map<Any?, *> = mapOf<Any?, Any?>(
        cfKey(kCVPixelBufferPixelFormatTypeKey) to kCVPixelFormatType_32BGRA,
        cfKey(kCVPixelBufferMetalCompatibilityKey) to true,
        cfKey(kCVPixelBufferIOSurfacePropertiesKey) to emptyMap<Any?, Any?>(),
    )
}

private const val ERROR_DOMAIN = "app.memix.compositor"
private const val FRAMES_PER_COLLECTION = 8

// Touched on the render queue only. (A companion of a subclass of an Objective-C class can't hold fields, so it is a file-level value.)
private var framesSinceCollection = 0

/** The class object AVFoundation instantiates for a video composition (`customVideoCompositorClass`). */
internal fun compositorClass(): Any? = platform.objc.object_getClass(MemixCompositor())
