package dev.wrapkit.engines.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import dev.wrapkit.core.model.ChoiceItem
import dev.wrapkit.core.model.GeneratedArtifact
import dev.wrapkit.core.model.MetricItem
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOptionSpec
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import dev.wrapkit.core.model.WorkspaceArchetype
import dev.wrapkit.core.model.WrapKitFileType
import dev.wrapkit.core.storage.SafWriteCleaner
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Center-crops MP4/MOV video cleanly to target social aspect ratios (9:16, 1:1, 4:5, 16:9) via Media3 Crop. */
@OptIn(UnstableApi::class)
class VideoCropAspectEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "video-crop-aspect",
        title = "Video Aspect Crop (9:16 / 1:1)",
        subtitle = "Center-crop local video clips to 9:16 Reels, 1:1 Square, 4:5 Portrait, or 16:9",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA, ToolCategory.SOCIAL),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.VIDEO),
        outputType = WrapKitFileType.VIDEO,
        archetype = WorkspaceArchetype.MEDIA_TIMELINE,
        subGroup = "Video Editing",
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("video-studio", "video-speed"),
        keywords = persistentListOf("video", "crop", "aspect", "reels", "shorts", "square", "9:16"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "ratio",
                label = "Target Aspect Ratio",
                defaultKey = "9:16",
                choices = listOf(
                    ChoiceItem("9:16", "9:16 Vertical (Reels/Shorts)"),
                    ChoiceItem("1:1", "1:1 Square"),
                    ChoiceItem("4:5", "4:5 Portrait Post"),
                    ChoiceItem("16:9", "16:9 Widescreen"),
                ),
            ),
            ToolOptionSpec.Toggle("mute", "Mute audio track", false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select a video clip.")
        if (single.file.detectedType != WrapKitFileType.VIDEO) return ValidationResult.Invalid("Select a valid MP4/MOV clip.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("No video selected.", "MISSING_VIDEO")
        val srcFile = context.workspace.allocateTempFile("vcrop_in", ".mp4")
        val outFile = context.workspace.allocateTempFile("vcrop_out", ".mp4")
        val mmr = MediaMetadataRetriever()
        return try {
            single.file.copyToFile(srcFile)
            val ratioKey = single.options["ratio"] ?: "9:16"
            val targetAspect = when (ratioKey) {
                "1:1" -> 1.0f
                "4:5" -> 4f / 5f
                "16:9" -> 16f / 9f
                else -> 9f / 16f
            }
            val (srcW, srcH) = try {
                mmr.setDataSource(srcFile.absolutePath)
                val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1080
                val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1920
                val rot = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rot == 90 || rot == 270) h to w else w to h
            } finally {
                runCatching { mmr.release() }
            }
            val srcAspect = srcW.toFloat() / srcH.coerceAtLeast(1)
            val cropEffect = if (srcAspect > targetAspect) {
                val halfSpanX = (targetAspect / srcAspect).coerceIn(0.1f, 1.0f)
                Crop(-halfSpanX, halfSpanX, -1f, 1f)
            } else {
                val halfSpanY = (srcAspect / targetAspect).coerceIn(0.1f, 1.0f)
                Crop(-1f, 1f, -halfSpanY, halfSpanY)
            }

            val mediaItem = MediaItem.fromUri(Uri.fromFile(srcFile))
            val edited = EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(single.options["mute"]?.toBooleanStrictOrNull() ?: false)
                .setEffects(Effects(emptyList(), listOf(cropEffect)))
                .build()

            Media3Runner.export(appContext, edited, outFile.absolutePath, null, context, "Cropping to $ratioKey…")
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(GeneratedArtifact("${single.file.displayName.substringBeforeLast('.')}_$ratioKey.mp4", "video/mp4", outFile, outFile.length())),
                    headline = "Cropped video cleanly to $ratioKey",
                    details = listOf(MetricItem("Aspect", ratioKey), MetricItem("Size", formatBytes(outFile.length()))),
                ),
            )
        } catch (c: CancellationException) {
            runCatching { outFile.delete() }
            runCatching { srcFile.delete() }
            throw c
        } catch (e: Exception) {
            runCatching { outFile.delete() }
            runCatching { srcFile.delete() }
            ToolResult.Failure(
                SafWriteCleaner.userMessageForFailure("Video crop failed", e),
                if (SafWriteCleaner.isOutOfSpaceError(e)) "OUT_OF_SPACE" else "VIDEO_CROP_ERROR",
            )
        }
    }
}

