package dev.wrapkit.engines.platform

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import dev.wrapkit.core.model.ChoiceItem
import dev.wrapkit.core.model.GeneratedArtifact
import dev.wrapkit.core.model.InspectorSection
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.coroutines.resume

@OptIn(UnstableApi::class)
internal object Media3Runner {
    suspend fun export(
        appContext: Context,
        editedMediaItem: EditedMediaItem,
        outputPath: String,
        videoMimeType: String? = MimeTypes.VIDEO_H264,
        context: ToolExecutionContext,
        statusLabel: String,
    ): ExportResult {
        val mainHandler = Handler(Looper.getMainLooper())
        return suspendCancellableCoroutine { cont ->
            mainHandler.post {
                var finished = false
                lateinit var progressPoll: Runnable
                val builder = Transformer.Builder(appContext)
                if (videoMimeType != null) {
                    builder.setVideoMimeType(videoMimeType)
                }
                val transformer = builder.addListener(
                    object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (!finished && cont.isActive) {
                                finished = true
                                mainHandler.removeCallbacks(progressPoll)
                                cont.resume(exportResult)
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            if (!finished && cont.isActive) {
                                finished = true
                                mainHandler.removeCallbacks(progressPoll)
                                runCatching { File(outputPath).delete() }
                                cont.resumeWith(Result.failure(exportException))
                            }
                        }
                    },
                ).build()

                val progressHolder = ProgressHolder()
                val progressScope = CoroutineScope(context.coroutineContext)
                progressPoll = object : Runnable {
                    override fun run() {
                        if (finished || !cont.isActive) return
                        val state = transformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            val pct = (progressHolder.progress / 100f).coerceIn(0.02f, 0.99f)
                            progressScope.launch {
                                context.progress.report(pct, "$statusLabel ${progressHolder.progress}%")
                            }
                        }
                        mainHandler.postDelayed(this, 250L)
                    }
                }

                cont.invokeOnCancellation {
                    mainHandler.post {
                        finished = true
                        mainHandler.removeCallbacks(progressPoll)
                        runCatching { transformer.cancel() }
                        runCatching { File(outputPath).delete() }
                    }
                }

                try {
                    transformer.start(editedMediaItem, outputPath)
                    mainHandler.postDelayed(progressPoll, 250L)
                } catch (e: Exception) {
                    if (!finished && cont.isActive) {
                        finished = true
                        mainHandler.removeCallbacks(progressPoll)
                        runCatching { File(outputPath).delete() }
                        cont.resumeWith(Result.failure(e))
                    }
                }
            }
        }
    }
}

/**
 * Inspects container duration, codec tracks, resolution, bitrate, frame rate, and embedded metadata tags offline.
 */
class MediaMetadataInspectorEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "media-inspector",
        title = "Audio & Video Inspector",
        subtitle = "Inspect tracks, codecs, resolution, FPS, bitrate, and location tags locally",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA, ToolCategory.FILES, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.VIDEO, WrapKitFileType.AUDIO),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.MEDIA_TIMELINE,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("video-studio", "audio-extract-trim", "media-strip-metadata"),
        keywords = persistentListOf("video", "audio", "codec", "metadata", "fps", "bitrate", "location"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select an audio or video file.")
        if (file.detectedType != WrapKitFileType.VIDEO && file.detectedType != WrapKitFileType.AUDIO) {
            return ValidationResult.Invalid("Select a supported video or audio file.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No media file selected.", "MISSING_MEDIA")
        val ext = single.file.displayName.substringAfterLast('.', "mp4").lowercase(Locale.US)
        val tempFile = context.workspace.allocateTempFile("media_in", ".$ext")
        single.file.copyToFile(tempFile)
        context.checkCancelled()

        val general = mutableListOf<Pair<String, String>>(
            "File Name" to single.file.displayName,
            "Size" to formatBytes(tempFile.length()),
        )
        val tracks = mutableListOf<Pair<String, String>>()

        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(tempFile.absolutePath)
            val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            general += "Duration" to String.format(Locale.US, "%.2f sec", durMs / 1000.0)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let { general += "Container MIME" to it }
            val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            if (w != null && h != null) general += "Resolution" to "${w}×$h px"
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.let { general += "Rotation" to "$it°" }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { br ->
                general += "Overall Bitrate" to "${br / 1000} kbps"
            }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)?.let {
                general += "GPS Location Tag" to "$it (can strip with Media Stripper)"
            }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { general += "Title" to it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { general += "Artist" to it }
        } catch (e: Exception) {
            return ToolResult.Failure("Unable to inspect media container: ${e.message}", "MEDIA_INSPECT_ERROR")
        } finally {
            runCatching { mmr.release() }
        }

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(tempFile.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: "unknown"
                val detail = buildList {
                    if (fmt.containsKey(MediaFormat.KEY_WIDTH) && fmt.containsKey(MediaFormat.KEY_HEIGHT)) {
                        add("${fmt.getInteger(MediaFormat.KEY_WIDTH)}×${fmt.getInteger(MediaFormat.KEY_HEIGHT)}")
                    }
                    if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) add("${fmt.getInteger(MediaFormat.KEY_FRAME_RATE)} fps")
                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) add("${fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)} Hz")
                    if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) add("${fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)} ch")
                }.joinToString(" · ")
                tracks += "Track #$i ($mime)" to detail.ifEmpty { "Metadata/stream track" }
            }
        } finally {
            runCatching { extractor.release() }
        }

        val sections = listOf(
            InspectorSection("CONTAINER & METADATA", general),
            InspectorSection("MEDIA TRACKS", tracks.ifEmpty { listOf("Tracks" to "None detected") }),
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "MEDIA CONTAINER INSPECTOR",
                sections = sections,
                rawSummaryText = (general + tracks).joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/**
 * Offline Video Trim, Resolution Downscale, Rotation & Mute tool powered by Media3 Transformer.
 */
@OptIn(UnstableApi::class)
class VideoTrimAndCompressEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "video-studio",
        title = "Video Trim & Compress",
        subtitle = "Trim duration, downscale resolution (480p/720p/1080p), rotate, or mute audio offline",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.VIDEO),
        outputType = WrapKitFileType.VIDEO,
        archetype = WorkspaceArchetype.MEDIA_TIMELINE,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("audio-extract-trim", "video-frame-grab", "media-strip-metadata"),
        keywords = persistentListOf("video", "trim", "compress", "resize", "rotate", "mute", "mp4", "media3"),
        safetyNote = "Transcodes strictly on-device via AndroidX Media3 hardware/codec pipelines with zero uploads.",
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "height",
                label = "Max Resolution Height",
                defaultKey = "720",
                choices = listOf(
                    ChoiceItem("orig", "Keep Original"),
                    ChoiceItem("1080", "1080p HD"),
                    ChoiceItem("720", "720p Compact"),
                    ChoiceItem("480", "480p Small"),
                ),
            ),
            ToolOptionSpec.Choice(
                key = "rotate",
                label = "Rotate Video",
                defaultKey = "0",
                choices = listOf(ChoiceItem("0", "0°"), ChoiceItem("90", "90°"), ChoiceItem("180", "180°"), ChoiceItem("270", "270°")),
            ),
            ToolOptionSpec.TextField("start_sec", "Trim Start (sec)", defaultValue = "0", placeholder = "0"),
            ToolOptionSpec.TextField("end_sec", "Trim End (sec, blank = full)", defaultValue = "", placeholder = "e.g. 15"),
            ToolOptionSpec.Toggle("mute", "Mute / Remove audio track", false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a video file.")
        if (file.detectedType != WrapKitFileType.VIDEO) return ValidationResult.Invalid("Selected file is not a video.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No video selected.", "MISSING_VIDEO")
        val ext = single.file.displayName.substringAfterLast('.', "mp4").lowercase(Locale.US)
        val tempSrc = context.workspace.allocateTempFile("vid_src", ".$ext")
        val outFile = context.workspace.allocateTempFile("vid_out", ".mp4")
        return try {
            single.file.copyToFile(tempSrc)
            val origSize = tempSrc.length()
            context.checkCancelled()

            val startSec = single.options["start_sec"]?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val endSec = single.options["end_sec"]?.trim()?.toDoubleOrNull()?.takeIf { it > startSec }
            val mute = single.options["mute"]?.toBooleanStrictOrNull() ?: false
            val rot = single.options["rotate"]?.toFloatOrNull() ?: 0f
            val targetH = single.options["height"]?.toIntOrNull()

            val itemBuilder = MediaItem.Builder().setUri(Uri.fromFile(tempSrc))
            if (startSec > 0.0 || endSec != null) {
                val clip = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs((startSec * 1000.0).toLong())
                if (endSec != null) {
                    clip.setEndPositionMs((endSec * 1000.0).toLong())
                }
                itemBuilder.setClippingConfiguration(clip.build())
            }

            val videoEffects = mutableListOf<Effect>()
            if (rot != 0f) {
                videoEffects += ScaleAndRotateTransformation.Builder().setRotationDegrees(rot).build()
            }
            if (targetH != null) {
                videoEffects += Presentation.createForHeight(targetH)
            }

            val edited = EditedMediaItem.Builder(itemBuilder.build())
                .setRemoveAudio(mute)
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            context.progress.report(0.15f, "Encoding video on-device with Media3…")
            val exportRes = Media3Runner.export(
                appContext = appContext,
                editedMediaItem = edited,
                outputPath = outFile.absolutePath,
                videoMimeType = MimeTypes.VIDEO_H264,
                context = context,
                statusLabel = "Encoding video…",
            )
            val savedPct = if (origSize > 0) ((1.0 - outFile.length().toDouble() / origSize) * 100.0) else 0.0
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(
                        GeneratedArtifact(
                            suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_edited.mp4",
                            mimeType = "video/mp4",
                            file = outFile,
                            byteSize = outFile.length(),
                        ),
                    ),
                    headline = "Exported MP4 (${formatBytes(origSize)} -> ${formatBytes(outFile.length())})",
                    details = listOf(
                        MetricItem("Duration", "${exportRes.durationMs / 1000.0}s"),
                        MetricItem("Size Delta", "${"%.1f".format(savedPct)}%"),
                        MetricItem("Audio", if (mute) "Removed" else "Included"),
                    ),
                ),
            )
        } catch (c: CancellationException) {
            runCatching { outFile.delete() }
            runCatching { tempSrc.delete() }
            throw c
        } catch (e: Exception) {
            runCatching { outFile.delete() }
            runCatching { tempSrc.delete() }
            ToolResult.Failure(
                SafWriteCleaner.userMessageForFailure("Video export failed", e),
                if (SafWriteCleaner.isOutOfSpaceError(e)) "OUT_OF_SPACE" else "MEDIA3_VIDEO_ERROR",
            )
        }
    }
}

