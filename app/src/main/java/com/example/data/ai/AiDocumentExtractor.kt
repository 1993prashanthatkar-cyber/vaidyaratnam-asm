package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.firebase.isAppCheckError
import com.example.data.model.EditableScanRow
import com.example.data.model.MatchConfidence
import com.example.data.model.POB_DISCOUNT_PERCENT
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannerSection
import com.example.util.LoadedDocumentMedia
import com.example.util.ProductCatalogMatcher
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID

data class ExtractedDocumentResult(
    val documentTitle: String,
    val partyOrStockistName: String,
    val documentDate: String,
    val remarks: String,
    val overallUncertain: Boolean,
    val rows: List<EditableScanRow>
)

data class PurchaseBillDraftRow(
    val rowId: String,
    val productCode: String = "",
    val productName: String = "",
    val matchedProductCode: String = "",
    val matchedProductName: String = "",
    val packSize: String = "",
    val batchNumber: String = "",
    val purchaseQty: Long = 0L,
    val freeQty: Long = 0L,
    val unitMrp: Double = 0.0,
    val unitPtr: Double = 0.0,
    val lineAmount: Double = 0.0,
    val matchConfidence: MatchConfidence = MatchConfidence.UNMATCHED,
    val uncertaintyReason: String = "",
    val isConfirmedByUser: Boolean = false
) {
    val totalQty: Long get() = purchaseQty.coerceAtLeast(0L) + freeQty.coerceAtLeast(0L)

    fun requiresReview(): Boolean =
        productName.isBlank() ||
            totalQty <= 0L ||
            matchConfidence == MatchConfidence.LOW ||
            matchConfidence == MatchConfidence.UNMATCHED ||
            uncertaintyReason.isNotBlank()

    fun needsUserConfirmation(): Boolean = requiresReview() && !isConfirmedByUser
}

data class ExtractedPurchaseBillResult(
    val supplierName: String,
    val invoiceNumber: String,
    val billDate: String,
    val totalAmount: Double,
    val remarks: String,
    val overallUncertain: Boolean,
    val rows: List<PurchaseBillDraftRow>
)