/** Retimes local video/audio playback speed (0.5x..2.0x) on-device using Media3 SpeedChangeEffect + Sonic. */
@OptIn(UnstableApi::class)
class VideoSpeedEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "video-speed",
        title = "Video Speed (0.5× – 2.0×)",
        subtitle = "Speed up or slow down MP4/MOV clips on-device using Media3 + Sonic pitch lock",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA, ToolCategory.SOCIAL),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.VIDEO),
        outputType = WrapKitFileType.VIDEO,
        archetype = WorkspaceArchetype.MEDIA_TIMELINE,
        subGroup = "Video Editing",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("speed", "slowmo", "timelapse", "fast", "video"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "speed",
                label = "Playback Speed",
                defaultKey = "1.5",
                choices = listOf(
                    ChoiceItem("0.5", "0.5× Half Speed"),
                    ChoiceItem("0.75", "0.75× Slower"),
                    ChoiceItem("1.25", "1.25× Crisp"),
                    ChoiceItem("1.5", "1.5× Fast"),
                    ChoiceItem("2.0", "2.0× Double Speed"),
                ),
            ),
            ToolOptionSpec.Toggle("mute", "Mute audio track", false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select a video clip.")
        if (single.file.detectedType != WrapKitFileType.VIDEO) return ValidationResult.Invalid("Select a valid video file.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing video.", "MISSING_VIDEO")
        val speed = (single.options["speed"]?.toFloatOrNull() ?: 1.5f).coerceIn(0.25f, 4.0f)
        val mute = single.options["mute"]?.toBooleanStrictOrNull() ?: false
        val srcFile = context.workspace.allocateTempFile("vspd_in", ".mp4")
        val outFile = context.workspace.allocateTempFile("vspd_out", ".mp4")
        return try {
            single.file.copyToFile(srcFile)
            val videoEffects: List<Effect> = listOf(SpeedChangeEffect(speed))
            val audioProcessors = if (mute) emptyList() else listOf(SonicAudioProcessor().apply { setSpeed(speed) })
            val edited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(srcFile)))
                .setRemoveAudio(mute)
                .setEffects(Effects(audioProcessors, videoEffects))
                .build()

            Media3Runner.export(appContext, edited, outFile.absolutePath, null, context, "Retiming clip to ${speed}×…")
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(GeneratedArtifact("${single.file.displayName.substringBeforeLast('.')}_${speed}x.mp4", "video/mp4", outFile, outFile.length())),
                    headline = "Exported ${speed}× speed video (${formatBytes(outFile.length())})",
                    details = listOf(MetricItem("Speed", "${speed}×"), MetricItem("Size", formatBytes(outFile.length()))),
                ),
            )
        } catch (c: CancellationException) {
            runCatching { outFile.delete() }
            runCatching { srcFile.delete() }
            throw c
        } catch (e: Exception) {
            runCatching { outFile.delete() }
            runCatching { srcFile.delete() }
            ToolResult.Failure(
                SafWriteCleaner.userMessageForFailure("Video speed export failed", e),
                if (SafWriteCleaner.isOutOfSpaceError(e)) "OUT_OF_SPACE" else "VIDEO_SPEED_ERROR",
            )
        }
    }
}

