package com.empuci.schoolmgt.core.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.print.PrintAttributes
import android.print.PrintManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.print.PrintHelper
import com.empuci.schoolmgt.feature.gate.data.StudentIdCardIssueDto
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream

@Composable
actual fun rememberIdCardExporter(): IdCardExporter {
    val context = LocalContext.current
    return remember(context) { AndroidIdCardExporter(context) }
}

private class AndroidIdCardExporter(private val context: Context) : IdCardExporter {
    override fun save(card: StudentIdCardIssueDto, photoBytes: ByteArray?, assetBytes: Map<String, ByteArray>): String {
        val bitmap = renderCard(card, photoBytes, assetBytes)
        val name = "schoolos-id-${(card.admissionNumber ?: card.studentProfileId ?: "student").replace(Regex("[^A-Za-z0-9_-]"), "_")}.png"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SchoolOS")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create download file")
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: throw IllegalStateException("Could not save ID card")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return "Saved to Pictures/SchoolOS/$name"
    }

    override fun print(card: StudentIdCardIssueDto, photoBytes: ByteArray?, assetBytes: Map<String, ByteArray>) {
        val bitmap = renderCard(card, photoBytes, assetBytes)
        val helper = PrintHelper(context)
        helper.scaleMode = PrintHelper.SCALE_MODE_FIT
        helper.printBitmap("Student ID Card - ${card.studentName ?: "Student"}", bitmap)
    }
}

private fun renderCard(card: StudentIdCardIssueDto, photoBytes: ByteArray?, assetBytes: Map<String, ByteArray>): Bitmap {
    val scale = 2f
    val cardW = (340 * scale).toInt()
    val cardH = (214 * scale).toInt()
    val gap = (24 * scale).toInt()
    val pad = (24 * scale).toInt()
    val width = cardW * 2 + gap + pad * 2
    val height = cardH + pad * 2
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(Color.parseColor("#F1F5F9"))

    val primary = parseColor(card.config?.primaryColor, "#164E63")
    val accent = parseColor(card.config?.accentColor, "#38BDF8")
    val front = RectF(pad.toFloat(), pad.toFloat(), (pad + cardW).toFloat(), (pad + cardH).toFloat())
    val back = RectF((pad + cardW + gap).toFloat(), pad.toFloat(), (pad + cardW + gap + cardW).toFloat(), (pad + cardH).toFloat())

    drawFront(c, front, card, primary, photoBytes, assetBytes)
    drawBack(c, back, card, accent, assetBytes)
    return bmp
}

private fun drawFront(c: Canvas, r: RectF, card: StudentIdCardIssueDto, primary: Int, photoBytes: ByteArray?, assetBytes: Map<String, ByteArray>) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = primary
    c.drawRoundRect(r, dp(r, 16f), dp(r, 16f), paint)

    val logoBytes = card.schoolLogoAssetId?.let { assetBytes[it] }
    val logo = logoBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    val logoRect = RectF(r.left + dp(r,16f), r.top + dp(r,14f), r.left + dp(r,52f), r.top + dp(r,50f))
    if (logo != null) {
        c.drawBitmap(logo, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG))
    } else {
        paint.color = Color.WHITE
        c.drawRoundRect(logoRect, dp(r,6f), dp(r,6f), paint)
        paint.color = primary
        paint.textSize = dp(r,14f); paint.typeface = Typeface.DEFAULT_BOLD; paint.textAlign = Paint.Align.CENTER
        c.drawText((card.schoolName?.take(1) ?: "S").uppercase(), logoRect.centerX(), logoRect.centerY() + dp(r,5f), paint)
    }

    paint.color = Color.WHITE; paint.textAlign = Paint.Align.LEFT; paint.textSize = dp(r,13f); paint.typeface = Typeface.DEFAULT_BOLD
    drawTextWrapped(c, card.schoolName ?: "School", r.left + dp(r,60f), r.top + dp(r,28f), r.width() - dp(r,76f), paint, 2)

    paint.color = Color.argb(90,255,255,255); paint.strokeWidth = dp(r,1f)
    c.drawLine(r.left + dp(r,16f), r.top + dp(r,58f), r.right - dp(r,16f), r.top + dp(r,58f), paint)

    val photoW = dp(r,88f); val photoH = dp(r,108f)
    val photoRect = RectF(r.right - dp(r,16f) - photoW, r.top + dp(r,72f), r.right - dp(r,16f), r.top + dp(r,72f) + photoH)
    val photo = photoBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    paint.style = Paint.Style.FILL; paint.color = Color.WHITE
    c.drawRoundRect(photoRect, dp(r,10f), dp(r,10f), paint)
    if (photo != null) {
        val path = Path(); path.addRoundRect(photoRect, dp(r,10f), dp(r,10f), Path.Direction.CW)
        c.save(); c.clipPath(path)
        c.drawBitmap(photo, null, photoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        c.restore()
    } else {
        paint.color = Color.parseColor("#64748B"); paint.textSize = dp(r,22f); paint.typeface = Typeface.DEFAULT_BOLD; paint.textAlign = Paint.Align.CENTER
        c.drawText(initials(card.studentName), photoRect.centerX(), photoRect.centerY() + dp(r,8f), paint)
    }

    var y = r.top + dp(r,84f)
    val left = r.left + dp(r,16f)
    val maxW = r.width() - dp(r,140f)
    paint.textAlign = Paint.Align.LEFT; paint.color = Color.WHITE; paint.typeface = Typeface.DEFAULT_BOLD; paint.textSize = dp(r,16f)
    y = drawTextWrapped(c, card.studentName ?: "Student", left, y, maxW, paint, 2) + dp(r,8f)
    paint.typeface = Typeface.DEFAULT; paint.textSize = dp(r,10f)
    c.drawText("Admission no. ${card.admissionNumber ?: "-"}", left, y, paint); y += dp(r,16f)
    if (card.config?.showClass != false && !card.classSectionName.isNullOrBlank()) { c.drawText("Class: ${card.classSectionName}", left, y, paint); y += dp(r,16f) }
    if (card.config?.showBranch != false && !card.branchName.isNullOrBlank()) { c.drawText("Campus: ${card.branchName}", left, y, paint); y += dp(r,16f) }
    paint.color = Color.argb(220,255,255,255); paint.textSize = dp(r,9f)
    c.drawText("Student identity card • v${card.cardVersion}", left, y, paint)
}

