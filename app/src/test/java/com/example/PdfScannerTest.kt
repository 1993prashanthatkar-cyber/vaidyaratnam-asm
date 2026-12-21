package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiDocumentExtractor
import com.example.data.ai.DocumentExtractionService
import com.example.data.ai.ExtractedDocumentResult
import com.example.data.model.EditableScanRow
import com.example.data.model.MatchConfidence
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannerSection
import com.example.data.model.UiState
import com.example.util.DocumentMediaLoader
import com.example.util.LoadedDocumentMedia
import com.example.viewmodel.ScannerViewModel
import com.google.firebase.ai.type.UnknownException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfScannerTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun minimalValidPdfBytes(): ByteArray = """
        %PDF-1.4
        1 0 obj
        << /Type /Catalog /Pages 2 0 R >>
        endobj
        2 0 obj
        << /Type /Pages /Kids [3 0 R] /Count 1 >>
        endobj
        3 0 obj
        << /Type /Page /Parent 2 0 R /MediaBox [0 0 300 400] >>
        endobj
        xref
        0 4
        0000000000 65535 f 
        0000000009 00000 n 
        0000000058 00000 n 
        0000000115 00000 n 
        trailer
        << /Size 4 /Root 1 0 R >>
        startxref
        190
        %%EOF
    """.trimIndent().toByteArray(Charsets.US_ASCII)

    @Test
    fun documentMediaLoader_loadsPdfFromPipedContentUriWithoutSeekableFdOrExtension() = runTest {
        val pdfBytes = minimalValidPdfBytes()
        val pipedDriveUri = Uri.parse("content://com.google.android.apps.docs.storage/document/price_list_no_ext")
        shadowOf(context.contentResolver).registerInputStream(
            pipedDriveUri,
            ByteArrayInputStream(pdfBytes)
        )

        val result = DocumentMediaLoader.loadFromUri(context, pipedDriveUri)
        assertTrue("Expected piped content PDF load to succeed, got: ${result.exceptionOrNull()}", result.isSuccess)

        val media = result.getOrThrow()
        assertTrue(media.isPdf)
        assertEquals("application/pdf", media.mimeType)
        assertNotNull("Expected native pdfBytes for Firebase AI inlineData", media.pdfBytes)
        assertEquals(pdfBytes.size.toLong(), media.fileSizeBytes)
        assertTrue(media.fileName.endsWith(".pdf", ignoreCase = true))
    }

    @Test
    fun documentMediaLoader_continuesSupportingJpgAndPngUploads() = runTest {
        val dir = File(context.cacheDir, "scanner_captures").apply { mkdirs() }
        val pngFile = File(dir, "sample_order.png")
        FileOutputStream(pngFile).use { out ->
            val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            bmp.recycle()
        }
        val pngUri = Uri.fromFile(pngFile)

        val res = DocumentMediaLoader.loadFromUri(context, pngUri)
        assertTrue("Expected PNG load to succeed, got: ${res.exceptionOrNull()}", res.isSuccess)
        val media = res.getOrThrow()
        assertFalse(media.isPdf)
        assertEquals("image/png", media.mimeType)
        assertNull(media.pdfBytes)
        assertEquals(1, media.pageBitmaps.size)
    }

    @Test
    fun scannerViewModel_passesPdfBytesMediaToExtractionService() = runTest {
        var capturedMedia: LoadedDocumentMedia? = null
        val fakeExtractor = object : DocumentExtractionService {
            override suspend fun extractDocument(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> = Result.failure(IllegalStateException("Should use media overload"))

            override suspend fun extractDocument(
                section: ScannerSection,
                media: LoadedDocumentMedia,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> {
                capturedMedia = media
                return Result.success(
                    ExtractedDocumentResult(
                        documentTitle = "Vaidyaratnam PDF Price List",
                        partyOrStockistName = "Vaidyaratnam Official",
                        documentDate = "2026-12-16",
                        remarks = "Extracted from PDF",
                        overallUncertain = false,
                        rows = listOf(
                            EditableScanRow(
                                rowId = "r1",
                                productCode = "VR-01",
                                productName = "Dhanwantharam Thailam (200ml)",
                                matchedProductCode = "VR-01",
                                matchedProductName = "Dhanwantharam Thailam (200ml)",
                                quantity = 1L,
                                mrp = 240.0,
                                ptr = 192.0,
                                sellingPrice = 192.0,
                                matchConfidence = MatchConfidence.HIGH,
                                isConfirmedByUser = true
                            )
                        )
                    )
                )
            }
        }

        val pdfBytes = minimalValidPdfBytes()
        val pdfUri = Uri.parse("content://com.android.providers.downloads.documents/document/price_list.pdf")
        shadowOf(context.contentResolver).registerInputStream(
            pdfUri,
            ByteArrayInputStream(pdfBytes)
        )

        val vm = ScannerViewModel(extractor = fakeExtractor)
        vm.loadPickedUri(context, pdfUri, emptySet())
        val deadline = System.currentTimeMillis() + 5000L
        while (vm.draft.value.media == null && vm.draft.value.extractionState !is UiState.Error && System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            Thread.sleep(15)
        }
        advanceUntilIdle()

        assertNotNull("Expected media loaded, state=${vm.draft.value.extractionState}", vm.draft.value.media)
        assertTrue(vm.draft.value.media!!.isPdf)

        vm.startExtraction(null)
        val extractDeadline = System.currentTimeMillis() + 5000L
        while (vm.draft.value.extractionState is UiState.Loading && System.currentTimeMillis() < extractDeadline) {
            advanceUntilIdle()
            Thread.sleep(15)
        }
        advanceUntilIdle()

        assertNotNull(capturedMedia?.pdfBytes)
        assertTrue(vm.draft.value.extractionState is UiState.Success)
        assertEquals(1, vm.draft.value.rows.size)
    }

    private fun makeUnknownException(cause: Throwable): UnknownException =
        UnknownException::class.java
            .getConstructor(String::class.java, Throwable::class.java)
            .newInstance("Something unexpected happened.", cause)

    @Test
    fun mapExtractionFailure_unwrapsUnknownExceptionRootCause() {
        val networkErr = makeUnknownException(UnknownHostException("firebasevertexai.googleapis.com"))
        val mappedNetwork = AiDocumentExtractor.mapExtractionFailure(networkErr)
        assertFalse(mappedNetwork.message.orEmpty().contains("Something unexpected happened"))
        assertTrue(mappedNetwork.message.orEmpty().contains("internet", ignoreCase = true))

        val timeoutErr = makeUnknownException(SocketTimeoutException("Read timed out"))
        val mappedTimeout = AiDocumentExtractor.mapExtractionFailure(timeoutErr)
        assertFalse(mappedTimeout.message.orEmpty().contains("Something unexpected happened"))
        assertTrue(mappedTimeout.message.orEmpty().contains("Network error", ignoreCase = true))

        val appCheckErr = makeUnknownException(IllegalStateException("Firebase App Check token is invalid."))
        val mappedAppCheck = AiDocumentExtractor.mapExtractionFailure(appCheckErr)
        assertTrue(mappedAppCheck.message.orEmpty().contains("App Check", ignoreCase = true))
    }

    @Test
    fun parseExtractedJson_handlesMarkdownFencesAndFormattedCurrencyStrings() {
        val raw = """
            ```json
            {
              "documentTitle": "Stockist PDF",
              "partyOrStockistName": "Kerala Ayurvedics",
              "documentDate": "2026-12-16",
              "remarks": "Clean PDF",
              "overallUncertain": false,
              "rows": [
                {
                  "productCode": "VR-01",
                  "productName": "Dhanwantharam Thailam (200ml)",
                  "quantity": "1,000",
                  "mrp": "₹ 240.00",
                  "ptr": "₹ 192.00",
                  "isUncertain": false,
                  "uncertaintyNote": ""
                }
              ]
            }
            ```
        """.trimIndent()

        val parsed = AiDocumentExtractor.parseExtractedJson(raw, ScannerSection.ORDER_IMAGE, null)
        assertEquals(1, parsed.rows.size)
        assertEquals(1000L, parsed.rows[0].quantity)
        assertEquals(240.0, parsed.rows[0].mrp, 0.01)
        assertEquals(192.0, parsed.rows[0].ptr, 0.01)
    }
}