/** Converts short video clips into animated looping GIF89a files purely in Kotlin/Android without FFmpeg bloat. */
class VideoToGifEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "video-to-gif",
        title = "Video to Animated GIF",
        subtitle = "Convert a video clip window into a looping GIF89a purely on-device",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA, ToolCategory.IMAGES, ToolCategory.SOCIAL),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.VIDEO),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.MEDIA_TIMELINE,
        subGroup = "Video Editing",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("gif", "animated", "loop", "video", "meme"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("duration_sec", "Clip Length (sec)", 1, 10, defaultValue = 4, unit = "s"),
            ToolOptionSpec.IntSlider("fps", "Frame Rate (FPS)", 4, 15, defaultValue = 8, unit = "fps"),
            ToolOptionSpec.IntSlider("width_px", "Output Width (px)", 160, 480, step = 40, defaultValue = 320, unit = "px"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select a short video.")
        if (single.file.detectedType != WrapKitFileType.VIDEO) return ValidationResult.Invalid("Select an MP4/MOV video.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing video.", "MISSING_VIDEO")
        val srcFile = context.workspace.allocateTempFile("gif_src", ".mp4")

        val durSec = (single.options["duration_sec"]?.toIntOrNull() ?: 4).coerceIn(1, 10)
        val fps = (single.options["fps"]?.toIntOrNull() ?: 8).coerceIn(4, 15)
        val targetW = (single.options["width_px"]?.toIntOrNull() ?: 320).coerceIn(160, 480)
        val mmr = MediaMetadataRetriever()
        val outFile = context.workspace.allocateTempFile("clip", ".gif")

        try {
            single.file.copyToFile(srcFile)
            mmr.setDataSource(srcFile.absolutePath)
            val totalMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 2_000L
            val clipMs = min(totalMs, durSec * 1_000L).coerceAtLeast(300L)
            val frameCount = ((clipMs / 1_000.0) * fps).roundToInt().coerceIn(2, 90)
            val delayCs = (100 / fps).coerceAtLeast(6)

            val firstFrame = mmr.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: return ToolResult.Failure("Unable to decode frames from video.", "GIF_FRAME_ERR")
            val targetH = ((firstFrame.height.toFloat() / firstFrame.width.coerceAtLeast(1)) * targetW).roundToInt().coerceIn(64, 640)
            firstFrame.recycle()

            FileOutputStream(outFile).buffered().use { fos ->
                val encoder = PureKotlinGif89Encoder(fos, targetW, targetH, delayCs)
                encoder.writeHeader()
                for (i in 0 until frameCount) {
                    context.checkCancelled()
                    context.progress.report(i.toFloat() / frameCount, "Encoding GIF frame ${i + 1}/$frameCount…")
                    val timeUs = (clipMs * 1_000L * i) / frameCount
                    val raw = mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST) ?: continue
                    val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                    raw.recycle()
                    encoder.writeFrame(scaled)
                    scaled.recycle()
                }
                encoder.finish()
            }
            return ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(GeneratedArtifact("${single.file.displayName.substringBeforeLast('.')}.gif", "image/gif", outFile, outFile.length())),
                    headline = "Created looping $frameCount-frame GIF ($targetW×$targetH)",
                    details = listOf(MetricItem("Frames", "$frameCount"), MetricItem("Size", formatBytes(outFile.length()))),
                ),
            )
        } catch (c: CancellationException) {
            runCatching { outFile.delete() }
            runCatching { srcFile.delete() }
            throw c
        } catch (e: Exception) {
            runCatching { outFile.delete() }
            runCatching { srcFile.delete() }
            return ToolResult.Failure(
                SafWriteCleaner.userMessageForFailure("GIF encoding failed", e),
                if (SafWriteCleaner.isOutOfSpaceError(e)) "OUT_OF_SPACE" else "GIF_ERR",
            )
        } finally {
            runCatching { mmr.release() }
        }
    }
}

/** Shared PCM audio decoder helper decoding mono/stereo audio streams up to bounded limit into 16-bit samples. */
internal object PcmAudioHelper {
    data class DecodedPcm(val sampleRate: Int, val channels: Int, val samples: ShortArray)

