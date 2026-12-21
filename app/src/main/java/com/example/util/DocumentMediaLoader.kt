package com.example.util

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

data class PdfPageBatch(
    val batchIndex: Int,
    val startPage: Int,
    val endPage: Int
) {
    val pageNumbers: IntRange get() = startPage..endPage
    val pageCount: Int get() = (endPage - startPage + 1).coerceAtLeast(1)

    fun formatLabel(totalPages: Int): String =
        if (startPage == endPage) "Page $startPage of $totalPages"
        else "Pages $startPage–$endPage of $totalPages"
}

data class LoadedDocumentMedia(
    val uriString: String,
    val fileName: String,
    val mimeType: String,
    val documentHash: String,
    val pageBitmaps: List<Bitmap>,
    val totalPageCount: Int,
    val fileSizeBytes: Long,
    val pdfBytes: ByteArray? = null,
    val cachedPdfFilePath: String? = null,
    val spreadsheetBytes: ByteArray? = null
) {
    val isPdf: Boolean
        get() = mimeType.equals("application/pdf", ignoreCase = true) ||
            mimeType.equals("application/x-pdf", ignoreCase = true) ||
            fileName.endsWith(".pdf", ignoreCase = true)

    val isSpreadsheet: Boolean
        get() = mimeType.contains("spreadsheet", ignoreCase = true) ||
            mimeType.equals("application/vnd.ms-excel", ignoreCase = true) ||
            mimeType.equals("text/csv", ignoreCase = true) ||
            fileName.endsWith(".xlsx", ignoreCase = true) ||
            fileName.endsWith(".xls", ignoreCase = true) ||
            fileName.endsWith(".csv", ignoreCase = true)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LoadedDocumentMedia) return false
        return uriString == other.uriString &&
            fileName == other.fileName &&
            mimeType == other.mimeType &&
            documentHash == other.documentHash &&
            pageBitmaps == other.pageBitmaps &&
            totalPageCount == other.totalPageCount &&
            fileSizeBytes == other.fileSizeBytes &&
            (pdfBytes contentEquals other.pdfBytes) &&
            cachedPdfFilePath == other.cachedPdfFilePath &&
            (spreadsheetBytes contentEquals other.spreadsheetBytes)
    }

    override fun hashCode(): Int {
        var result = uriString.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + documentHash.hashCode()
        result = 31 * result + pageBitmaps.hashCode()
        result = 31 * result + totalPageCount
        result = 31 * result + fileSizeBytes.hashCode()
        result = 31 * result + (pdfBytes?.contentHashCode() ?: 0)
        result = 31 * result + (cachedPdfFilePath?.hashCode() ?: 0)
        result = 31 * result + (spreadsheetBytes?.contentHashCode() ?: 0)
        return result
    }
}

object DocumentMediaLoader {
    private const val TAG = "DocumentMediaLoader"
    const val MAX_FILE_BYTES = 30L * 1024L * 1024L
    const val MAX_PDF_INLINE_BYTES = 12L * 1024L * 1024L // ~16 MB Base64, safely under Gemini's 20 MB inline payload cap
    const val DEFAULT_PDF_BATCH_SIZE = 2
    const val MAX_PDF_BATCH_SIZE = 3
    private const val MAX_BITMAP_DIMENSION = 1400
    const val OCR_HIGH_DETAIL_DIMENSION = 2200
    private const val MAX_PDF_PREVIEW_PAGES = 6

    fun createPdfBatches(
        totalPages: Int,
        batchSize: Int = DEFAULT_PDF_BATCH_SIZE
    ): List<PdfPageBatch> {
        val safeTotal = totalPages.coerceAtLeast(1)
        val safeBatchSize = batchSize.coerceIn(1, MAX_PDF_BATCH_SIZE)
        val batches = mutableListOf<PdfPageBatch>()
        var start = 1
        var index = 0
        while (start <= safeTotal) {
            val end = minOf(start + safeBatchSize - 1, safeTotal)
            batches.add(PdfPageBatch(batchIndex = index, startPage = start, endPage = end))
            start = end + 1
            index++
        }
        return batches
    }