private fun drawBack(c: Canvas, r: RectF, card: StudentIdCardIssueDto, accent: Int, assetBytes: Map<String, ByteArray>) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = Color.WHITE
    c.drawRoundRect(r, dp(r,16f), dp(r,16f), paint)
    paint.style = Paint.Style.STROKE; paint.color = Color.parseColor("#CBD5E1"); paint.strokeWidth = dp(r,1f)
    c.drawRoundRect(r, dp(r,16f), dp(r,16f), paint)
    paint.style = Paint.Style.FILL

    val qrSize = dp(r,118f)
    val qrRect = RectF(r.left + dp(r,14f), r.top + (r.height()-qrSize)/2, r.left + dp(r,14f)+qrSize, r.top + (r.height()+qrSize)/2)
    paint.color = Color.argb(35, Color.red(accent), Color.green(accent), Color.blue(accent))
    c.drawRoundRect(RectF(qrRect.left-dp(r,6f), qrRect.top-dp(r,6f), qrRect.right+dp(r,6f), qrRect.bottom+dp(r,6f)), dp(r,8f), dp(r,8f), paint)
    val qrBmp = runCatching {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(card.qrPayload, BarcodeFormat.QR_CODE, 512, 512, hints)
        val pixels = IntArray(512*512)
        for (y in 0 until 512) for (x in 0 until 512) pixels[y*512+x] = if (matrix[x,y]) Color.BLACK else Color.WHITE
        Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888).apply { setPixels(pixels,0,512,0,0,512,512) }
    }.getOrNull()
    if (qrBmp != null) c.drawBitmap(qrBmp, null, qrRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    else { paint.color = Color.GRAY; paint.textAlign = Paint.Align.CENTER; paint.textSize = dp(r,14f); c.drawText("QR", qrRect.centerX(), qrRect.centerY(), paint) }

    val tx = qrRect.right + dp(r,14f)
    val maxW = r.right - dp(r,14f) - tx
    var y = r.top + dp(r,24f)
    paint.textAlign = Paint.Align.LEFT; paint.color = Color.parseColor("#0F172A"); paint.typeface = Typeface.DEFAULT_BOLD; paint.textSize = dp(r,11f)
    y = drawTextWrapped(c, card.schoolName ?: "School", tx, y, maxW, paint, 2) + dp(r,6f)
    paint.typeface = Typeface.DEFAULT; paint.color = Color.parseColor("#334155"); paint.textSize = dp(r,8.5f)
    y = drawTextWrapped(c, card.config?.returnInstructions?.ifBlank { "If found, please return this card to the school office." } ?: "If found, please return this card to the school office.", tx, y, maxW, paint, 3) + dp(r,4f)
    card.schoolAddress?.takeIf { it.isNotBlank() }?.let { y = drawTextWrapped(c, it, tx, y, maxW, paint, 2) + dp(r,2f) }
    card.schoolPhone?.takeIf { it.isNotBlank() }?.let { c.drawText("Tel: $it", tx, y, paint); y += dp(r,12f) }
    card.schoolEmail?.takeIf { it.isNotBlank() }?.let { c.drawText(it, tx, y, paint); y += dp(r,12f) }

    // signatures
    val sigY = r.bottom - dp(r,42f)
    val colW = (maxW - dp(r,10f)) / 2
    drawSignature(c, tx, sigY, colW, "Class Teacher", card.classTeacherName ?: "Not assigned", card.teacherSignatureAssetId?.let { assetBytes[it] }, null, r)
    drawSignature(c, tx + colW + dp(r,10f), sigY, colW, card.headTeacherTitle ?: "Head Teacher", card.headTeacherName ?: "Not assigned", card.headTeacherSignatureAssetId?.let { assetBytes[it] }, card.schoolStampAssetId?.let { assetBytes[it] }, r)
}