    fun decodeToPcm(sourceFile: File, maxSeconds: Int, context: ToolExecutionContext): DecodedPcm? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(sourceFile.absolutePath)
            val audioTrack = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(audioTrack)
            val fmt = extractor.getTrackFormat(audioTrack)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val maxSamples = sampleRate * channels * maxSeconds

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(fmt, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            val pcmOut = ArrayList<Short>(minOf(maxSamples, sampleRate * channels * 30))
            var sawInputEos = false
            var sawOutputEos = false

            while (!sawOutputEos && pcmOut.size < maxSamples) {
                context.checkCancelled()
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val sz = extractor.readSampleData(buf, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEos = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                if (outIdx >= 0) {
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) sawOutputEos = true
                    if (info.size > 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)!!
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (shortBuf.hasRemaining() && pcmOut.size < maxSamples) pcmOut.add(shortBuf.get())
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                }
            }
            return DecodedPcm(sampleRate, channels, pcmOut.toShortArray())
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    fun writeWav(file: File, sampleRate: Int, channels: Int, samples: ShortArray) {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVEfmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(sampleRate * channels * 2)
            putShort((channels * 2).toShort())
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }
        FileOutputStream(file).buffered().use { fos ->
            fos.write(header.array())
            val buf = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
            var idx = 0
            while (idx < samples.size) {
                buf.clear()
                while (buf.hasRemaining() && idx < samples.size) buf.putShort(samples[idx++])
                fos.write(buf.array(), 0, buf.position())
            }
        }
    }
}

/** Normalizes peak audio amplitude, adjusts dB gain, applies fade-in/out ramps, and exports lossless WAV. */
class AudioGainFadeEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "audio-gain-fade",
        title = "Audio Normalize, Gain & Fade",
        subtitle = "Normalize peak dBFS, boost/cut gain, apply smooth fades, and export 16-bit WAV",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.AUDIO, WrapKitFileType.VIDEO),
        outputType = WrapKitFileType.AUDIO,
        archetype = WorkspaceArchetype.MEDIA_TIMELINE,
        subGroup = "Audio DSP",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("audio", "normalize", "gain", "fade", "wav", "volume"),
        options = persistentListOf(
            ToolOptionSpec.Toggle("normalize", "Peak Normalize (-1 dBFS)", true),
            ToolOptionSpec.IntSlider("gain_db", "Extra Gain (dB)", -12, 12, defaultValue = 0, unit = "dB"),
            ToolOptionSpec.IntSlider("fade_sec", "Fade-In & Fade-Out (sec)", 0, 5, defaultValue = 1, unit = "s"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select an audio or video file.")
        if (single.file.detectedType != WrapKitFileType.AUDIO && single.file.detectedType != WrapKitFileType.VIDEO) {
            return ValidationResult.Invalid("Select a supported audio/video file.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing audio.", "MISSING_AUDIO")
        val srcFile = context.workspace.allocateTempFile("aud_dsp_in", ".dat")
        single.file.copyToFile(srcFile)
        val pcm = try {
            PcmAudioHelper.decodeToPcm(srcFile, 120, context)
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            return ToolResult.Failure("Audio decode failed: ${e.message}", "PCM_DECODE_ERR")
        } ?: return ToolResult.Failure("No audio track found.", "NO_AUDIO_TRACK")

        val samples = pcm.samples
        if (samples.isEmpty()) return ToolResult.Failure("Audio stream is empty.", "EMPTY_AUDIO")
        val normalize = single.options["normalize"]?.toBooleanStrictOrNull() ?: true
        val gainDb = (single.options["gain_db"]?.toIntOrNull() ?: 0).toDouble()
        val fadeSec = (single.options["fade_sec"]?.toIntOrNull() ?: 1).coerceIn(0, 5)

        var peak = 1
        for (s in samples) {
            val a = abs(s.toInt())
            if (a > peak) peak = a
        }
        val normScale = if (normalize) (29_200.0 / peak) else 1.0
        val linearGain = Math.pow(10.0, gainDb / 20.0) * normScale
        val fadeFrames = fadeSec * pcm.sampleRate * pcm.channels

        for (i in samples.indices) {
            var factor = linearGain
            if (fadeFrames > 0) {
                if (i < fadeFrames) factor *= i.toDouble() / fadeFrames
                val fromEnd = samples.size - 1 - i
                if (fromEnd < fadeFrames) factor *= fromEnd.toDouble() / fadeFrames
            }
            samples[i] = (samples[i] * factor).roundToInt().coerceIn(-32767, 32767).toShort()
        }

        val outFile = context.workspace.allocateTempFile("mastered", ".wav")
        PcmAudioHelper.writeWav(outFile, pcm.sampleRate, pcm.channels, samples)
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(GeneratedArtifact("${single.file.displayName.substringBeforeLast('.')}_norm.wav", "audio/wav", outFile, outFile.length())),
                headline = "Exported normalized 16-bit WAV (${pcm.sampleRate} Hz, ${pcm.channels} ch)",
                details = listOf(MetricItem("Sample Rate", "${pcm.sampleRate} Hz"), MetricItem("Size", formatBytes(outFile.length()))),
            ),
        )
    }
}

