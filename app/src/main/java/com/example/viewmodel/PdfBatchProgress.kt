package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import com.example.util.DocumentMediaLoader
import com.example.util.LoadedDocumentMedia
import com.example.util.PdfPageBatch

typealias PdfBatchRenderer = suspend (
    context: Context?,
    media: LoadedDocumentMedia,
    startPage: Int,
    endPage: Int,
    onPagePrepared: (Int) -> Unit
) -> Result<List<Bitmap>>

val defaultPdfBatchRenderer: PdfBatchRenderer = { context, media, startPage, endPage, onPagePrepared ->
    DocumentMediaLoader.renderPdfPageBatch(
        context = context,
        media = media,
        startPageOneBased = startPage,
        endPageOneBased = endPage,
        highDetail = false,
        onPagePrepared = onPagePrepared
    )
}

val highDetailPdfBatchRenderer: PdfBatchRenderer = { context, media, startPage, endPage, onPagePrepared ->
    DocumentMediaLoader.renderPdfPageBatch(
        context = context,
        media = media,
        startPageOneBased = startPage,
        endPageOneBased = endPage,
        highDetail = true,
        onPagePrepared = onPagePrepared
    )
}

data class FailedPageBatch(
    val batch: PdfPageBatch,
    val errorMessage: String
)

data class PdfBatchExtractionProgress(
    val isExtracting: Boolean = false,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val currentBatchIndex: Int = 0,
    val totalBatches: Int = 0,
    val completedPages: Set<Int> = emptySet(),
    val failedBatches: List<FailedPageBatch> = emptyList(),
    val duplicatesMergedCount: Int = 0,
    val secondPassAttemptedCount: Int = 0,
    val secondPassResolvedCount: Int = 0,
    val statusText: String = ""
) {
    val hasFailedBatches: Boolean get() = failedBatches.isNotEmpty()
    val progressFraction: Float
        get() = if (totalPages <= 0) 0f
        else (completedPages.size.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)
}

internal fun recycleTemporaryBatchBitmaps(
    media: LoadedDocumentMedia,
    renderedBitmaps: List<Bitmap>
) {
    val previewRefs = media.pageBitmaps.toSet()
    renderedBitmaps.forEach { bmp ->
        if (bmp !in previewRefs && !bmp.isRecycled) {
            bmp.recycle()
        }
    }
}
