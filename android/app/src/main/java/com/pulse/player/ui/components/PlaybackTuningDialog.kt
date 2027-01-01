package com.pulse.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pulse.player.player.PlaybackTuningMath
import com.pulse.player.player.PlaybackTuningState
import com.pulse.player.player.PulsePlaybackTuning
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.LocalLanguage
import com.pulse.player.ui.theme.PulseBackground
import com.pulse.player.ui.theme.PulseTextPrimary
import com.pulse.player.ui.theme.PulseTextSecondary
import kotlin.math.roundToInt

@Composable
fun PlaybackTuningChip(
    tuning: PlaybackTuningState,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalLanguage.current
    val unit = CopyText.SemitonesShort.text(lang)
    val speedLabel = tuning.formatSpeed()
    val pitchLabel = tuning.formatPitch(unit)
    val hasPitch = tuning.pitchSemitones != 0
    val chipText = if (hasPitch) {
        "$speedLabel · $pitchLabel"
    } else {
        speedLabel
    }
    val isActive = !tuning.isDefault
    val bgColor = if (isActive) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f)
    val borderColor = if (isActive) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.22f)
    val contentColor = if (isActive) Color.White else Color.White.copy(alpha = 0.92f)
    val description = "${CopyText.SpeedAndPitch.text(lang)}: $speedLabel, $pitchLabel"
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = modifier) {
        val useTwoLines = hasPitch && maxWidth < (136.dp * fontScale.coerceAtLeast(1f))
        Row(
            modifier = Modifier
                .widthIn(min = 48.dp)
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(1.dp, borderColor, CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = description }
                .padding(
                    horizontal = if (useTwoLines) 10.dp else 12.dp,
                    vertical = if (useTwoLines) 6.dp else 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (useTwoLines) 4.dp else 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(if (useTwoLines) 14.dp else 16.dp)
            )
            if (useTwoLines) {
                Column(
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = speedLabel,
                        color = contentColor,
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pitchLabel,
                        color = contentColor.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = chipText,
                    color = contentColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PlaybackTuningDialog(
    tuning: PlaybackTuningState,
    accent: Color,
    onDismiss: () -> Unit
) {
    val lang = LocalLanguage.current
    val unit = CopyText.SemitonesShort.text(lang)
    val speedSteps = ((PlaybackTuningMath.MAX_SPEED - PlaybackTuningMath.MIN_SPEED) /
        PlaybackTuningMath.SPEED_STEP).roundToInt() - 1
    val pitchSteps = (PlaybackTuningMath.MAX_PITCH_SEMITONES - PlaybackTuningMath.MIN_PITCH_SEMITONES) - 1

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
                Text(
                    text = CopyText.SpeedAndPitch.text(lang),
                    color = PulseTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Speed control
                val speedTitle = CopyText.PlaybackSpeed.text(lang)
                val speedValue = tuning.formatSpeed()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = speedTitle,
                        color = PulseTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = speedValue,
                        color = accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { PulsePlaybackTuning.stepSpeed(-1) },
                        enabled = tuning.speed > PlaybackTuningMath.MIN_SPEED,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "${CopyText.Decrease.text(lang)} $speedTitle",
                            tint = if (tuning.speed > PlaybackTuningMath.MIN_SPEED) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }

                    Slider(
                        value = tuning.speed,
                        onValueChange = { PulsePlaybackTuning.setSpeed(it) },
                        valueRange = PlaybackTuningMath.MIN_SPEED..PlaybackTuningMath.MAX_SPEED,
                        steps = speedSteps,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .semantics {
                                contentDescription = speedTitle
                                stateDescription = speedValue
                            }
                    )

                    IconButton(
                        onClick = { PulsePlaybackTuning.stepSpeed(1) },
                        enabled = tuning.speed < PlaybackTuningMath.MAX_SPEED,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "${CopyText.Increase.text(lang)} $speedTitle",
                            tint = if (tuning.speed < PlaybackTuningMath.MAX_SPEED) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Pitch control
                val pitchTitle = CopyText.PlaybackPitch.text(lang)
                val pitchValue = tuning.formatPitch(unit)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pitchTitle,
                        color = PulseTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = pitchValue,
                        color = accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { PulsePlaybackTuning.stepPitch(-1) },
                        enabled = tuning.pitchSemitones > PlaybackTuningMath.MIN_PITCH_SEMITONES,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "${CopyText.Decrease.text(lang)} $pitchTitle",
                            tint = if (tuning.pitchSemitones > PlaybackTuningMath.MIN_PITCH_SEMITONES) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }

                    Slider(
                        value = tuning.pitchSemitones.toFloat(),
                        onValueChange = {
                            PulsePlaybackTuning.setPitch(PlaybackTuningMath.normalizePitchFromFloat(it))
                        },
                        valueRange = PlaybackTuningMath.MIN_PITCH_SEMITONES.toFloat()..PlaybackTuningMath.MAX_PITCH_SEMITONES.toFloat(),
                        steps = pitchSteps,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .semantics {
                                contentDescription = pitchTitle
                                stateDescription = pitchValue
                            }
                    )

                    IconButton(
                        onClick = { PulsePlaybackTuning.stepPitch(1) },
                        enabled = tuning.pitchSemitones < PlaybackTuningMath.MAX_PITCH_SEMITONES,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "${CopyText.Increase.text(lang)} $pitchTitle",
                            tint = if (tuning.pitchSemitones < PlaybackTuningMath.MAX_PITCH_SEMITONES) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { PulsePlaybackTuning.reset() },
                        enabled = !tuning.isDefault
                    ) {
                        Text(
                            text = CopyText.ResetTiming.text(lang),
                            color = if (!tuning.isDefault) PulseTextPrimary else PulseTextSecondary.copy(alpha = 0.5f)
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