/**
 * Extracts audio from video files OR trims audio clips into a clean AAC .m4a file using Media3.
 */
@OptIn(UnstableApi::class)
class AudioExtractAndTrimEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "audio-extract-trim",
        title = "Audio Extractor & Trimmer",
        subtitle = "Extract AAC audio from video or trim audio clips offline cleanly",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.VIDEO, WrapKitFileType.AUDIO),
        outputType = WrapKitFileType.AUDIO,
        archetype = WorkspaceArchetype.MEDIA_TIMELINE,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("video-studio", "media-inspector", "media-strip-metadata"),
        keywords = persistentListOf("audio", "extract", "m4a", "aac", "mp3", "trim", "music"),
        options = persistentListOf(
            ToolOptionSpec.TextField("start_sec", "Trim Start (sec)", defaultValue = "0", placeholder = "0"),
            ToolOptionSpec.TextField("end_sec", "Trim End (sec, blank = full)", defaultValue = "", placeholder = "e.g. 30"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a video or audio file.")
        if (file.detectedType != WrapKitFileType.VIDEO && file.detectedType != WrapKitFileType.AUDIO) {
            return ValidationResult.Invalid("Select an audio or video file.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No file selected.", "MISSING_MEDIA")
        val ext = single.file.displayName.substringAfterLast('.', "mp4").lowercase(Locale.US)
        val tempSrc = context.workspace.allocateTempFile("aud_src", ".$ext")
        val outFile = context.workspace.allocateTempFile("audio_out", ".m4a")
        return try {
            single.file.copyToFile(tempSrc)

            val startSec = single.options["start_sec"]?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val endSec = single.options["end_sec"]?.trim()?.toDoubleOrNull()?.takeIf { it > startSec }

            val itemBuilder = MediaItem.Builder().setUri(Uri.fromFile(tempSrc))
            if (startSec > 0.0 || endSec != null) {
                val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs((startSec * 1000.0).toLong())
                if (endSec != null) clip.setEndPositionMs((endSec * 1000.0).toLong())
                itemBuilder.setClippingConfiguration(clip.build())
            }

            val edited = EditedMediaItem.Builder(itemBuilder.build())
                .setRemoveVideo(true)
                .build()

            context.progress.report(0.2f, "Extracting & encoding AAC audio…")
            val res = Media3Runner.export(
                appContext = appContext,
                editedMediaItem = edited,
                outputPath = outFile.absolutePath,
                videoMimeType = null,
                context = context,
                statusLabel = "Extracting audio…",
            )
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(
                        GeneratedArtifact(
                            suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_audio.m4a",
                            mimeType = "audio/mp4",
                            file = outFile,
                            byteSize = outFile.length(),
                        ),
                    ),
                    headline = "Exported clean AAC audio (${formatBytes(outFile.length())})",
                    details = listOf(
                        MetricItem("Duration", "${res.durationMs / 1000.0}s"),
                        MetricItem("Format", "M4A / AAC"),
                    ),
                ),
            )
        } catch (c: CancellationException) {
            runCatching { outFile.delete() }
            runCatching { tempSrc.delete() }
            throw c
        } catch (e: Exception) {
            runCatching { outFile.delete() }
            runCatching { tempSrc.delete() }
            ToolResult.Failure(
                SafWriteCleaner.userMessageForFailure("Audio export failed", e),
                if (SafWriteCleaner.isOutOfSpaceError(e)) "OUT_OF_SPACE" else "MEDIA3_AUDIO_ERROR",
            )
        }
    }
}

