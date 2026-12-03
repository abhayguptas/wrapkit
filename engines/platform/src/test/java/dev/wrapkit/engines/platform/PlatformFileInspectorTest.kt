package dev.wrapkit.engines.platform

import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.model.EphemeralJobWorkspace
import dev.wrapkit.core.model.InputStreamSource
import dev.wrapkit.core.model.ProgressReporter
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

class PlatformFileInspectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `file inspector computes sha256, entropy, and hex dump accurately`() = runTest {
        val sampleBytes = "%PDF-1.7\nHello WrapKit".encodeToByteArray()
        val workspaceDir = tempFolder.newFolder()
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

        val source = InputStreamSource(
            id = "test-1",
            displayName = "sample.pdf",
            declaredMimeType = "application/pdf",
            detectedType = WrapKitFileType.PDF,
            byteSize = sampleBytes.size.toLong(),
            openBytes = { sampleBytes },
            copyToFile = { it.writeBytes(sampleBytes) },
        )

        val engine = FileInspectorEngine()
        val input = ToolInput.SingleFile(source)
        assertThat(engine.validate(input, ResourcePolicy())).isEqualTo(ValidationResult.Valid)

        val res = engine.execute(input, ctx)
        assertThat(res).isInstanceOf(ToolResult.Success::class.java)
        val out = (res as ToolResult.Success).output
        assertThat(out.rawSummaryText).contains("SHA-256")
        assertThat(out.rawSummaryText).contains("25 50 44 46")
        assertThat(out.rawSummaryText).contains("sample.pdf")
    }

    @Test
    fun `zip creator, inspector, safe extractor, and file compare block zip-slip cleanly`() = runTest {
        val workspaceDir = tempFolder.newFolder()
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

        val dataA = "Hello WrapKit ZIP".encodeToByteArray()
        val dataB = "Second local file".encodeToByteArray()
        fun src(id: String, name: String, type: WrapKitFileType, bytes: ByteArray) = InputStreamSource(
            id = id,
            displayName = name,
            declaredMimeType = null,
            detectedType = type,
            byteSize = bytes.size.toLong(),
            openBytes = { bytes },
            copyToFile = { it.writeBytes(bytes) },
        )

        val srcA = src("a", "notes.txt", WrapKitFileType.TEXT, dataA)
        val srcB = src("b", "other.txt", WrapKitFileType.TEXT, dataB)

        val zipRes = ZipCreatorEngine().execute(ToolInput.MultiFile(listOf(srcA, srcB)), ctx) as ToolResult.Success
        val zipBytes = zipRes.output.artifacts.first().file.readBytes()
        val zipSrc = src("z", "bundle.zip", WrapKitFileType.ZIP, zipBytes)

        val inspectRes = ZipBrowserEngine().execute(ToolInput.SingleFile(zipSrc), ctx) as ToolResult.Success
        assertThat(inspectRes.output.rawSummaryText).contains("notes.txt")
        assertThat(inspectRes.output.rawSummaryText).contains("PASS (No traversal flags)")

        val extractRes = ZipSafeExtractorEngine().execute(ToolInput.SingleFile(zipSrc), ctx) as ToolResult.Success
        assertThat(extractRes.output.artifacts).hasSize(2)

        // Malicious Zip-Slip archive should be blocked cleanly with ToolResult.Failure
        val evilBaos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(evilBaos).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("../../etc/evil.txt"))
            zos.write("pwn".toByteArray())
            zos.closeEntry()
        }
        val evilSrc = src("evil", "evil.zip", WrapKitFileType.ZIP, evilBaos.toByteArray())
        val evilExtract = ZipSafeExtractorEngine().execute(ToolInput.SingleFile(evilSrc), ctx)
        assertThat(evilExtract).isInstanceOf(ToolResult.Failure::class.java)
        assertThat((evilExtract as ToolResult.Failure).diagnosticCode).isEqualTo("ZIP_SECURITY_BLOCK")

        // File compare identical vs different
        val sameCmp = FileCompareEngine().execute(ToolInput.MultiFile(listOf(srcA, srcA)), ctx) as ToolResult.Success
        assertThat(sameCmp.output.rawSummaryText).contains("BYTE-IDENTICAL MATCH")
        val diffCmp = FileCompareEngine().execute(ToolInput.MultiFile(listOf(srcA, srcB)), ctx) as ToolResult.Success
        assertThat(diffCmp.output.rawSummaryText).contains("DIFFERENT")
    }
}
