package dev.wrapkit.android

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.wrapkit.core.catalog.ToolRegistry
import dev.wrapkit.core.model.ProgressReporter
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.security.EphemeralWorkspaceManager
import dev.wrapkit.core.storage.DocumentAccessManager
import dev.wrapkit.core.storage.SafWriteCleaner
import kotlinx.coroutines.CancellationException
import java.io.File
import java.util.UUID
import kotlin.coroutines.coroutineContext

/**
 * WorkManager worker running heavy local Media3 / batch jobs inside an Android 14+/15+
 * typed foreground service (`mediaProcessing` on API 35+, `dataSync` on API 29-34).
 */
@HiltWorker
class MediaExportForegroundWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val registry: ToolRegistry,
    private val documentAccessManager: DocumentAccessManager,
    private val workspaceManager: EphemeralWorkspaceManager,
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo(
            title = "WrapKit Local Studio",
            status = "Processing media strictly on-device…",
            progressPct = 0,
        )

    @Suppress("TooGenericExceptionCaught")
    override suspend fun doWork(): Result {
        val destUriStr = inputData.getString(KEY_DEST_URI) ?: return Result.failure()
        val destUri = runCatching { Uri.parse(destUriStr) }.getOrNull() ?: return Result.failure()
        val toolId = inputData.getString(KEY_TOOL_ID)
            ?: return failAndCleanup(destUri, "Missing export tool identifier.")
        val srcUriStr = inputData.getString(KEY_SOURCE_URI)
            ?: return failAndCleanup(destUri, "Missing source file reference.")
        val engine = registry.getEngine(toolId)
            ?: return failAndCleanup(destUri, "Export engine unavailable.")

        val title = "WrapKit · ${engine.definition.title}"
        runCatching {
            setForeground(createForegroundInfo(title, "Preparing local workspace…", 5))
        }

        val srcUri = runCatching { Uri.parse(srcUriStr) }.getOrNull()
            ?: return failAndCleanup(destUri, "Invalid source URI.")
        val source = documentAccessManager.inspectUri(srcUri, engine.definition.resourcePolicy)
            .getOrElse { err ->
                return failAndCleanup(destUri, SafWriteCleaner.userMessageForFailure("Cannot read source", err))
            }

        val options = buildMap {
            inputData.keyValueMap.forEach { (k, v) ->
                if (k.startsWith(OPT_PREFIX) && v != null) {
                    put(k.removePrefix(OPT_PREFIX), v.toString())
                }
            }
        }

        @Suppress("UNCHECKED_CAST")
        val typedEngine = engine as ToolEngine<ToolInput, ToolOutput>

        return workspaceManager.withJobWorkspace(encryptTempArtifacts = engine.definition.isSensitive) { workspace ->
            try {
                val workerCoroutineContext = kotlin.coroutines.coroutineContext
                val execCtx = object : ToolExecutionContext {
                    override val coroutineContext = workerCoroutineContext
                    override val workspace = workspace
                    override val policy = engine.definition.resourcePolicy
                    override val progress = ProgressReporter { fraction, msg ->
                        val pct = (fraction * 100).toInt().coerceIn(0, 100)
                        runCatching { setForeground(createForegroundInfo(title, msg, pct)) }
                    }
                    override fun checkCancelled() {
                        if (isStopped) throw CancellationException("Worker cancelled")
                    }
                }

                when (val res = typedEngine.execute(ToolInput.SingleFile(source, options), execCtx)) {
                    is ToolResult.Success -> {
                        val artifactFile: File = when (val out = res.output) {
                            is ToolOutput.FileResult -> out.artifacts.firstOrNull()?.file
                            is ToolOutput.ImagePreviewResult -> out.artifact.file
                            else -> null
                        } ?: return@withJobWorkspace failAndCleanup(destUri, "Export produced no output file.")

                        documentAccessManager.writeToSafDestination(artifactFile, destUri)
                            .getOrElse { err ->
                                return@withJobWorkspace failAndCleanup(
                                    destUri,
                                    SafWriteCleaner.userMessageForFailure("Export write failed", err),
                                )
                            }
                        Result.success()
                    }
                    is ToolResult.Failure -> failAndCleanup(destUri, res.userMessage)
                }
            } catch (c: CancellationException) {
                documentAccessManager.deleteSafDestination(destUri)
                throw c
            } catch (e: Exception) {
                failAndCleanup(destUri, SafWriteCleaner.userMessageForFailure("Export error", e))
            }
        }
    }

    private suspend fun failAndCleanup(destUri: Uri, errorMsg: String): Result {
        documentAccessManager.deleteSafDestination(destUri)
        return Result.failure(Data.Builder().putString(KEY_ERROR, errorMsg).build())
    }

    internal fun createForegroundInfo(title: String, status: String, progressPct: Int): ForegroundInfo {
        ensureNotificationChannel(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wrapkit_monochrome)
            .setContentTitle(title)
            .setContentText(status)
            .setOngoing(true)
            .setSilent(true)
            .setProgress(100, progressPct, progressPct == 0)
            .build()

        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM -> ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE,
            )
            else -> ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "wrapkit_local_media_work"
        const val NOTIFICATION_ID = 4102
        const val KEY_TOOL_ID = "tool_id"
        const val KEY_SOURCE_URI = "source_uri"
        const val KEY_DEST_URI = "dest_uri"
        const val KEY_ERROR = "error_message"
        private const val OPT_PREFIX = "opt_"

        fun foregroundServiceTypeForCurrentApi(): Int = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
            else -> 0
        }

        fun enqueueMediaJob(
            context: Context,
            toolId: String,
            sourceUri: Uri,
            destUri: Uri,
            options: Map<String, String> = emptyMap(),
        ): UUID {
            val builder = Data.Builder()
                .putString(KEY_TOOL_ID, toolId)
                .putString(KEY_SOURCE_URI, sourceUri.toString())
                .putString(KEY_DEST_URI, destUri.toString())
            options.forEach { (k, v) -> builder.putString("$OPT_PREFIX$k", v) }

            val request = OneTimeWorkRequestBuilder<MediaExportForegroundWorker>()
                .setInputData(builder.build())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueue(request)
            return request.id
        }

        private fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID,
                            "Local Media Processing",
                            NotificationManager.IMPORTANCE_LOW,
                        ).apply {
                            description = "Shows progress for local offline video/audio processing jobs."
                        },
                    )
                }
            }
        }
    }
}
