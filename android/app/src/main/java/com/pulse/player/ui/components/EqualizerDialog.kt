package com.pulse.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pulse.player.player.EqualizerMath
import com.pulse.player.player.EqualizerPreset
import com.pulse.player.player.EqualizerState
import com.pulse.player.player.EqualizerStatus
import com.pulse.player.player.PulseEqualizer
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.LocalLanguage
import com.pulse.player.ui.theme.PulseBackground
import com.pulse.player.ui.theme.PulseTextPrimary
import com.pulse.player.ui.theme.PulseTextSecondary

@Composable
fun EqualizerButton(
    state: EqualizerState,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalLanguage.current
    val isActive = state.enabled && state.isSupported
    val bgColor = if (isActive) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f)
    val borderColor = if (isActive) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.22f)
    val iconColor = if (isActive) Color.White else Color.White.copy(alpha = 0.9f)
    val description = "${CopyText.Equalizer.text(lang)}: ${state.statusLabel(lang)}"

    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .semantics { contentDescription = description }
    ) {
        Icon(
            imageVector = Icons.Rounded.Equalizer,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(22.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerDialog(
    state: EqualizerState,
    accent: Color,
    onDismiss: () -> Unit
) {
    val lang = LocalLanguage.current
    val statusText = state.statusLabel(lang)
    val statusColor = when (state.status) {
        EqualizerStatus.ACTIVE -> accent
        EqualizerStatus.UNSUPPORTED, EqualizerStatus.ERROR -> Color(0xFFFF8A80)
        EqualizerStatus.WAITING_SESSION -> Color(0xFFFFD180)
        EqualizerStatus.OFF -> PulseTextSecondary
    }
    val minDb = EqualizerMath.mbToDb(state.minLevelMb)
    val maxDb = EqualizerMath.mbToDb(state.maxLevelMb)
    val rangeValid = maxDb > minDb
    val controlsEnabled = state.isSupported

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = PulseBackground.copy(alpha = 0.98f),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = CopyText.Equalizer.text(lang),
                            color = PulseTextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = statusText,
                            color = statusColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = { PulseEqualizer.setEnabled(it) },
                        enabled = state.isSupported,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accent,
                            uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                            uncheckedTrackColor = Color.White.copy(alpha = 0.2f),
                            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier.semantics {
                            contentDescription = CopyText.EqualizerEnable.text(lang)
                            stateDescription = statusText
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = CopyText.EqualizerPresets.text(lang),
                    color = PulseTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EqualizerPreset.entries.forEach { preset ->
                        val selected = state.preset == preset
                        FilterChip(
                            selected = selected,
                            enabled = controlsEnabled,
                            onClick = { PulseEqualizer.selectPreset(preset) },
                            label = {
                                Text(
                                    text = preset.label(lang),
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.28f),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White.copy(alpha = 0.08f),
                                labelColor = PulseTextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = controlsEnabled,
                                selected = selected,
                                borderColor = Color.White.copy(alpha = 0.16f),
                                selectedBorderColor = accent.copy(alpha = 0.7f)
                            )
                        )
                    }
                }

                if (state.bands.isNotEmpty() && rangeValid) {
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = CopyText.EqualizerBands.text(lang),
                        color = PulseTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    state.bands.forEach { band ->
                        val freqLabel = band.formatFrequency()
                        val dbLabel = band.formatLevelDb()
                        val sliderDb = EqualizerMath.mbToDb(band.levelMb).coerceIn(minDb, maxDb)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = freqLabel,
                                color = PulseTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier.width(56.dp)
                            )
                            Slider(
                                value = sliderDb,
                                onValueChange = { newDb ->
                                    PulseEqualizer.setBandLevelDb(band.index, newDb)
                                },
                                valueRange = minDb..maxDb,
                                enabled = controlsEnabled,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                                    disabledThumbColor = Color.White.copy(alpha = 0.4f),
                                    disabledActiveTrackColor = accent.copy(alpha = 0.3f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics {
                                        contentDescription = freqLabel
                                        stateDescription = dbLabel
                                    }
                            )
                            Text(
                                text = dbLabel,
                                color = if (band.levelMb != 0) accent else PulseTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier.width(62.dp)
                            )
                        }
                    }
                } else if (!state.isSupported) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = CopyText.EqStatusUnsupported.text(lang),
                        color = PulseTextSecondary,
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { PulseEqualizer.resetFlat() },
                        enabled = controlsEnabled && (state.preset != EqualizerPreset.FLAT || !state.isFlat)
                    ) {
                        Text(
                            text = CopyText.ResetTiming.text(lang),
                            color = if (controlsEnabled && (state.preset != EqualizerPreset.FLAT || !state.isFlat)) {
                                PulseTextPrimary
                            } else {
                                PulseTextSecondary.copy(alpha = 0.5f)
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = PulseBackground
                        ),
                        shape = CircleShape
                    ) {
                        Text(
                            text = CopyText.Done.text(lang),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun EqualizerPreset.label(lang: AppLanguage): String = when (this) {
    EqualizerPreset.FLAT -> CopyText.EqPresetFlat.text(lang)
    EqualizerPreset.BASS_BOOST -> CopyText.EqPresetBassBoost.text(lang)
    EqualizerPreset.VOCAL -> CopyText.EqPresetVocal.text(lang)
    EqualizerPreset.ELECTRONIC -> CopyText.EqPresetElectronic.text(lang)
    EqualizerPreset.CUSTOM -> CopyText.EqPresetCustom.text(lang)
}

private fun EqualizerState.statusLabel(lang: AppLanguage): String = when (status) {
    EqualizerStatus.OFF -> CopyText.EqStatusOff.text(lang)
    EqualizerStatus.ACTIVE -> CopyText.EqStatusActive.text(lang)
    EqualizerStatus.WAITING_SESSION -> CopyText.EqStatusWaitingSession.text(lang)
    EqualizerStatus.UNSUPPORTED -> CopyText.EqStatusUnsupported.text(lang)
    EqualizerStatus.ERROR -> CopyText.EqStatusError.text(lang)
}