interface DocumentExtractionService {
    suspend fun extractDocument(
        section: ScannerSection,
        pageBitmaps: List<Bitmap>,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedDocumentResult>

    suspend fun extractDocument(
        section: ScannerSection,
        media: LoadedDocumentMedia,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedDocumentResult> = extractDocument(
        section = section,
        pageBitmaps = media.pageBitmaps,
        latestPriceList = latestPriceList
    )

    suspend fun extractDocumentBatch(
        section: ScannerSection,
        pageBitmaps: List<Bitmap>,
        startPage: Int,
        endPage: Int,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedDocumentResult> = extractDocument(
        section = section,
        pageBitmaps = pageBitmaps,
        latestPriceList = latestPriceList
    )

    suspend fun retryUnclearPriceListRows(
        pageBitmap: Bitmap,
        unclearRows: List<EditableScanRow>,
        pageNumber: Int,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ): Result<List<EditableScanRow>> = Result.success(unclearRows)

    suspend fun extractPurchaseBill(
        media: LoadedDocumentMedia,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedPurchaseBillResult> =
        Result.failure(UnsupportedOperationException("Purchase bill extraction not implemented"))

    suspend fun extractPurchaseBillBatch(
        pageBitmaps: List<Bitmap>,
        startPage: Int,
        endPage: Int,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedPurchaseBillResult> =
        Result.failure(UnsupportedOperationException("Purchase bill batch extraction not implemented"))
}

class AiDocumentExtractor : DocumentExtractionService {

    private val extractionSchema: Schema = Schema.obj(
        properties = mapOf(
            "documentTitle" to Schema.string(description = "Detected title or header of the document"),
            "partyOrStockistName" to Schema.string(description = "Pharmacy, clinic, doctor, or stockist name if visible, else empty string"),
            "documentDate" to Schema.string(description = "Document date formatted as YYYY-MM-DD if visible, else empty string"),
            "remarks" to Schema.string(description = "Short OCR summary or legible caveats"),
            "overallUncertain" to Schema.boolean(description = "True if any text/table in the image or PDF was blurry, cropped, handwritten, or hard to read"),
            "rows" to Schema.array(
                description = "Extracted product table line items",
                items = Schema.obj(
                    properties = mapOf(
                        "productCode" to Schema.string(description = "Product SKU/code (e.g., VR-01) as printed on document, or empty if missing/unreadable"),
                        "productName" to Schema.string(description = "Exact product name extracted from row"),
                        "category" to Schema.string(description = "Product category / therapeutic form (e.g., Thailam, Kashayam, Arishtam, Gulika, Lehyam, Choornam, Ghritam, Proprietary) if visible, else empty string"),
                        "packSize" to Schema.string(description = "Pack size/unit such as 200ml, 500g, 60 Tabs if visible"),
                        "batchNumber" to Schema.string(description = "Batch/lot number if visible, else empty"),
                        "quantity" to Schema.integer(description = "Order quantity or available stock quantity (integer, 0 if missing)"),
                        "freeQuantity" to Schema.integer(description = "Free/bonus quantity if visible, else 0"),
                        "mrp" to Schema.double(description = "Maximum Retail Price (MRP column ONLY) per unit in INR, 0.0 if missing/unreadable"),
                        "ptr" to Schema.double(description = "Price to Retailer / Dealer Rate (PTR column ONLY) per unit in INR, 0.0 if missing/unreadable"),
                        "sellingPrice" to Schema.double(description = "Selling / net unit price in INR, 0.0 if missing"),
                        "stockValue" to Schema.double(description = "Total line stock value in INR if visible, else 0.0"),
                        "isUncertain" to Schema.boolean(description = "True ONLY if this specific row has blurry/ambiguous text or unreadable digits"),
                        "uncertaintyNote" to Schema.string(description = "Specific reason why this row needs manual review, else empty string"),
                        "uncertainFields" to Schema.array(
                            description = "List ONLY field keys in this row that are unclear/illegible/missing: productCode, productName, category, mrp, ptr",
                            items = Schema.string()
                        )
                    ),
                    optionalProperties = listOf(
                        "category",
                        "packSize",
                        "batchNumber",
                        "freeQuantity",
                        "sellingPrice",
                        "stockValue",
                        "uncertaintyNote",
                        "uncertainFields"
                    )
                )
            )
        ),
        optionalProperties = listOf("partyOrStockistName", "documentDate", "remarks")
    )

    private val purchaseBillSchema: Schema = Schema.obj(
        properties = mapOf(
            "supplierName" to Schema.string(description = "Company/depot/supplier name on the purchase bill"),
            "invoiceNumber" to Schema.string(description = "Invoice or bill number"),
            "billDate" to Schema.string(description = "Bill/invoice date formatted as YYYY-MM-DD if visible, else empty"),
            "totalAmount" to Schema.double(description = "Total invoice net amount in INR, 0.0 if not shown"),
            "remarks" to Schema.string(description = "Short OCR caveats or summary"),
            "overallUncertain" to Schema.boolean(description = "True if any field/row in the purchase bill was blurry or hard to read"),
            "rows" to Schema.array(
                description = "Company purchase bill product rows",
                items = Schema.obj(
                    properties = mapOf(
                        "productCode" to Schema.string(description = "Product SKU/code (e.g., VR-01) if printed, else empty"),
                        "productName" to Schema.string(description = "Product name on the invoice"),
                        "packSize" to Schema.string(description = "Pack size/unit if printed"),
                        "batchNumber" to Schema.string(description = "Batch number/lot code if printed, else empty"),
                        "purchaseQty" to Schema.integer(description = "Billed/purchased quantity (integer)"),
                        "freeQty" to Schema.integer(description = "Free/scheme/bonus quantity (integer, 0 if none)"),
                        "totalQty" to Schema.integer(description = "Total received quantity (purchaseQty + freeQty)"),
                        "unitMrp" to Schema.double(description = "Unit MRP in INR, 0.0 if missing"),
                        "unitPtr" to Schema.double(description = "Unit purchase rate / PTR in INR, 0.0 if missing"),
                        "lineAmount" to Schema.double(description = "Line net amount in INR, 0.0 if missing"),
                        "isUncertain" to Schema.boolean(description = "True if any value in this row is blurry, handwritten, or unclear"),
                        "uncertaintyNote" to Schema.string(description = "Reason why row needs manual verification")
                    ),
                    optionalProperties = listOf("packSize", "batchNumber", "freeQty", "totalQty", "unitMrp", "unitPtr", "lineAmount", "uncertaintyNote")
                )
            )
        ),
        optionalProperties = listOf("supplierName", "invoiceNumber", "billDate", "totalAmount", "remarks")
    )

    private fun buildModelConfig(level: ThinkingLevel, schema: Schema = extractionSchema) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 8192
        thinkingConfig = com.google.firebase.ai.type.thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            """
            You are a pharmaceutical document OCR and table extraction engine for Vaidyaratnam Oushadhasala Pvt. Ltd.
            Extract every tabular product row accurately from the provided image or PDF document.
            Do not invent or hallucinate missing numbers: set missing numbers to 0 and set isUncertain=true with a clear uncertaintyNote.
            Format documentDate / billDate as YYYY-MM-DD when a date is present on the document; otherwise return empty string "".
            """.trimIndent()
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildModelConfig(ThinkingLevel.LOW, extractionSchema),
            systemInstruction = systemPrompt
        )
    }

    private val highAccuracyModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildModelConfig(ThinkingLevel.MEDIUM, extractionSchema),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildModelConfig(ThinkingLevel.MINIMAL, extractionSchema),
            systemInstruction = systemPrompt
        )
    }

    private val primaryBillModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildModelConfig(ThinkingLevel.LOW, purchaseBillSchema),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackBillModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildModelConfig(ThinkingLevel.MINIMAL, purchaseBillSchema),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        val fullMessage = collectErrorChainText(e)
        if (isAppCheckError(fullMessage) || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(fullMessage)) {
            return false
        }
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(fullMessage) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in fullMessage }
        }
        if (e is UnknownException) {
            val causes = generateSequence<Throwable>(e) { it.cause }.toList()
            return causes.any { it is SocketTimeoutException } ||
                TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(fullMessage) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in fullMessage }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryModel,
        fallback: GenerativeModel = fallbackModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $PRIMARY_MODEL timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model $PRIMARY_MODEL failed transiently; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override suspend fun extractDocumentBatch(
        section: ScannerSection,
        pageBitmaps: List<Bitmap>,
        startPage: Int,
        endPage: Int,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedDocumentResult> = withContext(Dispatchers.IO) {
        val usableBitmaps = pageBitmaps.filter { !it.isRecycled }
        if (usableBitmaps.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("No page images rendered for pages $startPage–$endPage of $totalPages.")
            )
        }
        val pageLabel = if (startPage == endPage) "page $startPage of $totalPages" else "pages $startPage–$endPage of $totalPages"
        val promptText = buildInstructionText(
            section = section,
            latestPriceList = latestPriceList,
            pageRangeContext = "Currently scanning $pageLabel. Extract every product table row visible on these pages ONLY in strict top-to-bottom table order. Skip page footers, carried-forward totals, and summary totals."
        )
        val promptContent = content {
            usableBitmaps.forEach { bitmap -> image(bitmap) }
            text(promptText)
        }
        executePromptExtraction(
            promptContent = promptContent,
            section = section,
            latestPriceList = latestPriceList,
            sourcePageNumber = startPage
        )
    }

    override suspend fun retryUnclearPriceListRows(
        pageBitmap: Bitmap,
        unclearRows: List<EditableScanRow>,
        pageNumber: Int,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ): Result<List<EditableScanRow>> = withContext(Dispatchers.IO) {
        if (pageBitmap.isRecycled || unclearRows.isEmpty()) {
            return@withContext Result.success(unclearRows)
        }
        val targetListText = unclearRows.mapIndexed { idx, row ->
            val fields = row.effectiveUncertainFields(ScannerSection.PRICE_LIST).joinToString(", ").ifBlank { "unclear OCR values" }
            "${idx + 1}. Code='${row.productCode}' | Name='${row.productName}' | Category='${row.category}' | MRP=${row.mrp} | PTR=${row.ptr} | Unclear fields=[$fields]"
        }.joinToString("\n")

        val promptText = """
            SECOND-PASS HIGH-ACCURACY OCR VERIFICATION for Vaidyaratnam Price List (Page $pageNumber of $totalPages).
            Inspect the small text, table grid borders, column headers, and decimal points ONLY for the uncertain rows listed below:
            $targetListText

            STRICT RULES:
            1. Return one corrected row per uncertain entry listed above, preserving its Product Code and Name identity.
            2. Verify column headers carefully: MRP (Retail) vs PTR (Price to Retailer / Stockist Rate — lower than MRP). NEVER swap or copy MRP into PTR.
            3. Extract Product Category if printed as a table column or section header above the row.
            4. If a number or Product Code is genuinely unreadable or blank on the page, DO NOT invent it: return 0.0 / "" and keep only that specific field key in uncertainFields.
            5. If a field is clearly legible on second inspection, provide the exact value and omit it from uncertainFields.
        """.trimIndent()

        val retryContent = content {
            image(pageBitmap)
            text(promptText)
        }

        try {
            val rawJson = runWithFallback(primary = highAccuracyModel, fallback = primaryModel) { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(retryContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) accumulated.append(delta)
                }
                accumulated.toString()
            }
            if (rawJson.isBlank()) {
                return@withContext Result.success(unclearRows)
            }
            val reparsed = parseExtractedJson(
                jsonString = rawJson,
                section = ScannerSection.PRICE_LIST,
                latestPriceList = latestPriceList,
                sourcePageNumber = pageNumber
            )
            Result.success(reparsed.rows)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Second-pass OCR retry failed on page $pageNumber; keeping first-pass rows", e)
            Result.failure(mapExtractionFailure(e))
        }
    }

    override suspend fun extractDocument(
        section: ScannerSection,
        pageBitmaps: List<Bitmap>,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedDocumentResult> = withContext(Dispatchers.IO) {
        val usableBitmaps = pageBitmaps.filter { !it.isRecycled }
        if (usableBitmaps.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("No document pages provided for extraction.")
            )
        }
        val promptText = buildInstructionText(section, latestPriceList)
        val promptContent = content {
            usableBitmaps.forEach { bitmap -> image(bitmap) }
            text(promptText)
        }
        executePromptExtraction(promptContent, section, latestPriceList)
    }

    override suspend fun extractDocument(
        section: ScannerSection,
        media: LoadedDocumentMedia,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedDocumentResult> = withContext(Dispatchers.IO) {
        val pdfBytes = media.pdfBytes
        if (media.isPdf && pdfBytes != null && pdfBytes.isNotEmpty()) {
            val promptText = buildInstructionText(section, latestPriceList)
            val pdfContent = content {
                inlineData(bytes = pdfBytes, mimeType = "application/pdf")
                text(promptText)
            }
            val nativePdfResult = executePromptExtraction(pdfContent, section, latestPriceList)
            if (nativePdfResult.isSuccess) {
                return@withContext nativePdfResult
            }
            val err = nativePdfResult.exceptionOrNull()
            val errChain = err?.let(::collectErrorChainText).orEmpty()
            // Do not mask App Check, offline, or cancellation failures with a bitmap retry
            if (err is CancellationException || isAppCheckError(errChain) || errChain.contains("offline") || errChain.contains("no internet")) {
                return@withContext nativePdfResult
            }
            val usableBitmaps = media.pageBitmaps.filter { !it.isRecycled }
            if (usableBitmaps.isNotEmpty()) {
                Log.w(TAG, "Native PDF inline extraction failed (${err?.message}); falling back to rendered PDF page images.", err)
                val bitmapResult = extractDocument(section, usableBitmaps, latestPriceList)
                if (bitmapResult.isSuccess) {
                    return@withContext bitmapResult
                }
            }
            return@withContext nativePdfResult
        }

        extractDocument(section, media.pageBitmaps, latestPriceList)
    }

    override suspend fun extractPurchaseBill(
        media: LoadedDocumentMedia,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedPurchaseBillResult> = withContext(Dispatchers.IO) {
        val promptText = buildPurchaseBillInstructionText(latestPriceList)
        val pdfBytes = media.pdfBytes
        if (media.isPdf && pdfBytes != null && pdfBytes.isNotEmpty()) {
            val pdfContent = content {
                inlineData(bytes = pdfBytes, mimeType = "application/pdf")
                text(promptText)
            }
            val nativePdfResult = executePurchaseBillExtraction(pdfContent, latestPriceList)
            if (nativePdfResult.isSuccess) {
                return@withContext nativePdfResult
            }
            val err = nativePdfResult.exceptionOrNull()
            val errChain = err?.let(::collectErrorChainText).orEmpty()
            if (err is CancellationException || isAppCheckError(errChain) || errChain.contains("offline") || errChain.contains("no internet")) {
                return@withContext nativePdfResult
            }
            val usableBitmaps = media.pageBitmaps.filter { !it.isRecycled }
            if (usableBitmaps.isNotEmpty()) {
                Log.w(TAG, "Native PDF purchase bill extraction failed (${err?.message}); falling back to rendered page bitmaps.", err)
                val bitmapContent = content {
                    usableBitmaps.forEach { bitmap -> image(bitmap) }
                    text(promptText)
                }
                val bitmapResult = executePurchaseBillExtraction(bitmapContent, latestPriceList)
                if (bitmapResult.isSuccess) {
                    return@withContext bitmapResult
                }
            }
            return@withContext nativePdfResult
        }

        val usableBitmaps = media.pageBitmaps.filter { !it.isRecycled }
        if (usableBitmaps.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("No purchase bill pages provided for extraction.")
            )
        }
        val imageContent = content {
            usableBitmaps.forEach { bitmap -> image(bitmap) }
            text(promptText)
        }
        executePurchaseBillExtraction(imageContent, latestPriceList)
    }

    override suspend fun extractPurchaseBillBatch(
        pageBitmaps: List<Bitmap>,
        startPage: Int,
        endPage: Int,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedPurchaseBillResult> = withContext(Dispatchers.IO) {
        val usableBitmaps = pageBitmaps.filter { !it.isRecycled }
        if (usableBitmaps.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("No page images rendered for bill pages $startPage–$endPage.")
            )
        }
        val pageLabel = if (startPage == endPage) "page $startPage of $totalPages" else "pages $startPage–$endPage of $totalPages"
        val promptText = buildPurchaseBillInstructionText(
            latestPriceList = latestPriceList,
            pageRangeContext = "Currently scanning $pageLabel. Extract product rows visible on these pages ONLY without repeating carried-forward totals."
        )
        val imageContent = content {
            usableBitmaps.forEach { bitmap -> image(bitmap) }
            text(promptText)
        }
        executePurchaseBillExtraction(imageContent, latestPriceList)
    }

    private fun buildPurchaseBillInstructionText(
        latestPriceList: ScannedPriceList?,
        pageRangeContext: String? = null
    ): String {
        val catalogEntries = ProductCatalogMatcher.buildEffectiveCatalog(latestPriceList)
        val catalogHint = catalogEntries.joinToString(separator = "\n") {
            "- ${it.code} | ${it.name} | MRP: ${it.mrp} | PTR: ${it.ptr}"
        }
        val rangeBanner = pageRangeContext?.let { "$it\n\n" }.orEmpty()
        return """
            ${rangeBanner}Extract the COMPANY PURCHASE BILL / TAX INVOICE:
            - supplierName (company/depot name)
            - invoiceNumber
            - billDate (YYYY-MM-DD)
            - totalAmount
            - every product row with: productCode, productName, packSize, batchNumber (empty if not printed), purchaseQty (billed qty), freeQty (scheme/free/bonus qty, 0 if none), totalQty (purchaseQty + freeQty), unitMrp, unitPtr, and lineAmount.

            Match product names/codes against this Vaidyaratnam Product Master reference when recognizable while preserving exact printed invoice quantities:
            $catalogHint
        """.trimIndent()
    }

    private suspend fun executePurchaseBillExtraction(
        promptContent: Content,
        latestPriceList: ScannedPriceList?
    ): Result<ExtractedPurchaseBillResult> {
        return try {
            val rawJson = runWithFallback(primary = primaryBillModel, fallback = fallbackBillModel) { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                    }
                }
                accumulated.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI document extractor returned an empty purchase bill response."))
            }
            val parsed = parsePurchaseBillJson(rawJson, latestPriceList)
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI purchase bill extraction timed out", e)
            Result.failure(Exception("Purchase bill scan timed out. Please retry with a clearer image or smaller PDF.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI purchase bill extraction failed", e)
            Result.failure(mapExtractionFailure(e))
        }
    }

    private fun buildInstructionText(
        section: ScannerSection,
        latestPriceList: ScannedPriceList?,
        pageRangeContext: String? = null
    ): String {
        val catalogEntries = ProductCatalogMatcher.buildEffectiveCatalog(latestPriceList)
        val catalogHint = catalogEntries.joinToString(separator = "\n") {
            "- ${it.code} | ${it.name} | MRP: ${it.mrp} | PTR: ${it.ptr}"
        }

        val sectionPrompt = when (section) {
            ScannerSection.PRICE_LIST ->
                """
                Extract EVERY row from the Vaidyaratnam PRICE LIST table on this single page independently, preserving exact row and column structure:
                - productCode: exact SKU/product code printed on row (DO NOT invent if blank/unreadable)
                - productName: exact full product name (do not merge different SKUs/pack sizes)
                - category: product category from Category column or current section header (e.g. Thailam, Kashayam, Arishtam, Gulika, Lehyam, Choornam, Ghritam, Proprietary)
                - packSize: pack volume/weight/count (e.g. 200ml, 500g, 60 Tabs)
                - mrp: Maximum Retail Price column ONLY (0.0 if missing/unreadable — NEVER copy PTR into MRP)
                - ptr: Price to Retailer / Stockist Rate column ONLY (0.0 if missing/unreadable — NEVER invent or compute 80% of MRP)
                - sellingPrice: selling/billing rate if separately shown, else ptr
                - isUncertain & uncertainFields: mark isUncertain=true ONLY on rows with unclear values, and list ONLY the unclear field keys inside uncertainFields ("productCode", "productName", "category", "mrp", "ptr"). Clean legible rows MUST have isUncertain=false and empty uncertainFields=[].
                """.trimIndent()
            ScannerSection.STOCK_STATEMENT ->
                "Extract the STOCK STATEMENT table: stockistName, statement date, productCode, productName, batchNumber, availableStock (quantity), freeQuantity, MRP, PTR, and stockValue."
            ScannerSection.PRIMARY_ORDER ->
                "Extract the PRIMARY ORDER table (Stockist purchase from company): stockistName, order date, productCode, productName, packSize, order quantity, MRP, and PTR / rate."
            ScannerSection.ORDER_IMAGE ->
                "Extract the ORDER / POB table: partyName (pharmacy/doctor/retailer), order date, productCode, productName, packSize, order quantity, MRP, and PTR."
        }
        val rangeBanner = pageRangeContext?.let { "$it\n\n" }.orEmpty()

        return """
            ${rangeBanner}$sectionPrompt

            Use Product Code as primary identifier against this Vaidyaratnam Product Master reference without altering distinct printed prices or merging different products:
            $catalogHint
        """.trimIndent()
    }

    private suspend fun executePromptExtraction(
        promptContent: Content,
        section: ScannerSection,
        latestPriceList: ScannedPriceList?,
        sourcePageNumber: Int = 1
    ): Result<ExtractedDocumentResult> {
        return try {
            val rawJson = runWithFallback { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                    }
                }
                accumulated.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI document extractor returned an empty response."))
            }
            val parsed = parseExtractedJson(
                jsonString = rawJson,
                section = section,
                latestPriceList = latestPriceList,
                sourcePageNumber = sourcePageNumber
            )
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI extraction timed out after fallback attempt", e)
            Result.failure(Exception("Document scan timed out. Please retry with a clearer image or fewer PDF pages.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI document extraction failed", e)
            Result.failure(mapExtractionFailure(e))
        }
    }

    companion object {
        private const val TAG = "AiDocExtractor"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        internal fun collectErrorChainText(error: Throwable): String =
            generateSequence<Throwable>(error) { it.cause }
                .joinToString(" | ") { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }
                .lowercase()

        internal fun isTokenLimitFailure(error: Throwable?): Boolean {
            if (error == null) return false
            val text = collectErrorChainText(error)
            return generateSequence<Throwable>(error) { it.cause }.any { it is ResponseStoppedException } ||
                text.contains("output token limit") ||
                text.contains("responsestoppedexception")
        }

        internal fun isFatalSessionFailure(error: Throwable?): Boolean {
            if (error == null) return false
            if (error is CancellationException) return true
            val text = collectErrorChainText(error)
            return isAppCheckError(text)
        }

        internal fun mapExtractionFailure(e: Exception): Exception {
            val chain = generateSequence<Throwable>(e) { it.cause }.toList()
            val chainText = collectErrorChainText(e)
            if (isAppCheckError(chainText)) {
                return Exception(
                    "Firebase App Check token is invalid. Please register this device's debug token in Firebase Console -> App Check -> Manage debug tokens.",
                    e
                )
            }
            if (e is ResponseStoppedException) {
                return Exception(
                    "The document is too large to extract in one pass (output token limit reached). Please upload a smaller PDF or scan fewer pages at once.",
                    e
                )
            }
            if (e is JSONException || chain.any { it is JSONException }) {
                return Exception(
                    "Could not parse extracted table data from this document. Try re-scanning or uploading clearer pages.",
                    e
                )
            }
            if (chain.any { it is UnknownHostException }) {
                return Exception(
                    "No internet connection detected while sending document to AI. Please check your network and retry.",
                    e
                )
            }
            if (chain.any { it is SocketTimeoutException || it is IOException }) {
                val ioMsg = chain.firstOrNull { it is IOException }?.localizedMessage
                return Exception(
                    "Network error while reading document with AI${if (!ioMsg.isNullOrBlank()) " ($ioMsg)" else ""}. Please retry.",
                    e
                )
            }
            if (e is UnknownException) {
                val rootCause = chain.lastOrNull { it !is UnknownException && !it.message.isNullOrBlank() }
                    ?: chain.drop(1).firstOrNull()
                if (rootCause != null) {
                    val detail = rootCause.localizedMessage ?: rootCause.message ?: rootCause.javaClass.simpleName
                    return Exception("Document extraction failed: $detail", e)
                }
            }
            return e
        }

        private fun normalizeJsonPayload(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                return trimmed
            }
            val start = trimmed.indexOf('{')
            val end = trimmed.lastIndexOf('}')
            return if (start >= 0 && end > start) {
                trimmed.substring(start, end + 1)
            } else {
                trimmed
            }
        }

        private fun optFlexibleDouble(obj: JSONObject, key: String): Double {
            if (!obj.has(key) || obj.isNull(key)) return 0.0
            val numeric = obj.optDouble(key, Double.NaN)
            if (!numeric.isNaN() && numeric >= 0.0) return numeric
            val rawStr = obj.optString(key, "").replace(Regex("[₹,\\s]"), "")
            return rawStr.toDoubleOrNull()?.takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        }

        private fun optFlexibleLong(obj: JSONObject, key: String): Long {
            if (!obj.has(key) || obj.isNull(key)) return 0L
            val rawValue = obj.opt(key)
            if (rawValue is Number) {
                return rawValue.toLong().coerceAtLeast(0L)
            }
            val cleaned = rawValue?.toString()?.replace(Regex("[,\\s]"), "").orEmpty()
            return cleaned.toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
        }

        private fun parseUncertainFieldSet(obj: JSONObject): Set<String> {
            val arr = obj.optJSONArray("uncertainFields") ?: return emptySet()
            val out = linkedSetOf<String>()
            for (j in 0 until arr.length()) {
                val raw = arr.optString(j, "").trim().lowercase()
                when (raw) {
                    "productcode", "product_code", "code" -> out.add(EditableScanRow.FIELD_PRODUCT_CODE)
                    "productname", "product_name", "name" -> out.add(EditableScanRow.FIELD_PRODUCT_NAME)
                    "category" -> out.add(EditableScanRow.FIELD_CATEGORY)
                    "mrp" -> out.add(EditableScanRow.FIELD_MRP)
                    "ptr" -> out.add(EditableScanRow.FIELD_PTR)
                }
            }
            return out
        }

        fun parseExtractedJson(
            jsonString: String,
            section: ScannerSection,
            latestPriceList: ScannedPriceList?,
            sourcePageNumber: Int = 1
        ): ExtractedDocumentResult {
            val root = JSONObject(normalizeJsonPayload(jsonString))
            val title = root.optString("documentTitle", "").trim()
            val partyOrStockist = root.optString("partyOrStockistName", "").trim()
            val rawDate = root.optString("documentDate", "").trim()
            val validDate = if (rawDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) rawDate else ""
            val remarks = root.optString("remarks", "").trim()
            val overallUncertain = root.optBoolean("overallUncertain", false)

            val catalog = ProductCatalogMatcher.buildEffectiveCatalog(latestPriceList)
            val rowsArray = root.optJSONArray("rows")
            val parsedRows = mutableListOf<EditableScanRow>()
            if (rowsArray != null) {
                for (i in 0 until rowsArray.length()) {
                    val obj = rowsArray.optJSONObject(i) ?: continue
                    val rawCode = obj.optString("productCode", "").trim()
                    val rawName = obj.optString("productName", "").trim()
                    val rawCategory = obj.optString("category", "").trim()
                    val packSize = obj.optString("packSize", "").trim()
                    val batchNumber = obj.optString("batchNumber", "").trim()
                    val qty = optFlexibleLong(obj, "quantity")
                    val freeQty = optFlexibleLong(obj, "freeQuantity")
                    val mrp = optFlexibleDouble(obj, "mrp")
                    val ptr = optFlexibleDouble(obj, "ptr")
                    val selling = optFlexibleDouble(obj, "sellingPrice")
                    val stockVal = optFlexibleDouble(obj, "stockValue")
                    val isUncertain = obj.optBoolean("isUncertain", false)
                    val uncertaintyNote = obj.optString("uncertaintyNote", "").trim()
                    val aiUncertainFields = parseUncertainFieldSet(obj)

                    if (section == ScannerSection.PRICE_LIST) {
                        val catalogMatch = ProductCatalogMatcher.matchProductByCodePrimary(rawCode, rawName, catalog)
                        val entry = catalogMatch.entry
                        val resolvedCategory = rawCategory.ifBlank { entry?.category.orEmpty() }
                        val resolvedFields = ProductCatalogMatcher.buildPriceListUncertainFields(
                            existingFlags = buildSet {
                                addAll(aiUncertainFields)
                                // If AI marked the row uncertain without specifying which field, infer likely unclear field(s)
                                if (isUncertain && aiUncertainFields.isEmpty()) {
                                    if (rawCode.isBlank()) add(EditableScanRow.FIELD_PRODUCT_CODE)
                                    if (mrp <= 0.0) add(EditableScanRow.FIELD_MRP)
                                    if (ptr <= 0.0) add(EditableScanRow.FIELD_PTR)
                                    if (rawCode.isNotBlank() && mrp > 0.0 && ptr > 0.0) {
                                        add(EditableScanRow.FIELD_MRP)
                                        add(EditableScanRow.FIELD_PTR)
                                    }
                                }
                            },
                            productCode = rawCode,
                            productName = rawName,
                            category = resolvedCategory,
                            mrp = mrp,
                            ptr = ptr
                        )
                        val derivedNote = ProductCatalogMatcher.buildPriceListNote(
                            ocrNote = uncertaintyNote,
                            productCode = rawCode,
                            productName = rawName,
                            mrp = mrp,
                            ptr = ptr
                        )
                        val rowIsClean = !isUncertain && resolvedFields.isEmpty() && derivedNote.isBlank()

                        parsedRows.add(
                            EditableScanRow(
                                rowId = UUID.randomUUID().toString(),
                                productCode = rawCode,
                                productName = rawName,
                                matchedProductCode = entry?.code.orEmpty(),
                                matchedProductName = entry?.name.orEmpty(),
                                packSize = packSize.ifBlank { entry?.packSize.orEmpty() },
                                batchNumber = batchNumber,
                                quantity = qty,
                                freeQuantity = freeQty,
                                mrp = mrp, // Never invent missing MRP
                                ptr = ptr, // Never invent missing PTR
                                sellingPrice = if (selling > 0.0) selling else ptr,
                                stockValue = stockVal,
                                matchConfidence = catalogMatch.confidence,
                                uncertaintyReason = derivedNote,
                                isConfirmedByUser = rowIsClean,
                                category = resolvedCategory,
                                originalProductCode = rawCode,
                                originalProductName = rawName,
                                originalCategory = rawCategory,
                                originalMrp = mrp,
                                originalPtr = ptr,
                                sourcePageNumber = sourcePageNumber,
                                uncertainFields = resolvedFields
                            )
                        )
                    } else {
                        val catalogMatch = ProductCatalogMatcher.matchAgainstCatalog(rawCode, rawName, catalog)
                        val entry = catalogMatch.entry
                        val resolvedMrp = if (mrp > 0.0) mrp else (entry?.mrp ?: 0.0)
                        val resolvedPtr = when {
                            ptr > 0.0 -> ptr
                            entry != null && entry.ptr > 0.0 -> entry.ptr
                            resolvedMrp > 0.0 -> resolvedMrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
                            else -> 0.0
                        }
                        val resolvedSelling = if (selling > 0.0) selling else (entry?.sellingPrice ?: resolvedPtr)
                        val computedStockVal = when {
                            stockVal > 0.0 -> stockVal
                            section == ScannerSection.STOCK_STATEMENT && qty > 0L && resolvedPtr > 0.0 -> qty * resolvedPtr
                            else -> 0.0
                        }

                        val derivedNote = buildList {
                            if (uncertaintyNote.isNotBlank()) add(uncertaintyNote)
                            if (rawName.isBlank()) add("Missing product name")
                            if (catalogMatch.confidence == MatchConfidence.UNMATCHED) add("Unmatched product in master")
                            else if (catalogMatch.confidence == MatchConfidence.LOW) add("Low confidence match")
                            when (section) {
                                ScannerSection.STOCK_STATEMENT -> if (qty == 0L && computedStockVal <= 0.0) add("Zero/missing stock quantity")
                                ScannerSection.PRIMARY_ORDER,
                                ScannerSection.ORDER_IMAGE -> {
                                    if (qty <= 0L) add("Missing order quantity")
                                    if (resolvedMrp <= 0.0) add("Missing MRP/price")
                                }
                                ScannerSection.PRICE_LIST -> Unit
                            }
                        }.distinct().joinToString(" • ")

                        val confidentMatch = !isUncertain &&
                            derivedNote.isBlank() &&
                            (catalogMatch.confidence == MatchConfidence.HIGH || catalogMatch.confidence == MatchConfidence.MEDIUM)

                        parsedRows.add(
                            EditableScanRow(
                                rowId = UUID.randomUUID().toString(),
                                productCode = rawCode.ifBlank { entry?.code.orEmpty() },
                                productName = rawName.ifBlank { entry?.name.orEmpty() },
                                matchedProductCode = entry?.code.orEmpty(),
                                matchedProductName = entry?.name.orEmpty(),
                                packSize = packSize.ifBlank { entry?.packSize.orEmpty() },
                                batchNumber = batchNumber,
                                quantity = qty,
                                freeQuantity = freeQty,
                                mrp = resolvedMrp,
                                ptr = resolvedPtr,
                                sellingPrice = resolvedSelling,
                                stockValue = computedStockVal,
                                matchConfidence = if (isUncertain && catalogMatch.confidence == MatchConfidence.HIGH) {
                                    MatchConfidence.LOW
                                } else {
                                    catalogMatch.confidence
                                },
                                uncertaintyReason = derivedNote,
                                isConfirmedByUser = confidentMatch,
                                category = rawCategory.ifBlank { entry?.category.orEmpty() },
                                originalProductCode = rawCode,
                                originalProductName = rawName,
                                originalCategory = rawCategory,
                                originalMrp = mrp,
                                originalPtr = ptr,
                                sourcePageNumber = sourcePageNumber,
                                uncertainFields = aiUncertainFields
                            )
                        )
                    }
                }
            }

            return ExtractedDocumentResult(
                documentTitle = title,
                partyOrStockistName = partyOrStockist,
                documentDate = validDate,
                remarks = remarks,
                overallUncertain = overallUncertain || parsedRows.any { it.needsUserConfirmation(section) },
                rows = parsedRows
            )
        }

        fun parsePurchaseBillJson(
            jsonString: String,
            latestPriceList: ScannedPriceList?
        ): ExtractedPurchaseBillResult {
            val root = JSONObject(normalizeJsonPayload(jsonString))
            val supplierName = root.optString("supplierName", "").trim()
            val invoiceNumber = root.optString("invoiceNumber", "").trim()
            val rawDate = root.optString("billDate", "").trim()
            val validDate = if (rawDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) rawDate else ""
            val totalAmount = optFlexibleDouble(root, "totalAmount")
            val remarks = root.optString("remarks", "").trim()
            val overallUncertain = root.optBoolean("overallUncertain", false)

            val rowsArray = root.optJSONArray("rows")
            val parsedRows = mutableListOf<PurchaseBillDraftRow>()
            if (rowsArray != null) {
                for (i in 0 until rowsArray.length()) {
                    val obj = rowsArray.optJSONObject(i) ?: continue
                    val rawCode = obj.optString("productCode", "").trim()
                    val rawName = obj.optString("productName", "").trim()
                    val packSize = obj.optString("packSize", "").trim()
                    val batchNumber = obj.optString("batchNumber", "").trim()
                    val freeQty = optFlexibleLong(obj, "freeQty")
                    val rawPurchaseQty = optFlexibleLong(obj, "purchaseQty")
                    val rawTotalQty = optFlexibleLong(obj, "totalQty")
                    val purchaseQty = when {
                        rawPurchaseQty > 0L -> rawPurchaseQty
                        rawTotalQty > freeQty -> rawTotalQty - freeQty
                        else -> 0L
                    }
                    val mrp = optFlexibleDouble(obj, "unitMrp")
                    val ptr = optFlexibleDouble(obj, "unitPtr")
                    val lineAmount = optFlexibleDouble(obj, "lineAmount")
                    val isUncertain = obj.optBoolean("isUncertain", false)
                    val uncertaintyNote = obj.optString("uncertaintyNote", "").trim()

                    val catalogMatch = ProductCatalogMatcher.matchProduct(rawCode, rawName, latestPriceList)
                    val entry = catalogMatch.entry
                    val resolvedMrp = if (mrp > 0.0) mrp else (entry?.mrp ?: 0.0)
                    val resolvedPtr = when {
                        ptr > 0.0 -> ptr
                        entry != null && entry.ptr > 0.0 -> entry.ptr
                        resolvedMrp > 0.0 -> resolvedMrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
                        else -> 0.0
                    }
                    val resolvedLineAmount = if (lineAmount > 0.0) lineAmount else purchaseQty * resolvedPtr

                    val derivedNote = buildList {
                        if (uncertaintyNote.isNotBlank()) add(uncertaintyNote)
                        if (rawName.isBlank()) add("Missing product name")
                        if (catalogMatch.confidence == MatchConfidence.UNMATCHED) add("Unmatched product in master")
                        else if (catalogMatch.confidence == MatchConfidence.LOW) add("Low confidence match")
                        if (purchaseQty + freeQty <= 0L) add("Zero purchase & free quantity")
                    }.distinct().joinToString(" • ")

                    val confidentMatch = !isUncertain &&
                        derivedNote.isBlank() &&
                        (catalogMatch.confidence == MatchConfidence.HIGH || catalogMatch.confidence == MatchConfidence.MEDIUM)

                    parsedRows.add(
                        PurchaseBillDraftRow(
                            rowId = UUID.randomUUID().toString(),
                            productCode = rawCode.ifBlank { entry?.code.orEmpty() },
                            productName = rawName.ifBlank { entry?.name.orEmpty() },
                            matchedProductCode = entry?.code.orEmpty(),
                            matchedProductName = entry?.name.orEmpty(),
                            packSize = packSize.ifBlank { entry?.packSize.orEmpty() },
                            batchNumber = batchNumber,
                            purchaseQty = purchaseQty,
                            freeQty = freeQty,
                            unitMrp = resolvedMrp,
                            unitPtr = resolvedPtr,
                            lineAmount = resolvedLineAmount,
                            matchConfidence = if (isUncertain && catalogMatch.confidence == MatchConfidence.HIGH) {
                                MatchConfidence.LOW
                            } else {
                                catalogMatch.confidence
                            },
                            uncertaintyReason = derivedNote,
                            isConfirmedByUser = confidentMatch && !overallUncertain
                        )
                    )
                }
            }

            val resolvedTotalAmount = if (totalAmount > 0.0) totalAmount else parsedRows.sumOf { it.lineAmount }
            return ExtractedPurchaseBillResult(
                supplierName = supplierName,
                invoiceNumber = invoiceNumber,
                billDate = validDate,
                totalAmount = resolvedTotalAmount,
                remarks = remarks,
                overallUncertain = overallUncertain || parsedRows.any { it.needsUserConfirmation() },
                rows = parsedRows
            )
        }
    }
}
