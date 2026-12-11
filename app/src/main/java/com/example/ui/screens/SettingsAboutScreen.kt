package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.dsp.ExportFormat
import com.example.core.media.StorageHelper
import com.example.data.AppLanguage
import com.example.data.ThemeMode
import com.example.data.UserPreferences
import com.example.ui.components.SilentCutBrandLogo
import com.example.ui.theme.DeepBrown
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SilentCutThemeTokens
import com.example.ui.theme.SunsetOrange
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    cacheSizeBytes: Long,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onUpdateDefaults: (Float, Float, Int, ExportFormat) -> Unit,
    onClearCache: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.primaryText
                )
            }

            // Appearance (Light / Dark / System)
            item {
                SettingsCard(title = stringResource(R.string.settings_appearance)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemeMode.LIGHT to R.string.theme_light,
                            ThemeMode.DARK to R.string.theme_dark,
                            ThemeMode.SYSTEM to R.string.theme_system
                        ).forEach { (mode, res) ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(stringResource(res)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SunsetOrange,
                                    selectedLabelColor = DeepBrown
                                ),
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Language (Arabic / English / System)
            item {
                SettingsCard(title = stringResource(R.string.settings_language)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            AppLanguage.SYSTEM to R.string.lang_system,
                            AppLanguage.EN to R.string.lang_en,
                            AppLanguage.AR to R.string.lang_ar
                        ).forEach { (lang, res) ->
                            FilterChip(
                                selected = prefs.appLanguage == lang,
                                onClick = { onSetLanguage(lang) },
                                label = { Text(stringResource(res)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SunsetOrange,
                                    selectedLabelColor = DeepBrown
                                ),
                                modifier = Modifier.testTag("lang_${lang.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Default Processing Settings
            item {
                SettingsCard(title = stringResource(R.string.settings_defaults)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.silence_threshold), style = MaterialTheme.typography.bodyMedium, color = palette.primaryText)
                            Text(
                                "${prefs.defaultThresholdDb.roundToInt()} dB",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                color = SunsetOrange
                            )
                        }
                        Slider(
                            value = prefs.defaultThresholdDb,
                            onValueChange = { v ->
                                onUpdateDefaults(v.roundToInt().toFloat(), prefs.defaultMinSilenceSec, prefs.defaultPaddingMs, prefs.defaultExportFormat)
                            },
                            valueRange = -60f..-10f,
                            colors = SliderDefaults.colors(thumbColor = SunsetOrange, activeTrackColor = SunsetOrange)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.min_silence_duration), style = MaterialTheme.typography.bodyMedium, color = palette.primaryText)
                            Text(
                                String.format(Locale.US, "%.1f s", prefs.defaultMinSilenceSec),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                color = SunsetOrange
                            )
                        }
                        Slider(
                            value = prefs.defaultMinSilenceSec,
                            onValueChange = { v ->
                                val s = (v * 10f).roundToInt() / 10f
                                onUpdateDefaults(prefs.defaultThresholdDb, s, prefs.defaultPaddingMs, prefs.defaultExportFormat)
                            },
                            valueRange = 0.2f..2.0f,
                            colors = SliderDefaults.colors(thumbColor = SunsetOrange, activeTrackColor = SunsetOrange)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.audio_padding), style = MaterialTheme.typography.bodyMedium, color = palette.primaryText)
                            Text(
                                "${prefs.defaultPaddingMs} ms",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                color = SunsetOrange
                            )
                        }
                        Slider(
                            value = prefs.defaultPaddingMs.toFloat(),
                            onValueChange = { v ->
                                val ms = ((v / 10f).roundToInt() * 10).coerceIn(0, 500)
                                onUpdateDefaults(prefs.defaultThresholdDb, prefs.defaultMinSilenceSec, ms, prefs.defaultExportFormat)
                            },
                            valueRange = 0f..500f,
                            colors = SliderDefaults.colors(thumbColor = SunsetOrange, activeTrackColor = SunsetOrange)
                        )

                        HorizontalDivider(color = palette.divider)
                        Text(
                            text = stringResource(R.string.export_format),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.primaryText
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = prefs.defaultExportFormat == ExportFormat.WAV,
                                onClick = {
                                    onUpdateDefaults(prefs.defaultThresholdDb, prefs.defaultMinSilenceSec, prefs.defaultPaddingMs, ExportFormat.WAV)
                                },
                                label = { Text(stringResource(R.string.format_wav)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SunsetOrange,
                                    selectedLabelColor = DeepBrown
                                )
                            )
                            FilterChip(
                                selected = prefs.defaultExportFormat == ExportFormat.M4A,
                                onClick = {
                                    onUpdateDefaults(prefs.defaultThresholdDb, prefs.defaultMinSilenceSec, prefs.defaultPaddingMs, ExportFormat.M4A)
                                },
                                label = { Text(stringResource(R.string.format_m4a)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SunsetOrange,
                                    selectedLabelColor = DeepBrown
                                )
                            )
                        }
                    }
                }
            }

            // Storage & Cache Management
            item {
                SettingsCard(title = stringResource(R.string.settings_storage)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.cache_size_fmt, StorageHelper.formatBytes(cacheSizeBytes)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.primaryText
                        )
                        OutlinedButton(
                            onClick = onClearCache,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("settings_clear_cache_button")
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.clear_cache))
                        }
                    }
                }
            }

            // About Silent Cut & Copyright Notice (Mandatory Ownership Credits)
            item {
                SettingsCard(title = stringResource(R.string.settings_about)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SilentCutBrandLogo(size = 48.dp, cornerRadius = 14.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.app_brand_caps),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = palette.primaryText
                                )
                                Text(
                                    text = stringResource(R.string.about_version_fmt, "1.0"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.mutedText
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.about_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedText
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.peachTint,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = SunsetOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.privacy_guarantee),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.primaryText
                                )
                            }
                        }

                        HorizontalDivider(color = palette.divider)

                        Text(
                            text = stringResource(R.string.copyright_owner_ar),
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.primaryText
                        )
                        Text(
                            text = stringResource(R.string.copyright_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.primaryText
            )
            content()
        }
    }
}