/** Renders a high-contrast PCM waveform spectrogram PNG and loudness metrics card from audio tracks. */
class AudioWaveformVisualizerEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "audio-waveform",
        title = "Audio Waveform & Loudness",
        subtitle = "Visualize peak/RMS waveform bars and measure dBFS loudness offline",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA, ToolCategory.DESIGN),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.AUDIO, WrapKitFileType.VIDEO),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        subGroup = "Audio DSP",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("waveform", "audio", "spectrogram", "loudness", "dbfs", "rms"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select an audio or video file.")
        if (single.file.detectedType != WrapKitFileType.AUDIO && single.file.detectedType != WrapKitFileType.VIDEO) {
            return ValidationResult.Invalid("Select a supported media file.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing audio.", "MISSING_AUDIO")
        val srcFile = context.workspace.allocateTempFile("wf_in", ".dat")
        single.file.copyToFile(srcFile)
        val pcm = PcmAudioHelper.decodeToPcm(srcFile, 120, context)
            ?: return ToolResult.Failure("No decodable audio stream found.", "WF_DECODE_ERR")
        if (pcm.samples.isEmpty()) return ToolResult.Failure("Audio stream has 0 samples.", "WF_EMPTY")

        val w = 1200
        val h = 440
        val bars = 120
        val bucketSize = (pcm.samples.size / bars).coerceAtLeast(1)
        var maxSample = 1
        var sumSq = 0.0
        val peaks = FloatArray(bars) { b ->
            val start = b * bucketSize
            val end = min(pcm.samples.size, start + bucketSize)
            var localPeak = 0
            for (i in start until end) {
                val v = abs(pcm.samples[i].toInt())
                if (v > localPeak) localPeak = v
                if (v > maxSample) maxSample = v
                sumSq += v.toDouble() * v.toDouble()
            }
            localPeak / 32768f
        }
        val rmsDbfs = 20.0 * log10(sqrt(sumSq / pcm.samples.size) / 32768.0).coerceAtLeast(-96.0)
        val peakDbfs = 20.0 * log10(maxSample / 32768.0).coerceAtLeast(-96.0)

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#14161A"))
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFD84D") }
        val midY = h * 0.54f
        val barW = (w - 80f) / bars
        peaks.forEachIndexed { idx, norm ->
            val barH = max(6f, norm * (h * 0.56f))
            val left = 40f + idx * barW
            canvas.drawRoundRect(left, midY - barH / 2f, left + barW * 0.68f, midY + barH / 2f, 3f, 3f, barPaint)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5F2EB")
            textSize = 26f
            isFakeBoldText = true
        }
        val durSec = pcm.samples.size.toDouble() / (pcm.sampleRate * pcm.channels)
        canvas.drawText(
            String.format(Locale.US, "%s  ·  %.1fs  ·  Peak %.1f dBFS  ·  RMS %.1f dBFS", single.file.displayName, durSec, peakDbfs, rmsDbfs),
            40f,
            46f,
            textPaint,
        )

        val outFile = context.workspace.allocateTempFile("waveform", ".png")
        FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        bmp.recycle()

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact("${single.file.displayName.substringBeforeLast('.')}_waveform.png", "image/png", outFile, outFile.length()),
                widthPx = w,
                heightPx = h,
                originalBytes = single.file.byteSize,
                metadataEntries = listOf(
                    "Peak Level" to String.format(Locale.US, "%.1f dBFS", peakDbfs),
                    "RMS Loudness" to String.format(Locale.US, "%.1f dBFS", rmsDbfs),
                    "Sample Rate" to "${pcm.sampleRate} Hz",
                ),
            ),
        )
    }
}

