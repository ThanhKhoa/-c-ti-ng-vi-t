package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.SettingsVoice
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.preferences.ReaderPaperStyle
import com.example.data.preferences.ReaderSettings
import com.example.engine.TtsState
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: ReaderSettings,
    ttsState: TtsState,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onLocaleTagChange: (String) -> Unit,
    onAutoAdvanceChange: (Boolean) -> Unit,
    onAutoOcrChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onPaperStyleChange: (ReaderPaperStyle) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onOpenSystemTtsSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Cài đặt đọc & Giọng nói",
                style = MaterialTheme.typography.headlineMedium
            )

            // Voice & TTS Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsVoice,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Giọng đọc thành tiếng (TTS)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Bộ đọc: ${ttsState.engineLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text("Ngôn ngữ ưu tiên", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val locales = listOf(
                            "vi-VN" to "Tiếng Việt",
                            "en-US" to "English",
                            "auto" to "Mặc định máy"
                        )
                        locales.forEach { (tag, label) ->
                            FilterChip(
                                selected = settings.preferredLocaleTag == tag,
                                onClick = { onLocaleTagChange(tag) },
                                label = { Text(label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("locale_chip_$tag")
                            )
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Tốc độ đọc", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = String.format(Locale.US, "%.2fx", settings.speechRate),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.speechRate,
                            onValueChange = onSpeechRateChange,
                            valueRange = 0.6f..2.0f,
                            modifier = Modifier.testTag("speech_rate_slider")
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Cao độ giọng", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = String.format(Locale.US, "%.2f", settings.speechPitch),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.speechPitch,
                            onValueChange = onSpeechPitchChange,
                            valueRange = 0.7f..1.4f,
                            modifier = Modifier.testTag("speech_pitch_slider")
                        )
                    }

                    Button(
                        onClick = onTestVoice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("test_voice_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Nghe thử giọng đọc")
                    }
                }
            }

            // Reading & OCR Behavior Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Tùy chọn đọc & OCR", style = MaterialTheme.typography.titleMedium)

                    SettingSwitchRow(
                        title = "Tự động sang trang kế tiếp",
                        subtitle = "Đọc liên tục hết trang này sang trang khác",
                        checked = settings.autoAdvancePage,
                        onCheckedChange = onAutoAdvanceChange,
                        testTag = "auto_advance_switch"
                    )

                    SettingSwitchRow(
                        title = "Tự động OCR cho PDF bản scan",
                        subtitle = "Tự nhận diện chữ khi trang không có lớp văn bản",
                        checked = settings.autoOcrWhenEmpty,
                        onCheckedChange = onAutoOcrChange,
                        testTag = "auto_ocr_switch"
                    )

                    SettingSwitchRow(
                        title = "Giữ màn hình sáng khi đang đọc",
                        subtitle = "Tránh tắt màn hình giữa chừng khi nghe sách",
                        checked = settings.keepScreenOn,
                        onCheckedChange = onKeepScreenOnChange,
                        testTag = "keep_screen_on_switch"
                    )
                }
            }

            // Visual Reader Theme Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Giao diện trang chữ", style = MaterialTheme.typography.titleMedium)

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReaderPaperStyle.entries.forEach { style ->
                            FilterChip(
                                selected = settings.readerPaperStyle == style,
                                onClick = { onPaperStyleChange(style) },
                                label = { Text(style.label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("paper_style_${style.name.lowercase()}")
                            )
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Cỡ chữ hiển thị", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${settings.readerFontSizeSp.toInt()} sp",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.readerFontSizeSp,
                            onValueChange = onFontSizeChange,
                            valueRange = 14f..28f,
                            modifier = Modifier.testTag("font_size_slider")
                        )
                    }
                }
            }

            // Samsung A26 Setup Guide Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Hướng dẫn trên Samsung Galaxy A26",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Text(
                        text = "Để giọng đọc Tiếng Việt tự nhiên và offline hoàn toàn:\n" +
                            "1. Vào Cài đặt > Quản lý chung > Văn bản thành giọng nói.\n" +
                            "2. Chọn Công cụ ưu tiên là Dịch vụ lời nói của Google.\n" +
                            "3. Bấm biểu tượng bánh răng > Cài đặt dữ liệu giọng nói > tải gói Tiếng Việt.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    OutlinedButton(
                        onClick = onOpenSystemTtsSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_system_tts_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Mở cài đặt Văn bản thành giọng nói")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
