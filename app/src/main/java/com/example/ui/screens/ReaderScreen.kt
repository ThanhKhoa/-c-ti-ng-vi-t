package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PdfDocumentEntity
import com.example.data.preferences.ReaderPaperStyle
import com.example.data.preferences.ReaderSettings
import com.example.engine.TtsState
import com.example.ui.ReaderUiState
import com.example.ui.ReaderViewMode
import com.example.ui.components.ReaderPlayerBar
import com.example.ui.theme.DarkHighlight
import com.example.ui.theme.InkCharcoal
import com.example.ui.theme.LightHighlight
import com.example.ui.theme.LoraSerifFamily
import com.example.ui.theme.NightBackground
import com.example.ui.theme.NightText
import com.example.ui.theme.PaperSurface
import com.example.ui.theme.SepiaBackground
import com.example.ui.theme.SepiaHighlight
import com.example.ui.theme.SepiaText

@Composable
fun ReaderScreen(
    uiState: ReaderUiState,
    ttsState: TtsState,
    settings: ReaderSettings,
    recentDocuments: List<PdfDocumentEntity>,
    onPickPdf: () -> Unit,
    onOpenRecent: (PdfDocumentEntity) -> Unit,
    onSelectViewMode: (ReaderViewMode) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onRescanOcr: () -> Unit,
    onToggleForceOcrForDoc: () -> Unit,
    onPlayFromSentence: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onPreviousSentence: () -> Unit,
    onNextSentence: () -> Unit,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onCycleSpeed: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onDismissTtsBanner: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPageJumpDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            if (!ttsState.isVietnameseAvailable && !uiState.ttsMissingBannerDismissed) {
                MissingVietnameseTtsBanner(
                    onOpenSettings = onOpenTtsSettings,
                    onDismiss = onDismissTtsBanner
                )
            }

            if (uiState.errorMessage != null) {
                ErrorBanner(
                    message = uiState.errorMessage,
                    onDismiss = onDismissError
                )
            }

            if (uiState.isLoadingDocument) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Đang mở tài liệu PDF...",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            } else if (uiState.activeDocument == null) {
                ReaderEmptyState(
                    recentDocuments = recentDocuments.take(3),
                    onPickPdf = onPickPdf,
                    onOpenRecent = onOpenRecent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                ActiveDocumentHeader(
                    title = uiState.activeDocument.displayName,
                    currentPage = uiState.currentPageIndex + 1,
                    totalPages = uiState.totalPages,
                    usedOcr = uiState.usedOcr,
                    forceOcrForDoc = uiState.forceOcrForDoc,
                    viewMode = uiState.viewMode,
                    onPickPdf = onPickPdf,
                    onOpenPageJump = { showPageJumpDialog = true },
                    onSelectViewMode = onSelectViewMode,
                    onRescanOcr = onRescanOcr,
                    onToggleForceOcrForDoc = onToggleForceOcrForDoc
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (uiState.viewMode == ReaderViewMode.SPLIT || uiState.viewMode == ReaderViewMode.PAGE_PREVIEW) {
                            PdfPagePreviewPane(
                                bitmap = uiState.pageBitmap,
                                isFullHeight = uiState.viewMode == ReaderViewMode.PAGE_PREVIEW,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (uiState.viewMode == ReaderViewMode.PAGE_PREVIEW) {
                                            Modifier.weight(1f)
                                        } else {
                                            Modifier.height(210.dp)
                                        }
                                    )
                            )
                        }

                        if (uiState.viewMode == ReaderViewMode.SPLIT || uiState.viewMode == ReaderViewMode.TEXT_ONLY) {
                            ExtractedSentencesPane(
                                sentences = uiState.sentences,
                                activeSentenceIndex = uiState.selectedSentenceIndex,
                                isSpeaking = ttsState.isSpeaking,
                                isLoadingPage = uiState.isLoadingPage,
                                isRunningOcr = uiState.isRunningOcr,
                                paperStyle = settings.readerPaperStyle,
                                fontSizeSp = settings.readerFontSizeSp,
                                onSentenceClick = onPlayFromSentence,
                                onRescanOcr = onRescanOcr,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }

                ReaderPlayerBar(
                    isSpeaking = ttsState.isSpeaking,
                    hasSentences = uiState.sentences.isNotEmpty(),
                    currentSentenceIndex = uiState.selectedSentenceIndex,
                    totalSentences = uiState.sentences.size,
                    currentPageIndex = uiState.currentPageIndex,
                    totalPages = uiState.totalPages,
                    speechRate = settings.speechRate,
                    onTogglePlayPause = onTogglePlayPause,
                    onStop = onStop,
                    onPreviousSentence = onPreviousSentence,
                    onNextSentence = onNextSentence,
                    onPreviousPage = onPreviousPage,
                    onNextPage = onNextPage,
                    onCycleSpeed = onCycleSpeed
                )
            }
        }
    }

    if (showPageJumpDialog && uiState.totalPages > 0) {
        JumpToPageDialog(
            currentPage = uiState.currentPageIndex + 1,
            totalPages = uiState.totalPages,
            onDismiss = { showPageJumpDialog = false },
            onConfirmPage = { target ->
                showPageJumpDialog = false
                onJumpToPage(target)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderEmptyState(
    recentDocuments: List<PdfDocumentEntity>,
    onPickPdf: () -> Unit,
    onOpenRecent: (PdfDocumentEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                            )
                        )
                    )
                    .padding(24.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Text(
                        text = "Đọc PDF thành tiếng mọi lúc",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = "Mở sách, tài liệu học tập hoặc file PDF scan từ điện thoại. Ứng dụng tự nhận diện chữ bằng OCR và đọc thành tiếng hoàn toàn ngoại tuyến.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FeaturePill(icon = Icons.Rounded.OfflineBolt, label = "100% Offline")
                        FeaturePill(icon = Icons.Rounded.DocumentScanner, label = "OCR bản scan")
                        FeaturePill(icon = Icons.Rounded.RecordVoiceOver, label = "Giọng Tiếng Việt")
                    }

                    Button(
                        onClick = onPickPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("pick_pdf_hero_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Chọn file PDF từ máy",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }

        if (recentDocuments.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Mở lại gần đây",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                recentDocuments.forEach { doc ->
                    Card(
                        onClick = { onOpenRecent(doc) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_recent_card"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.PictureAsPdf,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = doc.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Trang ${doc.lastPageIndex + 1} / ${doc.totalPages}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (doc.isScannedDetected) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Text(
                                        text = "OCR",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveDocumentHeader(
    title: String,
    currentPage: Int,
    totalPages: Int,
    usedOcr: Boolean,
    forceOcrForDoc: Boolean,
    viewMode: ReaderViewMode,
    onPickPdf: () -> Unit,
    onOpenPageJump: () -> Unit,
    onSelectViewMode: (ReaderViewMode) -> Unit,
    onRescanOcr: () -> Unit,
    onToggleForceOcrForDoc: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    onClick = onOpenPageJump,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("page_jump_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = "Trang $currentPage/$totalPages",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                IconButton(
                    onClick = onPickPdf,
                    modifier = Modifier.testTag("header_pick_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "Chọn file PDF khác"
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ReaderViewMode.entries.forEach { mode ->
                    FilterChip(
                        selected = viewMode == mode,
                        onClick = { onSelectViewMode(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("view_mode_${mode.name.lowercase()}")
                    )
                }

                AssistChip(
                    onClick = onRescanOcr,
                    label = {
                        Text(
                            text = if (usedOcr) "OCR (Quét lại)" else "Quét OCR",
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("rescan_ocr_chip")
                )

                FilterChip(
                    selected = forceOcrForDoc,
                    onClick = onToggleForceOcrForDoc,
                    label = { Text("Bắt buộc OCR", style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("force_ocr_doc_chip")
                )
            }
        }
    }
}

@Composable
private fun PdfPagePreviewPane(
    bitmap: Bitmap?,
    isFullHeight: Boolean,
    modifier: Modifier = Modifier
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }

    Box(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap == null) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                scale = if (scale > 1.2f) 1f else 1.85f
                            }
                        )
                    },
                contentAlignment = Alignment.TopCenter
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Hình ảnh trang PDF",
                    contentScale = if (isFullHeight) ContentScale.FillWidth else ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .padding(6.dp)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { scale = (scale - 0.3f).coerceAtLeast(1f) },
                            modifier = Modifier.testTag("zoom_out_button")
                        ) {
                            Icon(Icons.Rounded.ZoomOut, contentDescription = "Thu nhỏ")
                        }
                        IconButton(
                            onClick = { scale = (scale + 0.3f).coerceAtMost(2.5f) },
                            modifier = Modifier.testTag("zoom_in_button")
                        ) {
                            Icon(Icons.Rounded.ZoomIn, contentDescription = "Phóng to")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtractedSentencesPane(
    sentences: List<String>,
    activeSentenceIndex: Int,
    isSpeaking: Boolean,
    isLoadingPage: Boolean,
    isRunningOcr: Boolean,
    paperStyle: ReaderPaperStyle,
    fontSizeSp: Float,
    onSentenceClick: (Int) -> Unit,
    onRescanOcr: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSystemDark = isSystemInDarkTheme()
    val (bgColor, textColor, highlightColor) = when (paperStyle) {
        ReaderPaperStyle.SYSTEM -> {
            if (isSystemDark) Triple(NightBackground, NightText, DarkHighlight)
            else Triple(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onBackground, LightHighlight)
        }
        ReaderPaperStyle.PAPER -> Triple(PaperSurface, InkCharcoal, LightHighlight)
        ReaderPaperStyle.SEPIA -> Triple(SepiaBackground, SepiaText, SepiaHighlight)
        ReaderPaperStyle.DARK -> Triple(NightBackground, NightText, DarkHighlight)
    }

    val listState = rememberLazyListState()

    LaunchedEffect(activeSentenceIndex, sentences.size) {
        if (sentences.isNotEmpty() && activeSentenceIndex in sentences.indices) {
            listState.animateScrollToItem(activeSentenceIndex)
        }
    }

    Box(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(bgColor)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
    ) {
        when {
            isLoadingPage -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (isRunningOcr) "Đang nhận diện chữ (OCR) offline..." else "Đang trích xuất nội dung trang...",
                        style = MaterialTheme.typography.titleSmall,
                        color = textColor
                    )
                }
            }
            sentences.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DocumentScanner,
                        contentDescription = null,
                        tint = textColor.copy(alpha = 0.6f),
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Trang này chưa có chữ hoặc ảnh quá mờ.",
                        style = MaterialTheme.typography.titleSmall,
                        color = textColor
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onRescanOcr,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Thử quét OCR lại")
                    }
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(sentences) { index, sentence ->
                        val isCurrent = index == activeSentenceIndex
                        val itemBg = if (isCurrent) {
                            highlightColor.copy(alpha = if (isSpeaking) 0.95f else 0.55f)
                        } else {
                            Color.Transparent
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(itemBg)
                                .clickable { onSentenceClick(index) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("sentence_item_$index"),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isCurrent && isSpeaking) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = "Đang đọc",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier
                                        .padding(top = 3.dp)
                                        .size(18.dp)
                                )
                            }
                            Text(
                                text = sentence,
                                fontFamily = LoraSerifFamily,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.52f).sp,
                                fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                                color = textColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MissingVietnameseTtsBanner(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Chưa có gói giọng Tiếng Việt",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "Bật giọng Google Tiếng Việt trong Cài đặt TTS để đọc mượt mà.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
                TextButton(
                    onClick = onOpenSettings,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_tts_settings_banner_button")
                ) {
                    Text("Mở cài đặt giọng đọc")
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_tts_banner_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Đóng thông báo",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible = true) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.errorContainer
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Đóng lỗi",
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun JumpToPageDialog(
    currentPage: Int,
    totalPages: Int,
    onDismiss: () -> Unit,
    onConfirmPage: (Int) -> Unit
) {
    var input by remember { mutableStateOf(currentPage.toString()) }
    val parsed = input.toIntOrNull()
    val isValid = parsed != null && parsed in 1..totalPages

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chuyển đến trang") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Nhập số trang từ 1 đến $totalPages",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { value -> input = value.filter { it.isDigit() } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Số trang") },
                    isError = input.isNotEmpty() && !isValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jump_page_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { parsed?.let(onConfirmPage) },
                enabled = isValid,
                modifier = Modifier.testTag("jump_page_confirm")
            ) {
                Text("Đi tới")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Huỷ")
            }
        }
    )
}
