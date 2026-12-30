package com.example.domain.statement

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.example.domain.aiimport.AiImageEncodeResult
import com.example.domain.aiimport.AiImageEncoder
import com.example.domain.aiimport.EncodedAiImage
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.min

sealed interface PdfPageRenderResult {
    data class Success(val images: List<EncodedAiImage>, val pageCount: Int) : PdfPageRenderResult
    data object PasswordProtectedUnsupported : PdfPageRenderResult
    data class Error(val message: String) : PdfPageRenderResult
}

/**
 * On-device PDF text extractor backed by pdfbox-android.
 * - Lazily initializes PDFBoxResourceLoader strictly on first PDF read (not in Application.onCreate).
 * - Runs exclusively on Dispatchers.IO.
 * - Never logs, caches, or persists PDF passwords or extracted text.
 */
class PdfBoxAndroidTextExtractor(
    context: Context
) : StatementPdfTextExtractor {

    private val appContext = context.applicationContext

    companion object {
        const val MAX_PAGES = 60
        const val MIN_NON_WHITESPACE_CHARS = 40
        private const val MAX_SCANNED_RENDER_PAGES = 2
        private const val RENDER_TARGET_WIDTH_PX = 1360

        private val initMutex = Mutex()

        @Volatile
        private var pdfBoxInitialized = false

        private suspend fun ensureInitialized(context: Context) {
            if (pdfBoxInitialized) return
            initMutex.withLock {
                if (!pdfBoxInitialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    pdfBoxInitialized = true
                }
            }
        }
    }

    override suspend fun extractText(uri: Uri, password: String?): PdfExtractResult =
        withContext(Dispatchers.IO) {
            val suppliedPassword = password.orEmpty()
            val hasPasswordAttempt = suppliedPassword.isNotEmpty()
            try {
                ensureInitialized(appContext)

                val inputStream = appContext.contentResolver.openInputStream(uri)
                    ?: return@withContext PdfExtractResult.Error("Unable to open the selected PDF file.")

                inputStream.use { stream ->
                    PDDocument.load(stream, suppliedPassword).use { document ->
                        val totalPages = document.numberOfPages
                        if (totalPages <= 0) {
                            return@withContext PdfExtractResult.ScannedOrEmpty(pageCount = 0, extractedChars = 0)
                        }
                        val pagesToRead = min(totalPages, MAX_PAGES)
                        val truncated = totalPages > MAX_PAGES
                        val stripper = PDFTextStripper().apply {
                            sortByPosition = true
                        }
                        val combined = StringBuilder()
                        var nonWsChars = 0

                        for (pageNumber in 1..pagesToRead) {
                            stripper.startPage = pageNumber
                            stripper.endPage = pageNumber
                            val pageText = stripper.getText(document).orEmpty()
                            if (pageText.isNotBlank()) {
                                if (combined.isNotEmpty()) combined.append('\n')
                                combined.append(pageText.trimEnd())
                                nonWsChars += pageText.count { !it.isWhitespace() }
                            }
                        }

                        if (nonWsChars < MIN_NON_WHITESPACE_CHARS) {
                            PdfExtractResult.ScannedOrEmpty(
                                pageCount = totalPages,
                                extractedChars = nonWsChars
                            )
                        } else {
                            PdfExtractResult.Success(
                                text = combined.toString(),
                                pageCount = totalPages,
                                truncated = truncated
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: InvalidPasswordException) {
                if (hasPasswordAttempt) {
                    PdfExtractResult.InvalidPassword
                } else {
                    PdfExtractResult.PasswordRequired
                }
            } catch (_: OutOfMemoryError) {
                PdfExtractResult.Error("This PDF is too large to decode on device. Try exporting a CSV or splitting the statement.")
            } catch (e: Exception) {
                PdfExtractResult.Error(
                    e.message?.takeIf { it.isNotBlank() && !it.contains(suppliedPassword.ifEmpty { "\u0000" }) }
                        ?: "Could not read this PDF file."
                )
            }
        }

    /**
     * Renders up to 2 user-selected pages of an unencrypted image-based PDF via Android PdfRenderer
     * and compresses them using [AiImageEncoder.encodeBitmap] for Gemini vision fallback.
     */
    suspend fun renderPagesForVision(
        uri: Uri,
        zeroBasedPageIndices: List<Int>
    ): PdfPageRenderResult = withContext(Dispatchers.IO) {
        val safeIndices = zeroBasedPageIndices
            .distinct()
            .filter { it >= 0 }
            .sorted()
            .take(MAX_SCANNED_RENDER_PAGES)
        if (safeIndices.isEmpty()) {
            return@withContext PdfPageRenderResult.Error("Select at least 1 page to scan.")
        }

        try {
            val pfd = appContext.contentResolver.openFileDescriptor(uri, "r")
                ?: return@withContext PdfPageRenderResult.Error("Unable to open PDF for page preview.")

            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pageCount = renderer.pageCount
                    if (pageCount <= 0) {
                        return@withContext PdfPageRenderResult.Error("This PDF contains no pages.")
                    }

                    val encodedImages = mutableListOf<EncodedAiImage>()
                    for (idx in safeIndices) {
                        if (idx >= pageCount) continue
                        renderer.openPage(idx).use { page ->
                            val scale = (RENDER_TARGET_WIDTH_PX.toFloat() / page.width.coerceAtLeast(1).toFloat())
                                .coerceIn(1f, 2.5f)
                            val targetW = (page.width * scale).toInt().coerceIn(320, 1440)
                            val targetH = (page.height * scale).toInt().coerceIn(320, 2200)
                            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            when (val enc = AiImageEncoder.encodeBitmap(bitmap, recycleSource = true)) {
                                is AiImageEncodeResult.Success -> encodedImages.add(enc.image)
                                AiImageEncodeResult.TooLarge -> {
                                    return@withContext PdfPageRenderResult.Error("Rendered PDF page is too large to send.")
                                }
                                AiImageEncodeResult.Unreadable -> {
                                    return@withContext PdfPageRenderResult.Error("Could not encode rendered PDF page.")
                                }
                            }
                        }
                    }

                    if (encodedImages.isEmpty()) {
                        PdfPageRenderResult.Error("Selected page numbers are out of range.")
                    } else {
                        PdfPageRenderResult.Success(images = encodedImages, pageCount = pageCount)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SecurityException) {
            PdfPageRenderResult.PasswordProtectedUnsupported
        } catch (_: OutOfMemoryError) {
            PdfPageRenderResult.Error("Not enough memory to render this PDF page.")
        } catch (e: Exception) {
            PdfPageRenderResult.Error(e.message?.takeIf { it.isNotBlank() } ?: "Could not render PDF pages.")
        }
    }
}
