package com.example.data.document

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Xml
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipInputStream

enum class AttachmentKind(val label: String) {
    IMAGE("Image"),
    PDF("PDF Document"),
    DOCX("Word Document (.docx)"),
    TXT("Text Document"),
}

data class ParsedAttachment(
    val id: String,
    val displayName: String,
    val kind: AttachmentKind,
    val mimeType: String,
    val sizeBytes: Long,
    val images: List<Bitmap> = emptyList(),
    val extractedText: String? = null,
    val pageCount: Int = 0,
    val summaryNote: String = "",
)

sealed interface AttachmentParseResult {
    data class Success(val attachment: ParsedAttachment) : AttachmentParseResult
    data class Rejected(val reason: String) : AttachmentParseResult
}

data class FileValidationOutcome(
    val valid: Boolean,
    val kind: AttachmentKind? = null,
    val normalizedMimeType: String = "",
    val rejectionReason: String? = null,
)

class DocumentAttachmentParser(context: Context) {
    private val appContext = context.applicationContext

    suspend fun parseUri(uri: Uri): AttachmentParseResult = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val (fileName, reportedSize) = queryDisplayNameAndSize(resolver, uri)
        val mimeType = resolver.getType(uri).orEmpty()

        val metaCheck = validateFileMetadata(
            fileName = fileName,
            mimeType = mimeType,
            sizeBytes = reportedSize,
            maxBytes = MAX_FILE_BYTES,
        )
        if (!metaCheck.valid || metaCheck.kind == null) {
            return@withContext AttachmentParseResult.Rejected(
                metaCheck.rejectionReason ?: "Unsupported or unreadable file. No upload credit was used."
            )
        }