private fun drawSignature(c: Canvas, x: Float, y: Float, w: Float, title: String, name: String, sigBytes: ByteArray?, stampBytes: ByteArray?, r: RectF) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val lineY = y + dp(r,18f)
    val sigBmp = sigBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    if (sigBmp != null) {
        val dst = RectF(x, y - dp(r,10f), x + w, lineY)
        c.drawBitmap(sigBmp, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    } else {
        paint.color = Color.parseColor("#334155"); paint.textSize = dp(r,8f); paint.typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC); paint.textAlign = Paint.Align.LEFT
        c.drawText(name, x, lineY - dp(r,3f), paint)
    }
    paint.color = Color.parseColor("#94A3B8"); paint.strokeWidth = dp(r,0.8f)
    c.drawLine(x, lineY, x + w, lineY, paint)
    paint.color = Color.parseColor("#0F172A"); paint.textSize = dp(r,7f); paint.typeface = Typeface.DEFAULT_BOLD; paint.textAlign = Paint.Align.LEFT
    c.drawText(name, x, lineY + dp(r,10f), paint)
    paint.color = Color.parseColor("#475569"); paint.typeface = Typeface.DEFAULT; paint.textSize = dp(r,6.5f)
    c.drawText(title, x, lineY + dp(r,20f), paint)

    val stampBmp = stampBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    if (stampBmp != null) {
        val stampRect = RectF(x + w - dp(r,42f), y - dp(r,26f), x + w + dp(r,6f), y + dp(r,18f))
        val m = Matrix(); m.setRectToRect(RectF(0f,0f,stampBmp.width.toFloat(), stampBmp.height.toFloat()), stampRect, Matrix.ScaleToFit.CENTER)
        m.postRotate(-12f, stampRect.centerX(), stampRect.centerY())
        paint.alpha = 200
        c.drawBitmap(stampBmp, m, paint)
        paint.alpha = 255
    }
}

private fun drawTextWrapped(c: Canvas, text: String, x: Float, y: Float, maxWidth: Float, paint: Paint, maxLines: Int): Float {
    val words = text.split(Regex("\\s+"))
    var line = ""
    var yy = y
    var lines = 0
    for (word in words) {
        val candidate = if (line.isEmpty()) word else "$line $word"
        if (paint.measureText(candidate) > maxWidth && line.isNotEmpty()) {
            c.drawText(line, x, yy, paint)
            yy += paint.textSize + dpFromPaint(paint, 3f)
            line = word
            lines++
            if (lines >= maxLines) { if (line.isNotEmpty()) c.drawText(line.take(40), x, yy, paint); return yy }
        } else line = candidate
    }
    if (line.isNotEmpty()) { c.drawText(line, x, yy, paint); lines++ }
    return if (lines == 0) y else y + (lines - 1) * (paint.textSize + dpFromPaint(paint, 3f))
}

private fun initials(name: String?): String = name?.trim()?.split(Regex("\\s+"))?.filter { it.isNotBlank() }?.take(2)?.mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }?.joinToString("").orEmpty().ifBlank { "S" }
private fun parseColor(value: String?, fallback: String): Int = runCatching { Color.parseColor(if (value.isNullOrBlank()) fallback else value) }.getOrDefault(Color.parseColor(fallback))
private fun dp(r: RectF, v: Float): Float = v * 2f // scale baked in
private fun dpFromPaint(p: Paint, v: Float): Float = v * 2f
