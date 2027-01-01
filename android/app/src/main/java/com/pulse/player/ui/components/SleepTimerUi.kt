package com.pulse.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pulse.player.player.PulseSleepTimer
import com.pulse.player.player.SleepTimerController
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.LocalLanguage
import com.pulse.player.ui.theme.PulseAccent
import com.pulse.player.ui.theme.PulseSurfaceElevated
import com.pulse.player.ui.theme.PulseTextPrimary
import com.pulse.player.ui.theme.PulseTextSecondary
import kotlinx.coroutines.delay

/**
 * Observes [deadlineElapsedMs] and updates once per visible second transition while active.
 * Stops immediately when [deadlineElapsedMs] is null or the composable leaves composition.
 */
@Composable
fun rememberSleepTimerRemainingMs(deadlineElapsedMs: Long?): Long {
    var remaining by remember(deadlineElapsedMs) {
        mutableLongStateOf(PulseSleepTimer.remainingMs(deadlineElapsedMs))
    }

    LaunchedEffect(deadlineElapsedMs) {
        if (deadlineElapsedMs == null) {
            remaining = 0L
            return@LaunchedEffect
        }
        while (true) {
            val current = PulseSleepTimer.remainingMs(deadlineElapsedMs)
            remaining = current
            if (current <= 0L) {
                PulseSleepTimer.recheck()
                break
            }
            val delayToNextSecond = ((current - 1L) % 1000L) + 1L
            delay(delayToNextSecond)
        }
    }

    return remaining
}

@Composable
fun SleepTimerTopButton(
    deadlineElapsedMs: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val language = LocalLanguage.current
    val remainingMs = rememberSleepTimerRemainingMs(deadlineElapsedMs)
    val label = SleepTimerController.formatRemaining(remainingMs)
    val isActive = deadlineElapsedMs != null && label.isNotEmpty()
    val description = if (isActive) {
        "${CopyText.SleepTimerActive.text(language)}: $label"
    } else {
        CopyText.SleepTimer.text(language)
    }

    if (isActive) {
        Row(
            modifier = modifier
                .widthIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .background(PulseAccent.copy(alpha = 0.24f))
                .border(1.dp, PulseAccent.copy(alpha = 0.65f), RoundedCornerShape(50))
                .clickable(onClick = onClick)
                .semantics {
                    role = Role.Button
                    contentDescription = description
                }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bedtime,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    } else {
        IconButton(
            onClick = onClick,
            modifier = modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bedtime,
                contentDescription = description,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun SleepTimerStatusBadge(
    deadlineElapsedMs: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val language = LocalLanguage.current
    val remainingMs = rememberSleepTimerRemainingMs(deadlineElapsedMs)
    val label = SleepTimerController.formatRemaining(remainingMs)
    if (deadlineElapsedMs == null || label.isEmpty()) return

    val description = "${CopyText.SleepTimerActive.text(language)}: $label"

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(PulseAccent.copy(alpha = 0.18f))
            .border(1.dp, PulseAccent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Bedtime,
            contentDescription = null,
            tint = PulseAccent,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            color = PulseTextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerDialog(
    deadlineElapsedMs: Long?,
    onDismiss: () -> Unit
) {
    val language = LocalLanguage.current
    val remainingMs = rememberSleepTimerRemainingMs(deadlineElapsedMs)
    val activeLabel = SleepTimerController.formatRemaining(remainingMs)
    val isActive = deadlineElapsedMs != null && activeLabel.isNotEmpty()
    val minUnit = CopyText.SleepTimerMinutes.text(language)

    var customInput by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    val submitCustom = {
        val parsed = SleepTimerController.parseCustomMinutes(customInput)
        if (parsed != null) {
            PulseSleepTimer.startMinutes(parsed)
            onDismiss()
        } else {
            showError = true
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .clip(RoundedCornerShape(24.dp))
                .background(PulseSurfaceElevated)
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(PulseAccent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = PulseAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = CopyText.SleepTimer.text(language),
                        color = PulseTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isActive) {
                    Text(
                        text = activeLabel,
                        color = PulseAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SleepTimerController.PRESET_MINUTES.forEach { minutes ->
                    OutlinedButton(
                        onClick = {
                            PulseSleepTimer.startMinutes(minutes)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(50),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            PulseAccent.copy(alpha = 0.45f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = PulseTextPrimary,
                            containerColor = Color.White.copy(alpha = 0.04f)
                        )
                    ) {
                        Text(
                            text = "$minutes $minUnit",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { value ->
                        customInput = value.filter { it.isDigit() }.take(3)
                        showError = false
                    },
                    label = {
                        Text(
                            text = CopyText.SleepTimerCustom.text(language),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(CopyText.SleepTimerCustomError.text(language), fontSize = 11.sp) }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitCustom() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PulseAccent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                        focusedTextColor = PulseTextPrimary,
                        unfocusedTextColor = PulseTextPrimary,
                        focusedLabelColor = PulseAccent,
                        unfocusedLabelColor = PulseTextSecondary
                    ),
                    modifier = Modifier.weight(1f)
                )

                Button(
                    onClick = submitCustom,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PulseAccent,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .height(50.dp)
                ) {
                    Text(
                        text = CopyText.SleepTimerStart.text(language),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isActive) {
                    TextButton(
                        onClick = {
                            PulseSleepTimer.cancel()
                            onDismiss()
                        }
                    ) {
                        Text(
                            text = CopyText.SleepTimerCancel.text(language),
                            color = Color(0xFFF87171),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = CopyText.Close.text(language),
                        color = PulseTextSecondary
                    )
                }
            }
        }
    }
}
