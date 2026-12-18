package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.TtsController
import com.example.ui.ReaderTab
import com.example.ui.ReaderViewModel
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PdfReaderTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ReaderViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handlePdfIntent(intent)

        setContent {
            PdfReaderTheme {
                PdfReaderApp(
                    viewModel = viewModel,
                    onKeepScreenOnChanged = { keepOn ->
                        if (keepOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshTtsAvailability()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePdfIntent(intent)
    }

    private fun handlePdfIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri: Uri? = intent.data
            if (uri != null) {
                viewModel.openPdf(uri)
            }
        }
    }
}

@Composable
fun PdfReaderApp(
    viewModel: ReaderViewModel,
    onKeepScreenOnChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val recentDocs by viewModel.recentDocuments.collectAsStateWithLifecycle()

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.openPdf(uri)
        }
    }

    val shouldKeepScreenOn = settings.keepScreenOn && ttsState.isSpeaking
    DisposableEffect(shouldKeepScreenOn) {
        onKeepScreenOnChanged(shouldKeepScreenOn)
        onDispose { onKeepScreenOnChanged(false) }
    }

    if (uiState.selectedTab != ReaderTab.READER) {
        BackHandler {
            viewModel.selectTab(ReaderTab.READER)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            NavigationBar(
                windowInsets = WindowInsets.navigationBars,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                NavigationBarItem(
                    selected = uiState.selectedTab == ReaderTab.READER,
                    onClick = { viewModel.selectTab(ReaderTab.READER) },
                    icon = {
                        Icon(
                            imageVector = if (uiState.selectedTab == ReaderTab.READER) {
                                Icons.AutoMirrored.Rounded.MenuBook
                            } else {
                                Icons.AutoMirrored.Outlined.MenuBook
                            },
                            contentDescription = "Đọc PDF"
                        )
                    },
                    label = { Text("Đọc PDF") },
                    modifier = Modifier.testTag("nav_tab_reader")
                )

                NavigationBarItem(
                    selected = uiState.selectedTab == ReaderTab.LIBRARY,
                    onClick = { viewModel.selectTab(ReaderTab.LIBRARY) },
                    icon = {
                        Icon(
                            imageVector = if (uiState.selectedTab == ReaderTab.LIBRARY) {
                                Icons.Rounded.LibraryBooks
                            } else {
                                Icons.Outlined.LibraryBooks
                            },
                            contentDescription = "Thư viện"
                        )
                    },
                    label = { Text("Thư viện") },
                    modifier = Modifier.testTag("nav_tab_library")
                )

                NavigationBarItem(
                    selected = uiState.selectedTab == ReaderTab.SETTINGS,
                    onClick = { viewModel.selectTab(ReaderTab.SETTINGS) },
                    icon = {
                        Icon(
                            imageVector = if (uiState.selectedTab == ReaderTab.SETTINGS) {
                                Icons.Rounded.Tune
                            } else {
                                Icons.Outlined.Tune
                            },
                            contentDescription = "Cài đặt"
                        )
                    },
                    label = { Text("Cài đặt") },
                    modifier = Modifier.testTag("nav_tab_settings")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (uiState.selectedTab) {
                ReaderTab.READER -> ReaderScreen(
                    uiState = uiState,
                    ttsState = ttsState,
                    settings = settings,
                    recentDocuments = recentDocs,
                    onPickPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                    onOpenRecent = { doc -> viewModel.openPdf(Uri.parse(doc.uriString)) },
                    onSelectViewMode = viewModel::setViewMode,
                    onJumpToPage = viewModel::jumpToPage,
                    onRescanOcr = viewModel::rescanCurrentPageWithOcr,
                    onToggleForceOcrForDoc = viewModel::toggleForceOcrForDocument,
                    onPlayFromSentence = viewModel::playFromSentence,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onStop = viewModel::stopPlayback,
                    onPreviousSentence = viewModel::previousSentence,
                    onNextSentence = viewModel::nextSentence,
                    onPreviousPage = viewModel::previousPage,
                    onNextPage = { viewModel.nextPage() },
                    onCycleSpeed = viewModel::cycleSpeechRate,
                    onOpenTtsSettings = { TtsController.openTtsSettings(context) },
                    onDismissTtsBanner = viewModel::dismissTtsMissingBanner,
                    onDismissError = viewModel::clearError
                )

                ReaderTab.LIBRARY -> LibraryScreen(
                    recentDocuments = recentDocs,
                    activeUriString = uiState.activeDocument?.uriString,
                    onPickPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                    onOpenDocument = { doc -> viewModel.openPdf(Uri.parse(doc.uriString)) },
                    onDeleteDocument = viewModel::deleteRecentDocument
                )

                ReaderTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    ttsState = ttsState,
                    onSpeechRateChange = viewModel::setSpeechRate,
                    onSpeechPitchChange = viewModel::setSpeechPitch,
                    onLocaleTagChange = viewModel::setLocaleTag,
                    onAutoAdvanceChange = viewModel::setAutoAdvancePage,
                    onAutoOcrChange = viewModel::setAutoOcrWhenEmpty,
                    onKeepScreenOnChange = viewModel::setKeepScreenOn,
                    onPaperStyleChange = viewModel::setPaperStyle,
                    onFontSizeChange = viewModel::setFontSizeSp,
                    onTestVoice = viewModel::speakSampleVoice,
                    onOpenSystemTtsSettings = { TtsController.openTtsSettings(context) }
                )
            }
        }
    }
}