        try {
            when (metaCheck.kind) {
                AttachmentKind.IMAGE -> parseImage(resolver, uri, fileName, metaCheck.normalizedMimeType, reportedSize)
                AttachmentKind.TXT -> parseText(resolver, uri, fileName, metaCheck.normalizedMimeType)
                AttachmentKind.DOCX -> parseDocx(resolver, uri, fileName, metaCheck.normalizedMimeType)
                AttachmentKind.PDF -> parsePdf(resolver, uri, fileName, metaCheck.normalizedMimeType, reportedSize)
            }
        } catch (e: SecurityException) {
            AttachmentParseResult.Rejected(
                "Permission denied or password-protected file ($fileName). No upload credit was used."
            )
        } catch (e: OutOfMemoryError) {
            AttachmentParseResult.Rejected(
                "File '$fileName' exceeds available device memory. Try a smaller file. No upload credit was used."
            )
        } catch (e: Exception) {
            AttachmentParseResult.Rejected(
                "Could not read '$fileName': ${e.localizedMessage ?: "corrupted or unsupported contents"}. No upload credit was used."
            )
        }
    }

    private fun parseImage(
        resolver: ContentResolver,
        uri: Uri,
        fileName: String,
        mimeType: String,
        reportedSize: Long,
    ): AttachmentParseResult {
        val actualSize = if (reportedSize > 0L) reportedSize else measureStreamBytes(resolver, uri, MAX_FILE_BYTES + 1)
        if (actualSize <= 0L) {
            return AttachmentParseResult.Rejected("Image file '$fileName' is empty. No upload credit was used.")
        }
        if (actualSize > MAX_FILE_BYTES) {
            return AttachmentParseResult.Rejected("Image '$fileName' exceeds the 15 MB per-file limit. No upload credit was used.")
        }

        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.isMutableRequired = false
                val w = info.size.width
                val h = info.size.height
                if (w > MAX_IMAGE_DIMENSION || h > MAX_IMAGE_DIMENSION) {
                    val ratio = minOf(MAX_IMAGE_DIMENSION.toFloat() / w, MAX_IMAGE_DIMENSION.toFloat() / h)
                    decoder.setTargetSize(
                        (w * ratio).toInt().coerceAtLeast(1),
                        (h * ratio).toInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIMENSION)
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return AttachmentParseResult.Rejected("Unable to decode image '$fileName'. No upload credit was used.")
            scaleDownBitmap(decoded, MAX_IMAGE_DIMENSION)
        }

        return AttachmentParseResult.Success(
            ParsedAttachment(
                id = "${uri.hashCode()}_${System.nanoTime()}",
                displayName = fileName,
                kind = AttachmentKind.IMAGE,
                mimeType = mimeType,
                sizeBytes = actualSize,
                images = listOf(bitmap),
                summaryNote = "${bitmap.width}x${bitmap.height}px image ready",
            )
        )
    }

    private fun parseText(
        resolver: ContentResolver,
        uri: Uri,
        fileName: String,
        mimeType: String,
    ): AttachmentParseResult {
        val rawBytes = readBoundedBytes(resolver, uri, MAX_FILE_BYTES)
            ?: return AttachmentParseResult.Rejected("Text file '$fileName' exceeds the 15 MB limit. No upload credit was used.")
        if (rawBytes.isEmpty()) {
            return AttachmentParseResult.Rejected("Text file '$fileName' is empty. No upload credit was used.")
        }
        val decoded = String(rawBytes, StandardCharsets.UTF_8).trim()
        if (decoded.isBlank()) {
            return AttachmentParseResult.Rejected("Text file '$fileName' contains no readable text. No upload credit was used.")
        }
        val truncated = decoded.length > MAX_EXTRACTED_CHARS
        val finalContent = if (truncated) {
            decoded.take(MAX_EXTRACTED_CHARS) + "\n[Truncated at $MAX_EXTRACTED_CHARS characters for model context]"
        } else {
            decoded
        }
        return AttachmentParseResult.Success(
            ParsedAttachment(
                id = "${uri.hashCode()}_${System.nanoTime()}",
                displayName = fileName,
                kind = AttachmentKind.TXT,
                mimeType = mimeType,
                sizeBytes = rawBytes.size.toLong(),
                extractedText = finalContent,
                summaryNote = "${decoded.length} chars loaded" + if (truncated) " (truncated)" else "",
            )
        )
    }

    private fun parseDocx(
        resolver: ContentResolver,
        uri: Uri,
        fileName: String,
        mimeType: String,
    ): AttachmentParseResult {
        val rawBytes = readBoundedBytes(resolver, uri, MAX_FILE_BYTES)
            ?: return AttachmentParseResult.Rejected("DOCX file '$fileName' exceeds the 15 MB limit. No upload credit was used.")
        if (rawBytes.isEmpty()) {
            return AttachmentParseResult.Rejected("DOCX file '$fileName' is empty. No upload credit was used.")
        }

        val extracted = rawBytes.inputStream().use { extractDocxTextFromZipStream(it) }
        if (extracted.isBlank()) {
            return AttachmentParseResult.Rejected(
                "Could not find readable text inside '$fileName'. Ensure it is an unencrypted .docx document. No upload credit was used."
            )
        }
        val truncated = extracted.length > MAX_EXTRACTED_CHARS
        val finalText = if (truncated) {
            extracted.take(MAX_EXTRACTED_CHARS) + "\n[Truncated at $MAX_EXTRACTED_CHARS characters]"
        } else {
            extracted
        }
        return AttachmentParseResult.Success(
            ParsedAttachment(
                id = "${uri.hashCode()}_${System.nanoTime()}",
                displayName = fileName,
                kind = AttachmentKind.DOCX,
                mimeType = mimeType,
                sizeBytes = rawBytes.size.toLong(),
                extractedText = finalText,
                summaryNote = "DOCX (${extracted.length} chars extracted)",
            )
        )
    }

    private fun parsePdf(
        resolver: ContentResolver,
        uri: Uri,
        fileName: String,
        mimeType: String,
        reportedSize: Long,
    ): AttachmentParseResult {
        val actualSize = if (reportedSize > 0L) reportedSize else measureStreamBytes(resolver, uri, MAX_FILE_BYTES + 1)
        if (actualSize <= 0L) {
            return AttachmentParseResult.Rejected("PDF file '$fileName' is empty. No upload credit was used.")
        }
        if (actualSize > MAX_FILE_BYTES) {
            return AttachmentParseResult.Rejected("PDF '$fileName' exceeds the 15 MB limit. No upload credit was used.")
        }

        val pfd = resolver.openFileDescriptor(uri, "r")
            ?: return AttachmentParseResult.Rejected("Unable to open PDF '$fileName'. No upload credit was used.")

        return pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val totalPages = renderer.pageCount
                if (totalPages <= 0) {
                    return@use AttachmentParseResult.Rejected(
                        "PDF '$fileName' has 0 readable pages. No upload credit was used."
                    )
                }
                val pagesToRender = minOf(totalPages, MAX_PDF_PAGES_RENDERED)
                val renderedBitmaps = ArrayList<Bitmap>(pagesToRender)
                for (index in 0 until pagesToRender) {
                    renderer.openPage(index).use { page ->
                        val ratio = minOf(
                            MAX_PDF_DIMENSION.toFloat() / page.width.coerceAtLeast(1),
                            MAX_PDF_DIMENSION.toFloat() / page.height.coerceAtLeast(1),
                            2.0f,
                        )
                        val targetW = (page.width * ratio).toInt().coerceAtLeast(200)
                        val targetH = (page.height * ratio).toInt().coerceAtLeast(200)
                        val bitmap = createBitmap(targetW, targetH)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        renderedBitmaps.add(bitmap)
                    }
                }
                val note = if (totalPages > MAX_PDF_PAGES_RENDERED) {
                    "PDF ($pagesToRender of $totalPages pages rendered for AI)"
                } else {
                    "PDF ($totalPages page${if (totalPages == 1) "" else "s"} ready)"
                }
                AttachmentParseResult.Success(
                    ParsedAttachment(
                        id = "${uri.hashCode()}_${System.nanoTime()}",
                        displayName = fileName,
                        kind = AttachmentKind.PDF,
                        mimeType = mimeType,
                        sizeBytes = actualSize,
                        images = renderedBitmaps,
                        pageCount = totalPages,
                        summaryNote = note,
                    )
                )
            }
        }
    }

    private fun queryDisplayNameAndSize(resolver: ContentResolver, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    val queried = cursor.getString(nameIdx)
                    if (!queried.isNullOrBlank()) name = queried
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    private fun readBoundedBytes(resolver: ContentResolver, uri: Uri, maxBytes: Long): ByteArray? {
        val stream = resolver.openInputStream(uri) ?: return ByteArray(0)
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return@use null
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun measureStreamBytes(resolver: ContentResolver, uri: Uri, cap: Long): Long {
        val stream = resolver.openInputStream(uri) ?: return 0L
        return stream.use { input ->
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total >= cap) break
            }
            total
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        while (width / inSampleSize > maxDim * 2 || height / inSampleSize > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleDownBitmap(source: Bitmap, maxDimension: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= maxDimension && height <= maxDimension) return source
        val ratio = minOf(maxDimension.toFloat() / width, maxDimension.toFloat() / height)
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return source.scale(newW, newH)
    }

    companion object {
        const val MAX_FILE_BYTES: Long = 15L * 1024L * 1024L
        const val MAX_TOTAL_BATCH_BYTES: Long = 40L * 1024L * 1024L
        const val MAX_PREMIUM_FILES_PER_TURN: Int = 4
        const val MAX_IMAGE_DIMENSION: Int = 1280
        const val MAX_PDF_DIMENSION: Int = 1200
        const val MAX_PDF_PAGES_RENDERED: Int = 4
        const val MAX_EXTRACTED_CHARS: Int = 45_000

        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif")
        private val TEXT_EXTENSIONS = setOf("txt", "md", "csv")

        fun validateFileMetadata(
            fileName: String,
            mimeType: String?,
            sizeBytes: Long,
            maxBytes: Long = MAX_FILE_BYTES,
        ): FileValidationOutcome {
            val cleanName = fileName.trim()
            val ext = cleanName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val cleanMime = mimeType.orEmpty().trim().lowercase(Locale.ROOT)

            if (sizeBytes == 0L) {
                return FileValidationOutcome(
                    valid = false,
                    rejectionReason = "Selected file '$cleanName' is empty (0 bytes). No upload credit was used.",
                )
            }
            if (sizeBytes > maxBytes) {
                val mb = maxBytes / (1024 * 1024)
                return FileValidationOutcome(
                    valid = false,
                    rejectionReason = "File '$cleanName' exceeds the ${mb} MB per-file limit. No upload credit was used.",
                )
            }

            if (ext == "doc" || cleanMime == "application/msword") {
                return FileValidationOutcome(
                    valid = false,
                    rejectionReason = "Legacy binary .doc files are not supported. Save as .docx, .pdf, or .txt. No upload credit was used.",
                )
            }

            val kind = when {
                cleanMime.startsWith("image/") || ext in IMAGE_EXTENSIONS -> AttachmentKind.IMAGE
                cleanMime == "application/pdf" || ext == "pdf" -> AttachmentKind.PDF
                cleanMime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ||
                    ext == "docx" -> AttachmentKind.DOCX
                cleanMime == "text/plain" || cleanMime == "text/markdown" || cleanMime == "text/csv" ||
                    ext in TEXT_EXTENSIONS -> AttachmentKind.TXT
                else -> null
            }

            if (kind == null) {
                return FileValidationOutcome(
                    valid = false,
                    rejectionReason = "Unsupported file type '$cleanName'. Supported formats: PDF, DOCX, TXT, and images. No upload credit was used.",
                )
            }

            val resolvedMime = cleanMime.ifBlank {
                when (kind) {
                    AttachmentKind.IMAGE -> "image/jpeg"
                    AttachmentKind.PDF -> "application/pdf"
                    AttachmentKind.DOCX -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    AttachmentKind.TXT -> "text/plain"
                }
            }

            return FileValidationOutcome(
                valid = true,
                kind = kind,
                normalizedMimeType = resolvedMime,
            )
        }

        fun extractDocxTextFromZipStream(stream: InputStream): String {
            ZipInputStream(stream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                        return parseWordDocumentXml(zip)
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            return ""
        }

        fun parseWordDocumentXml(xmlStream: InputStream): String {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(xmlStream, StandardCharsets.UTF_8.name())
            val sb = StringBuilder()
            var eventType = parser.eventType
            var insideTextNode = false
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name
                        if (name == "w:t" || name == "t") {
                            insideTextNode = true
                        } else if (name == "w:tab" || name == "tab") {
                            sb.append(' ')
                        } else if (name == "w:br" || name == "br") {
                            sb.append('\n')
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (insideTextNode) {
                            sb.append(parser.text)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name
                        if (name == "w:t" || name == "t") {
                            insideTextNode = false
                        } else if (name == "w:p" || name == "p") {
                            sb.append('\n')
                        }
                    }
                }
                eventType = parser.next()
            }
            return sb.toString().replace(Regex("\\n{3,}"), "\n\n").trim()
        }
    }
}
