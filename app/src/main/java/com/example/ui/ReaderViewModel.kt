package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CachedPageTextEntity
import com.example.data.local.PdfDatabase
import com.example.data.local.PdfDocumentEntity
import com.example.data.preferences.ReaderPaperStyle
import com.example.data.preferences.ReaderPreferencesRepository
import com.example.data.preferences.ReaderSettings
import com.example.engine.PdfProcessor
import com.example.engine.SentenceSplitter
import com.example.engine.TtsController
import com.example.engine.TtsState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ReaderTab {
    READER,
    LIBRARY,
    SETTINGS
}

enum class ReaderViewMode(val label: String) {
    SPLIT("Trang + Chữ"),
    TEXT_ONLY("Chỉ văn bản"),
    PAGE_PREVIEW("Chỉ trang PDF")
}

data class ReaderUiState(
    val selectedTab: ReaderTab = ReaderTab.READER,
    val activeDocument: PdfDocumentEntity? = null,
    val currentPageIndex: Int = 0,
    val totalPages: Int = 0,
    val pageBitmap: Bitmap? = null,
    val sentences: List<String> = emptyList(),
    val rawText: String = "",
    val usedOcr: Boolean = false,
    val forceOcrForDoc: Boolean = false,
    val isLoadingDocument: Boolean = false,
    val isLoadingPage: Boolean = false,
    val isRunningOcr: Boolean = false,
    val selectedSentenceIndex: Int = 0,
    val viewMode: ReaderViewMode = ReaderViewMode.SPLIT,
    val errorMessage: String? = null,
    val ttsMissingBannerDismissed: Boolean = false
)

class ReaderViewModel(application: Application) : AndroidViewModel(application) {

    private val database = PdfDatabase.getInstance(application)
    private val dao = database.pdfDocumentDao()
    private val prefsRepo = ReaderPreferencesRepository(application)
    private val pdfProcessor = PdfProcessor(application)
    private val ttsController = TtsController(application)

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    val ttsState: StateFlow<TtsState> = ttsController.state

