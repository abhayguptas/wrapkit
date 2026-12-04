package dev.wrapkit.engines.platform

import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.model.EphemeralJobWorkspace
import dev.wrapkit.core.model.InputStreamSource
import dev.wrapkit.core.model.ProgressReporter
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

class MediaExportOutOfSpaceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `remux export hitting ENOSPC cleans workspace partial files and keeps original untouched`() = runTest {
        val originalBytes = "FAKE_ORIGINAL_VIDEO_BYTES".encodeToByteArray()
        val originalGalleryFile = tempFolder.newFile("DCIM_original_clip.mp4").apply {
            writeBytes(originalBytes)
        }
        val workspaceDir = tempFolder.newFolder("ephemeral_work_job")
        val ctx = object : ToolExecutionContext {
            override val coroutineContext: CoroutineContext = EmptyCoroutineContext
            override val workspace = object : EphemeralJobWorkspace {
                override val rootDir: File = workspaceDir
                override fun allocateTempFile(prefix: String, suffix: String): File =
                    File.createTempFile(prefix, suffix, workspaceDir)
            }
            override val progress = ProgressReporter { _, _ -> }
            override val policy = ResourcePolicy()
            override fun checkCancelled() = Unit
        }

        val input = ToolInput.SingleFile(
            file = InputStreamSource(
                id = "vid-1",
                displayName = "DCIM_original_clip.mp4",
                declaredMimeType = "video/mp4",
                detectedType = WrapKitFileType.VIDEO,
                byteSize = originalBytes.size.toLong(),
                openBytes = { originalBytes },
                copyToFile = { target ->
                    target.writeBytes(originalBytes.copyOfRange(0, 8))
                    throw IOException("write failed: ENOSPC (No space left on device)")
                },
            ),
        )

        val result = MediaMetadataStripRemuxEngine().execute(input, ctx)
        assertThat(result).isInstanceOf(ToolResult.Failure::class.java)
        val failure = result as ToolResult.Failure
        assertThat(failure.diagnosticCode).isEqualTo("OUT_OF_SPACE")
        assertThat(failure.userMessage).contains("original file was not modified")
        assertThat(workspaceDir.listFiles().orEmpty()).isEmpty()
        assertThat(originalGalleryFile.exists()).isTrue()
        assertThat(originalGalleryFile.readBytes()).isEqualTo(originalBytes)
    }
}