/**
 * Grabs a sharp full-resolution PNG frame at a chosen timestamp from any local video.
 */
class VideoFrameExtractEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "video-frame-grab",
        title = "Video Frame Extractor",
        subtitle = "Capture a clean metadata-free PNG frame at any second of a video",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA, ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.VIDEO),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("video-studio", "image-compressor", "social-frame-studio"),
        keywords = persistentListOf("frame", "screenshot", "thumbnail", "grab", "video", "png"),
        options = persistentListOf(
            ToolOptionSpec.TextField("timestamp_sec", "Timestamp (seconds)", defaultValue = "1.0", placeholder = "e.g. 2.5"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a video file.")
        if (file.detectedType != WrapKitFileType.VIDEO) return ValidationResult.Invalid("Selected file is not a video.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No video selected.", "MISSING_VIDEO")
        val ext = single.file.displayName.substringAfterLast('.', "mp4").lowercase(Locale.US)
        val tempSrc = context.workspace.allocateTempFile("frame_src", ".$ext")
        single.file.copyToFile(tempSrc)
        val sec = single.options["timestamp_sec"]?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 1.0

        val mmr = MediaMetadataRetriever()
        val bmp = try {
            mmr.setDataSource(tempSrc.absolutePath)
            val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val targetUs = ((sec * 1_000_000.0).toLong()).coerceIn(0L, (durMs * 1000L).coerceAtLeast(0L))
            mmr.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: mmr.frameAtTime
        } catch (e: Exception) {
            return ToolResult.Failure("Could not decode frame: ${e.message}", "FRAME_DECODE_ERROR")
        } finally {
            runCatching { mmr.release() }
        } ?: return ToolResult.Failure("No video frame found in file.", "NO_VIDEO_FRAME")

        val outFile = context.workspace.allocateTempFile("frame", ".png")
        FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val w = bmp.width
        val h = bmp.height
        bmp.recycle()

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact(
                    suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_frame.png",
                    mimeType = "image/png",
                    file = outFile,
                    byteSize = outFile.length(),
                ),
                widthPx = w,
                heightPx = h,
                originalBytes = single.file.byteSize,
                metadataEntries = listOf("Timestamp" to "${sec}s", "Resolution" to "${w}×$h px", "EXIF" to "Clean PNG"),
            ),
        )
    }
}