    val settings: StateFlow<ReaderSettings> = prefsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderSettings())

    val recentDocuments: StateFlow<List<PdfDocumentEntity>> = dao.observeRecentDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var pageLoadJob: Job? = null
    private var prefetchJob: Job? = null

    init {
        viewModelScope.launch {
            ttsController.state.collectLatest { tts ->
                if (tts.isSpeaking) {
                    _uiState.update { state ->
                        if (state.selectedSentenceIndex != tts.currentSentenceIndex) {
                            state.copy(selectedSentenceIndex = tts.currentSentenceIndex)
                        } else {
                            state
                        }
                    }
                    val doc = _uiState.value.activeDocument
                    if (doc != null) {
                        dao.updateProgress(
                            uriString = doc.uriString,
                            pageIndex = _uiState.value.currentPageIndex,
                            sentenceIndex = tts.currentSentenceIndex,
                            openedAt = System.currentTimeMillis()
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: ReaderTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun setViewMode(mode: ReaderViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun dismissTtsMissingBanner() {
        _uiState.update { it.copy(ttsMissingBannerDismissed = true) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun refreshTtsAvailability() {
        ttsController.refreshVoiceAvailability()
    }

    fun openPdf(uri: Uri) {
        viewModelScope.launch {
            ttsController.stop()
            _uiState.update {
                it.copy(
                    selectedTab = ReaderTab.READER,
                    isLoadingDocument = true,
                    errorMessage = null
                )
            }

            runCatching {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            val openResult = pdfProcessor.openDocument(uri)
            openResult.onSuccess { info ->
                if (info.pageCount <= 0) {
                    _uiState.update {
                        it.copy(
                            isLoadingDocument = false,
                            errorMessage = "Tài liệu PDF này không có trang nào."
                        )
                    }
                    return@launch
                }

                val existing = dao.getDocument(info.uriString)
                val restoredPage = (existing?.lastPageIndex ?: 0).coerceIn(0, info.pageCount - 1)
                val restoredSentence = existing?.lastSentenceIndex ?: 0
                val forceOcr = existing?.forceOcr ?: false

                val docEntity = PdfDocumentEntity(
                    uriString = info.uriString,
                    displayName = info.displayName,
                    totalPages = info.pageCount,
                    lastPageIndex = restoredPage,
                    lastSentenceIndex = restoredSentence,
                    lastOpenedAt = System.currentTimeMillis(),
                    forceOcr = forceOcr,
                    isScannedDetected = existing?.isScannedDetected ?: false
                )
                dao.upsertDocument(docEntity)

                _uiState.update {
                    it.copy(
                        activeDocument = docEntity,
                        currentPageIndex = restoredPage,
                        totalPages = info.pageCount,
                        forceOcrForDoc = forceOcr,
                        selectedSentenceIndex = restoredSentence,
                        isLoadingDocument = false,
                        errorMessage = null
                    )
                }
                loadPage(
                    pageIndex = restoredPage,
                    autoStartTts = false,
                    startSentenceIndex = restoredSentence
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingDocument = false,
                        errorMessage = err.message ?: "Không thể mở tệp PDF."
                    )
                }
            }
        }
    }

    fun jumpToPage(oneBasedPage: Int) {
        val total = _uiState.value.totalPages
        if (total <= 0) return
        val targetIndex = (oneBasedPage - 1).coerceIn(0, total - 1)
        val wasSpeaking = ttsState.value.isSpeaking
        ttsController.stop()
        loadPage(
            pageIndex = targetIndex,
            autoStartTts = wasSpeaking,
            startSentenceIndex = 0
        )
    }

    fun previousPage() {
        val current = _uiState.value.currentPageIndex
        if (current > 0) {
            val wasSpeaking = ttsState.value.isSpeaking
            ttsController.stop()
            loadPage(current - 1, autoStartTts = wasSpeaking, startSentenceIndex = 0)
        }
    }

    fun nextPage(autoStart: Boolean = ttsState.value.isSpeaking) {
        val state = _uiState.value
        if (state.currentPageIndex + 1 < state.totalPages) {
            ttsController.stop()
            loadPage(state.currentPageIndex + 1, autoStartTts = autoStart, startSentenceIndex = 0)
        }
    }

    fun rescanCurrentPageWithOcr() {
        val state = _uiState.value
        if (state.activeDocument == null) return
        ttsController.stop()
        loadPage(
            pageIndex = state.currentPageIndex,
            autoStartTts = false,
            startSentenceIndex = 0,
            forceReOcr = true
        )
    }

    fun toggleForceOcrForDocument() {
        val doc = _uiState.value.activeDocument ?: return
        val nextForce = !_uiState.value.forceOcrForDoc
        viewModelScope.launch {
            dao.updateForceOcr(doc.uriString, nextForce)
            dao.clearCachedPagesForDocument(doc.uriString)
            _uiState.update {
                it.copy(
                    forceOcrForDoc = nextForce,
                    activeDocument = doc.copy(forceOcr = nextForce)
                )
            }
            ttsController.stop()
            loadPage(
                pageIndex = _uiState.value.currentPageIndex,
                autoStartTts = false,
                startSentenceIndex = 0,
                forceReOcr = nextForce
            )
        }
    }

    private fun loadPage(
        pageIndex: Int,
        autoStartTts: Boolean,
        startSentenceIndex: Int,
        forceReOcr: Boolean = false
    ) {
        val doc = _uiState.value.activeDocument ?: return
        val uri = Uri.parse(doc.uriString)

        pageLoadJob?.cancel()
        prefetchJob?.cancel()

        pageLoadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    currentPageIndex = pageIndex,
                    isLoadingPage = true,
                    isRunningOcr = forceReOcr || it.forceOcrForDoc,
                    errorMessage = null
                )
            }

            // 1. Render visual PDF page bitmap
            val bitmapResult = pdfProcessor.renderPageBitmap(uri, pageIndex)
            val newBitmap = bitmapResult.getOrNull()
            if (bitmapResult.isFailure) {
                _uiState.update {
                    it.copy(
                        isLoadingPage = false,
                        isRunningOcr = false,
                        errorMessage = bitmapResult.exceptionOrNull()?.message
                            ?: "Không thể hiển thị trang PDF."
                    )
                }
                return@launch
            }

            _uiState.update { state ->
                state.copy(pageBitmap = newBitmap)
            }

            // 2. Check cached page text unless forceReOcr
            val cacheId = CachedPageTextEntity.makeId(doc.uriString, pageIndex)
            val cached = if (!forceReOcr) dao.getCachedPage(cacheId) else null

            val rawText: String
            val sentences: List<String>
            val usedOcr: Boolean

            if (cached != null) {
                rawText = cached.text
                sentences = SentenceSplitter.splitIntoSentences(cached.text)
                usedOcr = cached.usedOcr
            } else {
                val forceOcrNow = forceReOcr || _uiState.value.forceOcrForDoc
                if (!forceOcrNow) {
                    _uiState.update { it.copy(isRunningOcr = false) }
                }
                val extraction = pdfProcessor.extractPageText(
                    uri = uri,
                    pageIndex = pageIndex,
                    forceOcr = forceOcrNow,
                    autoOcrWhenEmpty = settings.value.autoOcrWhenEmpty
                )
                if (extraction.isFailure) {
                    _uiState.update {
                        it.copy(
                            isLoadingPage = false,
                            isRunningOcr = false,
                            sentences = emptyList(),
                            rawText = "",
                            errorMessage = extraction.exceptionOrNull()?.message
                                ?: "Lỗi trích xuất nội dung trang."
                        )
                    }
                    return@launch
                }
                val res = extraction.getOrThrow()
                rawText = res.rawText
                sentences = res.sentences
                usedOcr = res.usedOcr

                dao.upsertCachedPage(
                    CachedPageTextEntity(
                        id = cacheId,
                        uriString = doc.uriString,
                        pageIndex = pageIndex,
                        text = rawText,
                        usedOcr = usedOcr
                    )
                )
                if (usedOcr) {
                    dao.markScannedDetected(doc.uriString)
                }
            }

            val clampedSentence = if (sentences.isNotEmpty()) {
                startSentenceIndex.coerceIn(0, sentences.lastIndex)
            } else {
                0
            }

            dao.updateProgress(
                uriString = doc.uriString,
                pageIndex = pageIndex,
                sentenceIndex = clampedSentence,
                openedAt = System.currentTimeMillis()
            )

            _uiState.update {
                it.copy(
                    sentences = sentences,
                    rawText = rawText,
                    usedOcr = usedOcr,
                    selectedSentenceIndex = clampedSentence,
                    isLoadingPage = false,
                    isRunningOcr = false
                )
            }

            if (autoStartTts) {
                if (sentences.isNotEmpty()) {
                    startSpeakingFrom(clampedSentence)
                } else if (settings.value.autoAdvancePage && pageIndex + 1 < _uiState.value.totalPages) {
                    // Skip blank pages automatically during continuous listening
                    loadPage(pageIndex + 1, autoStartTts = true, startSentenceIndex = 0)
                }
            }

            // Prefetch next page text in background for seamless auto-advance
            prefetchNextPage(uri, doc.uriString, pageIndex + 1, _uiState.value.totalPages)
        }
    }

    private fun prefetchNextPage(uri: Uri, uriString: String, nextPage: Int, totalPages: Int) {
        if (nextPage >= totalPages) return
        prefetchJob = viewModelScope.launch {
            val cacheId = CachedPageTextEntity.makeId(uriString, nextPage)
            if (dao.getCachedPage(cacheId) != null) return@launch
            val forceOcr = _uiState.value.forceOcrForDoc
            pdfProcessor.extractPageText(
                uri = uri,
                pageIndex = nextPage,
                forceOcr = forceOcr,
                autoOcrWhenEmpty = settings.value.autoOcrWhenEmpty
            ).onSuccess { res ->
                dao.upsertCachedPage(
                    CachedPageTextEntity(
                        id = cacheId,
                        uriString = uriString,
                        pageIndex = nextPage,
                        text = res.rawText,
                        usedOcr = res.usedOcr
                    )
                )
            }
        }
    }

    fun togglePlayPause() {
        if (ttsState.value.isSpeaking) {
            ttsController.pause()
        } else {
            val sentences = _uiState.value.sentences
            if (sentences.isEmpty()) return
            val index = _uiState.value.selectedSentenceIndex.coerceIn(0, sentences.lastIndex)
            startSpeakingFrom(index)
        }
    }

    fun playFromSentence(index: Int) {
        val sentences = _uiState.value.sentences
        if (index !in sentences.indices) return
        _uiState.update { it.copy(selectedSentenceIndex = index) }
        startSpeakingFrom(index)
    }

    fun previousSentence() {
        val sentences = _uiState.value.sentences
        if (sentences.isEmpty()) return
        val prev = (_uiState.value.selectedSentenceIndex - 1).coerceAtLeast(0)
        _uiState.update { it.copy(selectedSentenceIndex = prev) }
        if (ttsState.value.isSpeaking) {
            startSpeakingFrom(prev)
        }
    }

    fun nextSentence() {
        val sentences = _uiState.value.sentences
        if (sentences.isEmpty()) return
        val next = _uiState.value.selectedSentenceIndex + 1
        if (next < sentences.size) {
            _uiState.update { it.copy(selectedSentenceIndex = next) }
            if (ttsState.value.isSpeaking) {
                startSpeakingFrom(next)
            }
        } else if (_uiState.value.currentPageIndex + 1 < _uiState.value.totalPages) {
            nextPage(autoStart = ttsState.value.isSpeaking)
        }
    }

    fun stopPlayback() {
        ttsController.stop()
        _uiState.update { it.copy(selectedSentenceIndex = 0) }
    }

    private fun startSpeakingFrom(index: Int) {
        val sentences = _uiState.value.sentences
        if (sentences.isEmpty()) return
        val prefs = settings.value
        ttsController.speakSentences(
            sentences = sentences,
            startIndex = index,
            localeTag = prefs.preferredLocaleTag,
            rate = prefs.speechRate,
            pitch = prefs.speechPitch,
            onPageCompleted = {
                val state = _uiState.value
                if (settings.value.autoAdvancePage && state.currentPageIndex + 1 < state.totalPages) {
                    loadPage(
                        pageIndex = state.currentPageIndex + 1,
                        autoStartTts = true,
                        startSentenceIndex = 0
                    )
                }
            }
        )
    }

    fun cycleSpeechRate() {
        val current = settings.value.speechRate
        val presets = listOf(0.85f, 1.0f, 1.25f, 1.5f, 1.75f)
        val next = presets.firstOrNull { it > current + 0.05f } ?: presets.first()
        setSpeechRate(next)
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            prefsRepo.setSpeechRate(rate)
            val s = settings.value
            ttsController.updateProsodyIfNeeded(rate, s.speechPitch, s.preferredLocaleTag)
        }
    }

    fun setSpeechPitch(pitch: Float) {
        viewModelScope.launch {
            prefsRepo.setSpeechPitch(pitch)
            val s = settings.value
            ttsController.updateProsodyIfNeeded(s.speechRate, pitch, s.preferredLocaleTag)
        }
    }

    fun setLocaleTag(tag: String) {
        viewModelScope.launch {
            prefsRepo.setLocaleTag(tag)
            val s = settings.value
            ttsController.updateProsodyIfNeeded(s.speechRate, s.speechPitch, tag)
        }
    }

    fun setAutoAdvancePage(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoAdvancePage(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setKeepScreenOn(enabled) }
    }

    fun setAutoOcrWhenEmpty(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoOcrWhenEmpty(enabled) }
    }

    fun setPaperStyle(style: ReaderPaperStyle) {
        viewModelScope.launch { prefsRepo.setReaderPaperStyle(style) }
    }

    fun setFontSizeSp(sizeSp: Float) {
        viewModelScope.launch { prefsRepo.setReaderFontSizeSp(sizeSp) }
    }

    fun speakSampleVoice() {
        val s = settings.value
        val sample = if (s.preferredLocaleTag == "en-US") {
            "Hello! PdfReader is ready to read your documents aloud offline."
        } else {
            "Xin chào! PdfReader đã sẵn sàng đọc tài liệu PDF ngoại tuyến bằng tiếng Việt."
        }
        ttsController.speakSample(sample, s.preferredLocaleTag, s.speechRate, s.speechPitch)
    }

    fun deleteRecentDocument(uriString: String) {
        viewModelScope.launch {
            if (_uiState.value.activeDocument?.uriString == uriString) {
                ttsController.stop()
                pdfProcessor.close()
                _uiState.update {
                    it.copy(
                        activeDocument = null,
                        pageBitmap = null,
                        sentences = emptyList(),
                        rawText = "",
                        currentPageIndex = 0,
                        totalPages = 0
                    )
                }
            }
            dao.clearCachedPagesForDocument(uriString)
            dao.deleteDocument(uriString)
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsController.release()
        viewModelScope.launch { pdfProcessor.close() }
    }
}
