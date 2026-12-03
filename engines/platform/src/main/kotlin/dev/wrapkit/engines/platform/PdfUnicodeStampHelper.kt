package dev.wrapkit.engines.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import kotlin.math.ceil

/**
 * Renders vector ASCII stamps directly in PDFBox or shapes complex Indic/Unicode scripts
 * (Devanagari, Tamil, Bengali, Arabic, ₹) via Android HarfBuzz StaticLayout into a crisp transparent XObject.
 */
internal object PdfUnicodeStampHelper {

    fun isWinAnsi(text: String): Boolean =
        text.all { ch -> ch.code in 0x20..0x7E }

    fun drawCenteredHorizontal(
        doc: PDDocument,
        cs: PDPageContentStream,
        text: String,
        fontSizePt: Float,
        r: Int,
        g: Int,
        b: Int,
        centerX: Float,
        baselineY: Float,
    ) {
        if (text.isEmpty()) return
        if (isWinAnsi(text)) {
            val font = PDType1Font.HELVETICA
            val textW = font.getStringWidth(text) / 1000f * fontSizePt
            cs.beginText()
            cs.setFont(font, fontSizePt)
            cs.setNonStrokingColor(r, g, b)
            cs.newLineAtOffset(centerX - textW / 2f, baselineY)
            cs.showText(text)
            cs.endText()
            return
        }
        val (bitmap, widthPt, heightPt) = rasterizeShapedText(
            text = text,
            fontSizePt = fontSizePt,
            colorArgb = Color.rgb(r, g, b),
            bold = false,
            angleDeg = 0f,
        )
        val xObj = LosslessFactory.createFromImage(doc, bitmap)
        bitmap.recycle()
        cs.drawImage(xObj, centerX - widthPt / 2f, baselineY - heightPt * 0.25f, widthPt, heightPt)
    }

    fun drawRotatedWatermark(
        doc: PDDocument,
        page: PDPage,
        cs: PDPageContentStream,
        text: String,
        fontSizePt: Float,
        alpha: Float,
        angleDeg: Double,
    ) {
        if (text.isEmpty()) return
        val box = page.mediaBox
        val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = alpha }
        cs.setGraphicsStateParameters(gs)
        if (isWinAnsi(text)) {
            val font = PDType1Font.HELVETICA_BOLD
            cs.setNonStrokingColor(0.35f, 0.38f, 0.42f)
            cs.beginText()
            cs.setFont(font, fontSizePt)
            val textMatrix = Matrix.getRotateInstance(Math.toRadians(angleDeg), box.width * 0.20f, box.height * 0.35f)
            cs.setTextMatrix(textMatrix)
            cs.showText(text)
            cs.endText()
            return
        }
        val (bitmap, widthPt, heightPt) = rasterizeShapedText(
            text = text,
            fontSizePt = fontSizePt,
            colorArgb = Color.rgb(89, 97, 107),
            bold = true,
            angleDeg = (-angleDeg).toFloat(),
        )
        val xObj = LosslessFactory.createFromImage(doc, bitmap)
        bitmap.recycle()
        val drawX = (box.lowerLeftX + (box.width - widthPt) / 2f).coerceAtLeast(box.lowerLeftX + 12f)
        val drawY = (box.lowerLeftY + (box.height - heightPt) / 2f).coerceAtLeast(box.lowerLeftY + 12f)
        cs.drawImage(xObj, drawX, drawY, widthPt, heightPt)
    }

    private fun rasterizeShapedText(
        text: String,
        fontSizePt: Float,
        colorArgb: Int,
        bold: Boolean,
        angleDeg: Float,
    ): Triple<Bitmap, Float, Float> {
        val scale = 3.0f
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            textSize = fontSizePt * scale
            typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val desiredW = ceil(StaticLayout.getDesiredWidth(text, tp).toDouble()).toInt().coerceAtLeast(8)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, desiredW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(true)
            .build()
        val pad = (12 * scale).toInt()
        val rawW = layout.width + pad * 2
        val rawH = layout.height + pad * 2

        val flat = Bitmap.createBitmap(rawW, rawH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flat)
        canvas.translate(pad.toFloat(), pad.toFloat())
        layout.draw(canvas)

        val resultBitmap = if (angleDeg != 0f) {
            val mat = android.graphics.Matrix().apply { postRotate(angleDeg) }
            val rotated = Bitmap.createBitmap(flat, 0, 0, flat.width, flat.height, mat, true)
            flat.recycle()
            rotated
        } else {
            flat
        }
        return Triple(resultBitmap, resultBitmap.width / scale, resultBitmap.height / scale)
    }
}
