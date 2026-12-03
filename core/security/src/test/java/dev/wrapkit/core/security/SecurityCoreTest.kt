package dev.wrapkit.core.security

import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SecurityCoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `magic byte sniffer detects spoofed extensions accurately`() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertThat(MagicByteSniffer.detect(pngHeader, "text/plain", "evil.txt"))
            .isEqualTo(WrapKitFileType.IMAGE)

        val pdfHeader = "%PDF-1.7\n".encodeToByteArray()
        assertThat(MagicByteSniffer.detect(pdfHeader, null, "photo.jpg"))
            .isEqualTo(WrapKitFileType.PDF)

        val svgBytes = "<svg xmlns='http://www.w3.org/2000/svg'><rect/></svg>".encodeToByteArray()
        assertThat(MagicByteSniffer.detect(svgBytes, null, "icon.svg"))
            .isEqualTo(WrapKitFileType.SVG)
    }

    @Test
    fun `zip security guard blocks zip-slip path traversal`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("../../etc/passwd"))
            zos.write("root:x:0:0".encodeToByteArray())
            zos.closeEntry()
        }

        val dest = tempFolder.newFolder("extract")
        var thrown: SecurityException? = null
        try {
            ZipSecurityGuard.safeExtract(ByteArrayInputStream(baos.toByteArray()), dest)
        } catch (e: ZipSecurityGuard.ZipSecurityException) {
            thrown = e
        }
        assertThat(thrown).isNotNull()
        assertThat(thrown!!.message).contains("Zip-Slip")
    }

    @Test
    fun `zip security guard blocks decompression bomb exceeding ratio and bytes`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("bomb.txt"))
            zos.write(ByteArray(256 * 1024) { 'A'.code.toByte() })
            zos.closeEntry()
        }
        val dest = tempFolder.newFolder("bomb")
        var thrown: ZipSecurityGuard.ZipSecurityException? = null
        try {
            ZipSecurityGuard.safeExtract(
                zipStream = ByteArrayInputStream(baos.toByteArray()),
                destinationDir = dest,
                policy = ZipSecurityGuard.Policy(maxUncompressedBytes = 64 * 1024),
            )
        } catch (e: ZipSecurityGuard.ZipSecurityException) {
            thrown = e
        }
        assertThat(thrown).isNotNull()
        assertThat(thrown!!.message).contains("max uncompressed size")
    }

    @Test
    fun `markup sanitizer strips script, foreignObject, events, and external refs`() {
        val maliciousSvg = """
            <svg onload="alert(1)">
              <script>fetch('https://evil.example')</script>
              <foreignObject><body xmlns="http://www.w3.org/1999/xhtml"><img src="https://evil.example/x.png"/></body></foreignObject>
              <a href="javascript:alert(2)"><rect width="10" height="10" style="fill:url('https://evil.example/a')"/></a>
            </svg>
        """.trimIndent()

        val report = MarkupSanitizer.sanitize(maliciousSvg)
        assertThat(report.removedScriptsCount).isEqualTo(1)
        assertThat(report.removedForeignObjectsCount).isEqualTo(1)
        assertThat(report.removedEventHandlersCount).isEqualTo(1)
        assertThat(report.removedExternalRefsCount).isGreaterThan(0)
        assertThat(report.sanitizedMarkup).doesNotContain("<script")
        assertThat(report.sanitizedMarkup).doesNotContain("onload")
        assertThat(report.sanitizedMarkup).doesNotContain("javascript:")
        assertThat(report.sanitizedMarkup).doesNotContain("foreignObject")
    }

    @Test
    fun `linear regex engine evaluates pathological redos pattern quickly without backtracking`() = runTest {
        val evilPattern = "(a+)+$"
        val evilInput = "aaaaaaaaaaaaaaaaaaaaaaaaaaaa!"
        val result = LinearRegexEngine.evaluate(evilPattern, evilInput)
        assertThat(result).isInstanceOf(LinearRegexEngine.RegexExecutionResult.Success::class.java)
        val success = result as LinearRegexEngine.RegexExecutionResult.Success
        assertThat(success.matches).isEmpty()
        assertThat(success.elapsedMillis).isLessThan(200L)
    }

    @Test
    fun `linear regex engine reports helpful error on unsupported backreference`() = runTest {
        val result = LinearRegexEngine.evaluate("(\\w+)\\1", "hello hello")
        assertThat(result).isInstanceOf(LinearRegexEngine.RegexExecutionResult.Error::class.java)
        val err = result as LinearRegexEngine.RegexExecutionResult.Error
        assertThat(err.unsupportedFeatureHint).contains("Backreferences")
    }
}