/** Minimal 216-color web-palette + LZW GIF89a looping animated encoder purely in Kotlin. */
internal class PureKotlinGif89Encoder(
    private val out: OutputStream,
    private val width: Int,
    private val height: Int,
    private val delayCs: Int,
) {
    private val palette = buildWeb216Palette()

    fun writeHeader() {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(width)
        writeShort(height)
        out.write(0xF7) // Global Color Table, 256 entries (bit depth 8, packed=7)
        out.write(0)
        out.write(0)
        out.write(palette) // 256 * 3 = 768 bytes
        // Netscape 2.0 infinite loop extension
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11))
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(3, 1, 0, 0, 0))
    }

    fun writeFrame(bmp: Bitmap) {
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0))
        writeShort(delayCs)
        out.write(0)
        out.write(0)

        out.write(0x2C)
        writeShort(0)
        writeShort(0)
        writeShort(width)
        writeShort(height)
        out.write(0)

        val pixels = IntArray(width * height)
        bmp.getPixels(pixels, 0, width, 0, 0, width, height)
        val indexed = ByteArray(pixels.size) { i -> quantizePixel(pixels[i]).toByte() }
        writeLzwCompressed(indexed)
    }

    fun finish() {
        out.write(0x3B)
        out.flush()
    }

    private fun quantizePixel(argb: Int): Int {
        val r = (Color.red(argb) * 5 + 127) / 255
        val g = (Color.green(argb) * 5 + 127) / 255
        val b = (Color.blue(argb) * 5 + 127) / 255
        return r * 36 + g * 6 + b
    }

    private fun writeLzwCompressed(indices: ByteArray) {
        val minCodeSize = 8
        out.write(minCodeSize)
        val clearCode = 1 shl minCodeSize
        val endCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var nextCode = endCode + 1
        val dict = HashMap<Int, Int>(4096)

        val bytesOut = ByteArrayOutputStream(indices.size)
        var bitBuf = 0
        var bitCount = 0

        fun emitCode(code: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                bytesOut.write(bitBuf and 0xFF)
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        emitCode(clearCode)
        var prefix = indices[0].toInt() and 0xFF
        for (i in 1 until indices.size) {
            val k = indices[i].toInt() and 0xFF
            val key = (prefix shl 12) or k
            val found = dict[key]
            if (found != null) {
                prefix = found
            } else {
                emitCode(prefix)
                if (nextCode < 4096) {
                    dict[key] = nextCode++
                    if (nextCode > (1 shl codeSize) && codeSize < 12) codeSize++
                } else {
                    emitCode(clearCode)
                    dict.clear()
                    codeSize = minCodeSize + 1
                    nextCode = endCode + 1
                }
                prefix = k
            }
        }
        emitCode(prefix)
        emitCode(endCode)
        if (bitCount > 0) bytesOut.write(bitBuf and 0xFF)

        val lzwBytes = bytesOut.toByteArray()
        var pos = 0
        while (pos < lzwBytes.size) {
            val chunk = min(255, lzwBytes.size - pos)
            out.write(chunk)
            out.write(lzwBytes, pos, chunk)
            pos += chunk
        }
        out.write(0)
    }

    private fun writeShort(v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }

    private fun buildWeb216Palette(): ByteArray {
        val pal = ByteArray(256 * 3)
        var idx = 0
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    pal[idx * 3] = (r * 51).toByte()
                    pal[idx * 3 + 1] = (g * 51).toByte()
                    pal[idx * 3 + 2] = (b * 51).toByte()
                    idx++
                }
            }
        }
        return pal
    }
}
