package com.pulse.player.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.player.recognition.Recognition
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.recognitionStrings
import com.pulse.player.ui.theme.PulseCyan
import com.pulse.player.ui.theme.PulseTextSecondary

@Composable
fun IdentifyButton(language: AppLanguage, onClick: () -> Unit) {
    val str = remember(language) { recognitionStrings(language) }
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = PulseCyan)
        Spacer(Modifier.width(8.dp))
        Text(str.identify, color = PulseCyan)
    }
    Text(str.formats + " " + str.privacy, color = PulseTextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
}

@Composable
fun RecognitionDialog(
    state: Recognition,
    language: AppLanguage,
    onIdentify: (String?) -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val str = remember(language) { recognitionStrings(language) }
    val clipboard = LocalClipboardManager.current
    var token by remember(state) { mutableStateOf("") }
    val canCancel = state == Recognition.Working || state == Recognition.Confirm ||
        state is Recognition.ConfirmLink
    val heading = when (state) {
        is Recognition.Match -> when (state.source) {
            Recognition.Source.AUDIO -> str.found
            Recognition.Source.TIKTOK -> str.trackCredit
            Recognition.Source.CAPTION -> str.linkTitle
        }
        is Recognition.ConfirmLink, is Recognition.LinkFailure -> str.linkTitle
        Recognition.Working -> "Pulse"
        Recognition.TokenError -> "AudD"
        else -> str.identify
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = PulseCyan) },
        title = { Text(heading) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (state) {
                    Recognition.Confirm -> Text(str.privacy)
                    is Recognition.ConfirmLink -> {
                        Text(str.linkPrivacy)
                        Text(state.url, color = PulseCyan, fontSize = 13.sp)
                    }
                    is Recognition.LinkFailure -> {
                        Text(if (state.noMatch) str.noMatch else str.linkError)
                        Text(str.fileFallback, color = PulseTextSecondary)
                    }
                    Recognition.Working -> {
                        Text(str.working)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    is Recognition.Match -> {
                        if (state.source == Recognition.Source.CAPTION) {
                            Text(str.captionCredit, color = PulseTextSecondary, fontSize = 13.sp)
                        }
                        Text(state.title, fontSize = 21.sp, lineHeight = 26.sp)
                        if (state.artist.isNotBlank()) Text(state.artist, color = PulseCyan)
                    }
                    Recognition.NoMatch -> Text(str.noMatch)
                    Recognition.InvalidFile -> Text(str.invalidFile)
                    Recognition.Unavailable -> Text(str.unavailable)
                    Recognition.TokenError -> {
                        Text(str.tokenError)
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it },
                            singleLine = true,
                            label = { Text("AudD API token") },
                            visualTransformation = PasswordVisualTransformation()
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                Recognition.Confirm, is Recognition.ConfirmLink ->
                    TextButton(onClick = { onIdentify(null) }) { Text(str.recognize) }
                is Recognition.LinkFailure -> TextButton(onClick = {
                    onDismiss()
                    onPickFile()
                }) { Text(str.identify) }
                Recognition.Unavailable -> TextButton(onClick = { onIdentify(null) }) { Text(str.retry) }
                Recognition.TokenError -> TextButton(onClick = { onIdentify(token) }) { Text(str.retry) }
                is Recognition.Match -> TextButton(onClick = {
                    val song = listOf(state.artist, state.title).filter { it.isNotBlank() }.joinToString(" — ")
                    clipboard.setText(AnnotatedString(song))
                    onDismiss()
                }) { Text(str.copy) }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (canCancel) str.cancel else str.close) }
        }
    )
}
