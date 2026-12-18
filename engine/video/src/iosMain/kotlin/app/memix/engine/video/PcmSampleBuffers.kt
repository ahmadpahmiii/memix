package app.memix.engine.video

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreAudioTypes.AudioStreamBasicDescription
import platform.CoreAudioTypes.kAudioFormatFlagIsPacked
import platform.CoreAudioTypes.kAudioFormatFlagIsSignedInteger
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.CoreFoundation.CFRelease
import platform.CoreMedia.CMAudioFormatDescriptionCreate
import platform.CoreMedia.CMAudioFormatDescriptionRefVar
import platform.CoreMedia.CMAudioSampleBufferCreateReadyWithPacketDescriptions
import platform.CoreMedia.CMBlockBufferCreateWithMemoryBlock
import platform.CoreMedia.CMBlockBufferRefVar
import platform.CoreMedia.CMBlockBufferReplaceDataBytes
import platform.CoreMedia.CMFormatDescriptionRef
import platform.CoreMedia.CMSampleBufferRef
import platform.CoreMedia.CMSampleBufferRefVar
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.kCMBlockBufferAssureMemoryNowFlag

/** Makes the 16-bit PCM sample buffers an `AVAssetWriterInput` takes (the recorder's take). One format per sample rate and channel count; [release] it with the writer. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class PcmSampleBuffers(private val sampleRate: Int, private val channelCount: Int) {
    private val bytesPerFrame = channelCount * BYTES_PER_SAMPLE

    /** The format description of the buffers, for the writer input's `sourceFormatHint`; null when CoreMedia refuses it. */
    val format: CMFormatDescriptionRef? = memScoped {
        val description = alloc<AudioStreamBasicDescription>()
        description.mSampleRate = sampleRate.toDouble()
        description.mFormatID = kAudioFormatLinearPCM
        description.mFormatFlags = kAudioFormatFlagIsSignedInteger or kAudioFormatFlagIsPacked
        description.mBytesPerPacket = bytesPerFrame.toUInt()
        description.mFramesPerPacket = 1u
        description.mBytesPerFrame = bytesPerFrame.toUInt()
        description.mChannelsPerFrame = channelCount.toUInt()
        description.mBitsPerChannel = (BYTES_PER_SAMPLE * BITS_PER_BYTE).toUInt()
        val out = alloc<CMAudioFormatDescriptionRefVar>()
        if (CMAudioFormatDescriptionCreate(null, description.ptr, 0u, null, 0u, null, null, out.ptr) == 0) out.value else null
    }

    /** [frames] interleaved frames in [bytes], the first at frame [startFrame] of the take; the caller releases the result with `CFRelease`. Null when CoreMedia refuses it. */
    fun make(bytes: ByteArray, frames: Int, startFrame: Long): CMSampleBufferRef? {
        val format = format ?: return null
        return memScoped {
            val block = alloc<CMBlockBufferRefVar>()
            val blockStatus = CMBlockBufferCreateWithMemoryBlock(null, null, bytes.size.toULong(), null, null, 0u, bytes.size.toULong(), kCMBlockBufferAssureMemoryNowFlag, block.ptr)
            val data = block.value ?: return@memScoped null
            try {
                if (blockStatus != 0) return@memScoped null
                bytes.usePinned { CMBlockBufferReplaceDataBytes(it.addressOf(0), data, 0u, bytes.size.toULong()) }
                val out = alloc<CMSampleBufferRefVar>()
                val status = CMAudioSampleBufferCreateReadyWithPacketDescriptions(null, data, format, frames.toLong(), CMTimeMake(startFrame, sampleRate), null, out.ptr)
                if (status == 0) out.value else null
            } finally {
                CFRelease(data)
            }
        }
    }

    fun release() {
        format?.let { CFRelease(it) }
    }

    private companion object {
        const val BYTES_PER_SAMPLE = 2
        const val BITS_PER_BYTE = 8
    }
}