    suspend fun loadFromUri(context: Context, uri: Uri): Result<LoadedDocumentMedia> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val rawBytes = readUriBytes(resolver, uri)
                require(rawBytes.isNotEmpty()) { "Selected file is empty." }

                val fileName = resolveFileName(resolver, uri)
                val reportedMime = resolver.getType(uri)?.lowercase().orEmpty()
                val resolvedMime = normalizeMimeType(reportedMime, fileName, rawBytes)

                require(isSupportedDocument(resolvedMime, fileName, rawBytes)) {
                    "Unsupported file type (${resolvedMime.ifBlank { "unknown" }}). Please upload JPG, PNG, PDF, Excel (.xlsx), or CSV."
                }

                val documentHash = sha256Hex(rawBytes)
                val isPdf = resolvedMime == "application/pdf"
                val isSheet = resolvedMime.contains("spreadsheet", ignoreCase = true) ||
                    resolvedMime == "application/vnd.ms-excel" ||
                    resolvedMime == "text/csv" ||
                    fileName.endsWith(".xlsx", ignoreCase = true) ||
                    fileName.endsWith(".xls", ignoreCase = true) ||
                    fileName.endsWith(".csv", ignoreCase = true)

                if (isSheet) {
                    LoadedDocumentMedia(
                        uriString = uri.toString(),
                        fileName = fileName,
                        mimeType = resolvedMime.ifBlank { "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" },
                        documentHash = documentHash,
                        pageBitmaps = emptyList(),
                        totalPageCount = 1,
                        fileSizeBytes = rawBytes.size.toLong(),
                        pdfBytes = null,
                        cachedPdfFilePath = null,
                        spreadsheetBytes = rawBytes
                    )
                } else if (isPdf) {
                    val cachedPdfFile = writeCachedPdfFile(context, documentHash, rawBytes)
                    val (previewBitmaps, pageCount) = renderPdfPreviewFromFile(cachedPdfFile, rawBytes.size.toLong())
                    val inlinePdf = if (rawBytes.size <= MAX_PDF_INLINE_BYTES) rawBytes else null
                    require(inlinePdf != null || previewBitmaps.isNotEmpty() || pageCount > 0) {
                        "PDF could not be read or rendered. Please verify the file is not corrupted or encrypted."
                    }
                    LoadedDocumentMedia(
                        uriString = uri.toString(),
                        fileName = if (fileName.endsWith(".pdf", ignoreCase = true)) fileName else "$fileName.pdf",
                        mimeType = "application/pdf",
                        documentHash = documentHash,
                        pageBitmaps = previewBitmaps,
                        totalPageCount = pageCount.coerceAtLeast(1),
                        fileSizeBytes = rawBytes.size.toLong(),
                        pdfBytes = inlinePdf,
                        cachedPdfFilePath = cachedPdfFile.absolutePath
                    )
                } else {
                    val bmp = decodeScaledBitmap(rawBytes)
                    LoadedDocumentMedia(
                        uriString = uri.toString(),
                        fileName = fileName,
                        mimeType = resolvedMime,
                        documentHash = documentHash,
                        pageBitmaps = listOf(bmp),
                        totalPageCount = 1,
                        fileSizeBytes = rawBytes.size.toLong(),
                        pdfBytes = null,
                        cachedPdfFilePath = null
                    )
                }
            }
        }

    /**
     * Renders a specific 1-based inclusive range [startPageOneBased..endPageOneBased] of PDF pages
     * from disk cache so 14-20+ page PDFs never exceed device RAM or AI token limits.
     */
    suspend fun renderPdfPageBatch(
        context: Context?,
        media: LoadedDocumentMedia,
        startPageOneBased: Int,
        endPageOneBased: Int,
        highDetail: Boolean = false,
        onPagePrepared: ((Int) -> Unit)? = null
    ): Result<List<Bitmap>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!media.isPdf) {
                val usable = media.pageBitmaps.filter { !it.isRecycled }
                return@runCatching if (highDetail) {
                    usable.map { enhanceBitmapForTableOcr(it) }
                } else {
                    usable
                }
            }

            val cachedFile = media.cachedPdfFilePath
                ?.let { File(it) }
                ?.takeIf { it.exists() && it.length() > 0L }

            val fallbackFile = if (cachedFile == null && context != null) {
                when {
                    media.pdfBytes != null && media.pdfBytes.isNotEmpty() ->
                        writeCachedPdfFile(context, media.documentHash, media.pdfBytes)
                    media.uriString.isNotBlank() -> runCatching {
                        val bytes = readUriBytes(context.contentResolver, Uri.parse(media.uriString))
                        writeCachedPdfFile(context, media.documentHash, bytes)
                    }.getOrNull()
                    else -> null
                }
            } else null

            val targetFile = cachedFile ?: fallbackFile
            if (targetFile != null && targetFile.exists()) {
                renderRangeFromFile(
                    pdfFile = targetFile,
                    startPageOneBased = startPageOneBased,
                    endPageOneBased = endPageOneBased,
                    highDetail = highDetail,
                    onPagePrepared = onPagePrepared
                )
            } else {
                // Synthetic test fallback if media already holds pre-rendered pageBitmaps
                val usable = media.pageBitmaps.filter { !it.isRecycled }
                if (usable.isNotEmpty()) {
                    val fromIdx = (startPageOneBased - 1).coerceIn(0, usable.lastIndex)
                    val toIdxExclusive = endPageOneBased.coerceIn(fromIdx + 1, usable.size)
                    usable.subList(fromIdx, toIdxExclusive)
                } else {
                    emptyList()
                }
            }
        }
    }

    /**
     * Produces a crisp high-contrast copy optimized for OCR on small Price List fonts and hairline table borders.
     */
    fun enhanceBitmapForTableOcr(source: Bitmap): Bitmap {
        if (source.isRecycled) return source
        val targetWidth = source.width.coerceAtLeast(1)
        val targetHeight = source.height.coerceAtLeast(1)
        val enhanced = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(enhanced)
        canvas.drawColor(Color.WHITE)

        // Slight luminance contrast stretch makes faint borders and small numerals clearer without clipping black text.
        val contrast = 1.24f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val matrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return enhanced
    }

    /**
     * Copies the original PDF into persistent app-internal storage (filesDir/<subFolder>/<safeKey>.pdf)
     * so purchase bill history keeps a durable local copy even after cache cleanup.
     */
    fun persistOriginalPdf(
        context: Context,
        subFolder: String,
        targetKey: String,
        media: LoadedDocumentMedia
    ): String? = runCatching {
        val safeFolder = subFolder.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "purchase_bill_pdfs" }
        val safeKey = targetKey.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80).ifBlank { media.documentHash.take(24) }
        val dir = File(context.filesDir, safeFolder).apply { mkdirs() }
        val dest = File(dir, "$safeKey.pdf")
        if (dest.exists() && dest.length() > 0L) {
            return@runCatching dest.absolutePath
        }
        val cached = media.cachedPdfFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        when {
            cached != null -> {
                cached.inputStream().use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                dest.absolutePath
            }
            media.pdfBytes != null && media.pdfBytes.isNotEmpty() -> {
                dest.writeBytes(media.pdfBytes)
                dest.absolutePath
            }
            media.uriString.isNotBlank() -> {
                val bytes = readUriBytes(context.contentResolver, Uri.parse(media.uriString))
                dest.writeBytes(bytes)
                dest.absolutePath
            }
            else -> null
        }
    }.onFailure { err ->
        Log.w(TAG, "Failed to persist original PDF copy", err)
    }.getOrNull()

    private fun writeCachedPdfFile(context: Context, documentHash: String, pdfBytes: ByteArray): File {
        val cacheDir = File(context.cacheDir, "scanner_pdf_cache").apply { mkdirs() }
        // Prune stale PDFs (> 24h) to keep cache tidy
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        cacheDir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
        val target = File(cacheDir, "${documentHash.take(24)}.pdf")
        if (!target.exists() || target.length() != pdfBytes.size.toLong()) {
            target.writeBytes(pdfBytes)
        }
        return target
    }

    private fun renderRangeFromFile(
        pdfFile: File,
        startPageOneBased: Int,
        endPageOneBased: Int,
        highDetail: Boolean = false,
        onPagePrepared: ((Int) -> Unit)? = null
    ): List<Bitmap> {
        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        return pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val pageCount = renderer.pageCount
                if (pageCount <= 0) {
                    throw IllegalArgumentException("The selected PDF contains no pages.")
                }
                val startIdx = (startPageOneBased - 1).coerceIn(0, pageCount - 1)
                val endIdxInclusive = (endPageOneBased - 1).coerceIn(startIdx, pageCount - 1)
                val bitmaps = mutableListOf<Bitmap>()
                for (i in startIdx..endIdxInclusive) {
                    onPagePrepared?.invoke(i + 1)
                    val rendered = renderSinglePage(
                        renderer = renderer,
                        pageIndexZeroBased = i,
                        maxDimension = if (highDetail) OCR_HIGH_DETAIL_DIMENSION else MAX_BITMAP_DIMENSION,
                        maxScale = if (highDetail) 3.2f else 2.0f
                    )
                    if (highDetail) {
                        val crisp = enhanceBitmapForTableOcr(rendered)
                        if (crisp != rendered && !rendered.isRecycled) {
                            rendered.recycle()
                        }
                        bitmaps.add(crisp)
                    } else {
                        bitmaps.add(rendered)
                    }
                }
                bitmaps
            }
        }
    }

    private fun renderSinglePage(
        renderer: PdfRenderer,
        pageIndexZeroBased: Int,
        maxDimension: Int = MAX_BITMAP_DIMENSION,
        maxScale: Float = 2.0f
    ): Bitmap =
        renderer.openPage(pageIndexZeroBased).use { page ->
            val scale = minOf(
                maxDimension.toFloat() / maxOf(1, page.width),
                maxDimension.toFloat() / maxOf(1, page.height),
                maxScale
            ).coerceAtLeast(0.5f)
            val width = (page.width * scale).toInt().coerceAtLeast(400)
            val height = (page.height * scale).toInt().coerceAtLeast(400)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }

    private fun readUriBytes(resolver: ContentResolver, uri: Uri): ByteArray {
        val stream: InputStream = resolver.openInputStream(uri)
            ?: resolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
            ?: throw IllegalStateException("Unable to open selected file. Please check file permissions or save a local copy.")

        return stream.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(chunk)
                if (read < 0) break
                total += read
                if (total > MAX_FILE_BYTES) {
                    throw IllegalArgumentException("File exceeds 30 MB limit. Please upload a smaller image or PDF.")
                }
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    internal fun normalizeMimeType(reportedMime: String, fileName: String, bytes: ByteArray): String {
        val lowerMime = reportedMime.trim().lowercase()
        val lowerName = fileName.trim().lowercase()
        return when {
            hasPdfMagicHeader(bytes) -> "application/pdf"
            hasPngMagicHeader(bytes) -> "image/png"
            hasJpegMagicHeader(bytes) -> "image/jpeg"
            lowerMime == "application/pdf" || lowerMime == "application/x-pdf" -> "application/pdf"
            lowerMime == "image/png" -> "image/png"
            lowerMime == "image/jpeg" || lowerMime == "image/jpg" -> "image/jpeg"
            lowerMime.startsWith("image/") -> lowerMime
            lowerName.endsWith(".pdf") -> "application/pdf"
            lowerName.endsWith(".png") -> "image/png"
            lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") -> "image/jpeg"
            lowerName.endsWith(".xlsx") -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            lowerName.endsWith(".xls") -> "application/vnd.ms-excel"
            lowerName.endsWith(".csv") -> "text/csv"
            else -> lowerMime
        }
    }

    private fun resolveFileName(resolver: ContentResolver, uri: Uri): String {
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "document" } ?: "document"
    }

    private fun isSupportedDocument(mimeType: String, fileName: String, bytes: ByteArray): Boolean {
        val lowerMime = mimeType.lowercase()
        val lowerName = fileName.lowercase()
        return lowerMime in setOf(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "application/pdf",
            "application/x-pdf",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel",
            "text/csv",
            "text/comma-separated-values"
        ) ||
            lowerMime.startsWith("image/") ||
            lowerName.endsWith(".jpg") ||
            lowerName.endsWith(".jpeg") ||
            lowerName.endsWith(".png") ||
            lowerName.endsWith(".pdf") ||
            lowerName.endsWith(".xlsx") ||
            lowerName.endsWith(".xls") ||
            lowerName.endsWith(".csv") ||
            hasPdfMagicHeader(bytes) ||
            hasPngMagicHeader(bytes) ||
            hasJpegMagicHeader(bytes)
    }

    private fun hasPdfMagicHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 5) return false
        val header = String(bytes, 0, minOf(bytes.size, 64), Charsets.US_ASCII)
        return header.contains("%PDF-")
    }

    private fun hasPngMagicHeader(bytes: ByteArray): Boolean =
        bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()

    private fun hasJpegMagicHeader(bytes: ByteArray): Boolean =
        bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()

    private fun decodeScaledBitmap(bytes: ByteArray): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > MAX_BITMAP_DIMENSION ||
            bounds.outHeight / sampleSize > MAX_BITMAP_DIMENSION
        ) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?: throw IllegalArgumentException("Unable to decode image file.")

        val rotationDegrees = runCatching {
            val exif = ExifInterface(bytes.inputStream())
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)

        if (rotationDegrees == 0f) return decoded
        val matrix = Matrix().apply { postRotate(rotationDegrees) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated != decoded) decoded.recycle()
        return rotated
    }

    /**
     * Renders initial thumbnail preview pages from a seekable cached PDF file so SAF / Google Drive /
     * WhatsApp / piped ContentProvider URIs never fail, while preserving full page count for 14-20+ page PDFs.
     */
    private fun renderPdfPreviewFromFile(pdfFile: File, fileSizeBytes: Long): Pair<List<Bitmap>, Int> {
        return try {
            val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pageCount = renderer.pageCount
                    if (pageCount <= 0) {
                        throw IllegalArgumentException("The selected PDF contains no pages.")
                    }
                    val limit = minOf(pageCount, MAX_PDF_PREVIEW_PAGES)
                    val pages = mutableListOf<Bitmap>()
                    for (i in 0 until limit) {
                        pages.add(renderSinglePage(renderer, i))
                    }
                    pages to pageCount
                }
            }
        } catch (sec: SecurityException) {
            Log.w(TAG, "Password-protected PDF cannot be rendered locally", sec)
            throw IllegalArgumentException("This PDF is password-protected. Please unlock the PDF or upload page images.", sec)
        } catch (err: Throwable) {
            if (err is VirtualMachineError) throw err
            if (fileSizeBytes <= MAX_PDF_INLINE_BYTES) {
                Log.w(TAG, "PdfRenderer preview failed; proceeding with native PDF bytes for AI extraction", err)
                return emptyList<Bitmap>() to 1
            }
            throw err
        }
    }
}