/**
 * Strips MP4/MOV/M4A GPS location, camera tags, and XMP metadata atoms via lossless container remuxing.
 */
class MediaMetadataStripRemuxEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "media-strip-metadata",
        title = "Strip Video/Audio Metadata",
        subtitle = "Losslessly remux MP4/M4A containers to scrub GPS, camera tags, and creation atoms",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.VIDEO, WrapKitFileType.AUDIO),
        outputType = WrapKitFileType.VIDEO,
        archetype = WorkspaceArchetype.MEDIA_TIMELINE,
        isSensitive = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("media-inspector", "exif-privacy", "video-studio"),
        keywords = persistentListOf("strip", "metadata", "gps", "privacy", "remux", "video", "audio", "mp4"),
        safetyNote = "Copies encoded media frames directly into a brand-new MP4/M4A container with zero quality loss, dropping GPS location and device atoms.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select an MP4, MOV, or M4A media file.")
        if (file.detectedType != WrapKitFileType.VIDEO && file.detectedType != WrapKitFileType.AUDIO) {
            return ValidationResult.Invalid("Selected file is not video or audio.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No media provided.", "MISSING_MEDIA")
        val isAudio = single.file.detectedType == WrapKitFileType.AUDIO
        val inExt = single.file.displayName.substringAfterLast('.', if (isAudio) "m4a" else "mp4").lowercase(Locale.US)
        val srcTemp = context.workspace.allocateTempFile("remux_src", ".$inExt")
        val outExt = if (isAudio) "m4a" else "mp4"
        val outFile = context.workspace.allocateTempFile("remux_clean", ".$outExt")

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            single.file.copyToFile(srcTemp)
            extractor.setDataSource(srcTemp.absolutePath)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val trackMap = HashMap<Int, Int>()
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    val dstIdx = muxer.addTrack(fmt)
                    trackMap[i] = dstIdx
                    extractor.selectTrack(i)
                }
            }
            if (trackMap.isEmpty()) {
                return ToolResult.Failure("No remuxable audio or video tracks found.", "NO_MEDIA_TRACKS")
            }

            muxer.start()
            val buf = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                context.checkCancelled()
                val sampleTrack = extractor.sampleTrackIndex
                if (sampleTrack < 0) break
                val size = extractor.readSampleData(buf, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = extractor.sampleTime
                info.flags = extractor.sampleFlags
                val dstTrack = trackMap[sampleTrack]
                if (dstTrack != null) {
                    muxer.writeSampleData(dstTrack, buf, info)
                }
                extractor.advance()
            }

            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(
                        GeneratedArtifact(
                            suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_clean.$outExt",
                            mimeType = if (isAudio) "audio/mp4" else "video/mp4",
                            file = outFile,
                            byteSize = outFile.length(),
                        ),
                    ),
                    headline = "Losslessly stripped container metadata (${trackMap.size} track(s) preserved)",
                    details = listOf(
                        MetricItem("Tracks", "${trackMap.size}"),
                        MetricItem("Mode", "Lossless Remux"),
                        MetricItem("Output", formatBytes(outFile.length())),
                    ),
                ),
            )
        } catch (c: CancellationException) {
            runCatching { outFile.delete() }
            runCatching { srcTemp.delete() }
            throw c
        } catch (e: Exception) {
            runCatching { outFile.delete() }
            runCatching { srcTemp.delete() }
            ToolResult.Failure(
                SafWriteCleaner.userMessageForFailure("Remux failed (try Video Trim & Compress for incompatible codecs)", e),
                if (SafWriteCleaner.isOutOfSpaceError(e)) "OUT_OF_SPACE" else "REMUX_ERROR",
            )
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }
}
