package dev.wrapkit.engines.platform

import com.google.common.truth.Truth.assertThat
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.graphics.optionalcontent.PDOptionalContentGroup
import com.tom_roush.pdfbox.pdmodel.graphics.optionalcontent.PDOptionalContentProperties
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

/**
 * Milestone 4B JVM Adversarial PDF Security Tests:
 * Verifies structural removal of annotations, AcroForm fields, hidden OCG layers, XMP streams,
 * DocumentInformation dictionaries, and raw-byte leak scanning without relying on Android assets.
 * (Full rasterization + PDFTextStripper redaction E2E is verified on real Android ART in WrapKitEndToEndUiTest.)
 */
class PdfRedactionSecurityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `sanitization auditor strips metadata, annotations, acroform, and hidden OCG layers cleanly`() {
        val rawPdf = tempFolder.newFile("leaky.pdf")
        val cleanedPdf = tempFolder.newFile("cleaned.pdf")

        PDDocument().use { doc ->
            val page = PDPage()
            doc.addPage(page)
            doc.documentInformation = PDDocumentInformation().apply {
                author = "Secret Whistleblower"
                title = "Confidential Internal Memo"
                subject = "TOP_SECRET_999"
            }
            doc.documentCatalog.metadata = PDMetadata(
                doc,
                ByteArrayInputStream("<x:xmpmeta>SecretXmpToken</x:xmpmeta>".toByteArray(StandardCharsets.UTF_8)),
            )
            doc.documentCatalog.cosObject.setItem(COSName.ACRO_FORM, COSDictionary())
            doc.documentCatalog.ocProperties = PDOptionalContentProperties().apply {
                addGroup(PDOptionalContentGroup("HiddenLayer"))
            }
            page.annotations.add(
                PDAnnotationText().apply {
                    contents = "Hidden Annotation Comment"
                },
            )
            doc.save(rawPdf)
        }

        // Unredacted PDF must FAIL verification because metadata, form, OCG, annotation, and forbidden strings exist
        val preAudit = PdfSanitizationAuditor.verifySanitizedOutput(
            rawPdf,
            listOf("Secret Whistleblower", "TOP_SECRET_999", "Hidden Annotation Comment", "SecretXmpToken"),
            runTextStripper = false,
        )
        assertThat(preAudit.passed).isFalse()
        assertThat(preAudit.hasDocumentInfo).isTrue()
        assertThat(preAudit.hasMetadataStream).isTrue()
        assertThat(preAudit.annotationCount).isEqualTo(1)
        assertThat(preAudit.hasAcroForm).isTrue()
        assertThat(preAudit.hasHiddenLayers).isTrue()
        assertThat(preAudit.leakedTerms).containsAtLeast("Secret Whistleblower", "TOP_SECRET_999", "SecretXmpToken")

        // Structural strip purges interactive / hidden dictionaries cleanly
        PDDocument.load(rawPdf).use { loaded ->
            PdfSanitizationAuditor.stripInteractiveStructures(loaded)
            loaded.save(cleanedPdf)
        }
        val postAudit = PdfSanitizationAuditor.verifySanitizedOutput(
            cleanedPdf,
            listOf("Secret Whistleblower", "TOP_SECRET_999", "Hidden Annotation Comment", "SecretXmpToken"),
            runTextStripper = false,
        )
        assertThat(postAudit.passed).isTrue()
        assertThat(postAudit.hasDocumentInfo).isFalse()
        assertThat(postAudit.hasMetadataStream).isFalse()
        assertThat(postAudit.annotationCount).isEqualTo(0)
        assertThat(postAudit.hasAcroForm).isFalse()
        assertThat(postAudit.hasHiddenLayers).isFalse()
        assertThat(postAudit.leakedTerms).isEmpty()
    }
}
