package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class PdfOpenInfo(
    val uriString: String,
    val displayName: String,
    val pageCount: Int
)

data class PageExtractionResult(
    val pageIndex: Int,
    val rawText: String,
    val sentences: List<String>,
    val usedOcr: Boolean
)

class PdfProcessor(private val context: Context) {

    private val pdfMutex = Mutex()
    private var currentUri: Uri? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var activeRenderer: PdfRenderer? = null
    private var activePdDocument: PDDocument? = null
    private var activeTempPdfFile: File? = null

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    @Volatile
    private var pdfBoxInitialized = false

    private fun ensurePdfBoxInit() {
        if (!pdfBoxInitialized) {
            synchronized(this) {
                if (!pdfBoxInitialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    pdfBoxInitialized = true
                }
            }
        }
    }

    suspend fun openDocument(uri: Uri): Result<PdfOpenInfo> = withContext(Dispatchers.IO) {
        pdfMutex.withLock {
            runCatching {
                closeLocked()

                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw IllegalStateException("Không thể mở tệp PDF này.")
                val renderer = try {
                    PdfRenderer(pfd)
                } catch (e: SecurityException) {
                    pfd.close()
                    throw IllegalStateException("PDF có mật khẩu bảo vệ, chưa thể mở.")
                } catch (e: Exception) {
                    pfd.close()
                    throw IllegalStateException("Tệp không phải định dạng PDF hợp lệ.")
                }

                currentUri = uri
                activePfd = pfd
                activeRenderer = renderer

                val displayName = resolveDisplayName(uri)
                PdfOpenInfo(
                    uriString = uri.toString(),
                    displayName = displayName,
                    pageCount = renderer.pageCount
                )
            }
        }
    }

    suspend fun renderPageBitmap(
        uri: Uri,
        pageIndex: Int,
        targetWidthPx: Int = 1280
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        pdfMutex.withLock {
            runCatching {
                ensureRendererOpenLocked(uri)
                val renderer = activeRenderer
                    ?: throw IllegalStateException("Chưa mở tài liệu PDF.")
                if (pageIndex < 0 || pageIndex >= renderer.pageCount) {
                    throw IndexOutOfBoundsException("Số trang không hợp lệ: ${pageIndex + 1}")
                }
                renderLocked(renderer, pageIndex, targetWidthPx)
            }
        }
    }

    suspend fun extractPageText(
        uri: Uri,
        pageIndex: Int,
        forceOcr: Boolean,
        autoOcrWhenEmpty: Boolean
    ): Result<PageExtractionResult> = withContext(Dispatchers.IO) {
        runCatching {
            var extracted = ""
            var usedOcr = false

            if (!forceOcr) {
                extracted = pdfMutex.withLock {
                    extractEmbeddedTextLocked(uri, pageIndex)
                }
            }

            val needsOcr = forceOcr || (autoOcrWhenEmpty && !SentenceSplitter.hasMeaningfulText(extracted))
            if (needsOcr) {
                val ocrBitmap = pdfMutex.withLock {
                    ensureRendererOpenLocked(uri)
                    val renderer = activeRenderer
                        ?: throw IllegalStateException("Chưa mở tài liệu PDF.")
                    // Higher resolution improves Vietnamese diacritics recognition during offline OCR
                    renderLocked(renderer, pageIndex, targetWidthPx = 2048)
                }
                try {
                    val ocrRaw = runOfflineOcr(ocrBitmap)
                    val normalizedOcr = SentenceSplitter.normalizeExtractedText(ocrRaw)
                    if (normalizedOcr.isNotBlank() || forceOcr) {
                        extracted = normalizedOcr
                        usedOcr = true
                    }
                } finally {
                    ocrBitmap.recycle()
                }
            }

            val sentences = SentenceSplitter.splitIntoSentences(extracted)
            PageExtractionResult(
                pageIndex = pageIndex,
                rawText = extracted,
                sentences = sentences,
                usedOcr = usedOcr
            )
        }
    }

    private fun extractEmbeddedTextLocked(uri: Uri, pageIndex: Int): String {
        return try {
            ensurePdfBoxInit()
            ensurePdDocumentOpenLocked(uri)
            val doc = activePdDocument ?: return ""
            val oneBasedPage = pageIndex + 1
            if (oneBasedPage < 1 || oneBasedPage > doc.numberOfPages) return ""
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
                startPage = oneBasedPage
                endPage = oneBasedPage
            }
            SentenceSplitter.normalizeExtractedText(stripper.getText(doc))
        } catch (_: Throwable) {
            ""
        }
    }

    private fun ensureRendererOpenLocked(uri: Uri) {
        if (currentUri == uri && activeRenderer != null) return
        closeLocked()
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Không còn quyền truy cập tệp PDF này.")
        val renderer = PdfRenderer(pfd)
        currentUri = uri
        activePfd = pfd
        activeRenderer = renderer
    }

    private fun ensurePdDocumentOpenLocked(uri: Uri) {
        if (currentUri == uri && activePdDocument != null) return
        activePdDocument?.let { runCatching { it.close() } }
        activePdDocument = null
        activeTempPdfFile?.delete()
        activeTempPdfFile = null

        val tempFile = File.createTempFile("pdfbox_cache_", ".pdf", context.cacheDir)
        context.contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Không đọc được dữ liệu PDF.")

        activeTempPdfFile = tempFile
        activePdDocument = PDDocument.load(tempFile, MemoryUsageSetting.setupTempFileOnly())
    }

    private fun renderLocked(
        renderer: PdfRenderer,
        pageIndex: Int,
        targetWidthPx: Int
    ): Bitmap {
        renderer.openPage(pageIndex).use { page ->
            val safeTargetWidth = targetWidthPx.coerceIn(600, 2400)
            val aspectRatio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
            val width = safeTargetWidth
            val height = (width * aspectRatio).toInt().coerceIn(400, 3400)

            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        }
    }

    private suspend fun runOfflineOcr(bitmap: Bitmap): String =
        suspendCancellableCoroutine { continuation ->
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            textRecognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val blockTexts = visionText.textBlocks.joinToString("\n\n") { block ->
                        block.lines.joinToString(" ") { it.text.trim() }
                    }
                    if (continuation.isActive) {
                        continuation.resume(blockTexts.ifBlank { visionText.text })
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(error)
                    }
                }
        }

    private fun resolveDisplayName(uri: Uri): String {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Tài liệu PDF" } ?: "Tài liệu PDF"
    }

    suspend fun close() {
        withContext(Dispatchers.IO) {
            pdfMutex.withLock {
                closeLocked()
            }
        }
    }

    private fun closeLocked() {
        activePdDocument?.let { runCatching { it.close() } }
        activePdDocument = null
        activeTempPdfFile?.let { runCatching { it.delete() } }
        activeTempPdfFile = null
        activeRenderer?.let { runCatching { it.close() } }
        activeRenderer = null
        activePfd?.let { runCatching { it.close() } }
        activePfd = null
        currentUri = null
    }
}
