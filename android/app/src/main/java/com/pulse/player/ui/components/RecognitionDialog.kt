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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.player.recognition.Recognition
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.recognitionStrings
import com.pulse.player.ui.i18n.captureStrings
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
    onListen: ((String?) -> Unit)?,
    liveResult: Boolean,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val str = remember(language) { recognitionStrings(language) }
    val capture = captureStrings(language)
    val clipboard = LocalClipboardManager.current
    val browser = LocalUriHandler.current
    var showKey by remember(state) { mutableStateOf(false) }
    var token by remember(state) { mutableStateOf("") }
    val canCancel = state == Recognition.Listening || state == Recognition.Working || state == Recognition.Confirm ||
        state is Recognition.ConfirmLink
    val heading = when (state) {
        is Recognition.Match -> if (state.tentative) str.possible else str.found
        is Recognition.ConfirmLink, is Recognition.LinkFailure -> str.linkTitle
        Recognition.Working -> "Pulse"
        Recognition.Listening, Recognition.CaptureFailed, Recognition.Silent,
        Recognition.NoMatch, Recognition.Conflict -> if (onListen != null) str.linkTitle else str.identify
        Recognition.TokenError, Recognition.KeyRequired -> "AudD"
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
                        if (onListen != null) Text(capture.privacy)
                        Text(state.url, color = PulseCyan, fontSize = 13.sp)
                        TextButton(onClick = { showKey = !showKey }) {
                            Text(if (onListen == null) "AudD API token" else capture.byLink + " · AudD")
                        }
                        if (showKey || onListen == null) Text(str.linkPrivacy)
                        if (showKey) {
                            TokenField(token) { token = it }
                            if (onListen != null) {
                                TextButton(onClick = { onIdentify(token) }) { Text(capture.byLink) }
                            }
                        }
                    }
                    Recognition.Listening -> {
                        Text(capture.listening)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Recognition.CaptureFailed, Recognition.Silent -> {
                        Text(if (state == Recognition.Silent) capture.silent else capture.failed)
                        Text(str.privacy, color = PulseTextSecondary)
                        TextButton(onClick = { onDismiss(); onPickFile() }) { Text(str.identify) }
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
                        Text(state.title, fontSize = 21.sp, lineHeight = 26.sp)
                        if (state.artist.isNotBlank()) Text(state.artist, color = PulseCyan)
                        if (onListen != null) {
                            TextButton(onClick = { onListen(null) }) { Text(capture.listen) }
                        }
                    }
                    Recognition.Conflict -> Text(capture.conflict)
                    Recognition.NoMatch -> Text(str.noMatch)
                    Recognition.InvalidFile -> Text(str.invalidFile)
                    Recognition.Unavailable -> Text(str.unavailable)
                    Recognition.TokenError, Recognition.KeyRequired -> {
                        Text(if (state == Recognition.KeyRequired) str.keyRequired else str.tokenError)
                        TextButton(onClick = { browser.openUri("https://dashboard.audd.io/") }) {
                            Text("dashboard.audd.io")
                        }
                        TokenField(token) { token = it }
                        if (state == Recognition.KeyRequired) {
                            Text(str.privacy, color = PulseTextSecondary)
                            TextButton(onClick = { onDismiss(); onPickFile() }) { Text(str.identify) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is Recognition.ConfirmLink -> TextButton(onClick = {
                    (onListen ?: onIdentify)(if (showKey) token else null)
                }) { Text(if (onListen == null) str.recognize else capture.listen) }
                Recognition.Confirm -> TextButton(onClick = { onIdentify(null) }) { Text(str.recognize) }
                Recognition.CaptureFailed, Recognition.Silent, Recognition.NoMatch, Recognition.Conflict -> {
                    if (onListen != null) TextButton(onClick = { onListen(null) }) { Text(capture.listen) }
                }
                is Recognition.LinkFailure -> TextButton(onClick = {
                    onDismiss()
                    onPickFile()
                }) { Text(str.identify) }
                Recognition.Unavailable -> TextButton(onClick = { (onListen ?: onIdentify)(null) }) { Text(str.retry) }
                Recognition.TokenError, Recognition.KeyRequired ->
                    TextButton(enabled = token.isNotBlank(), onClick = { (if (liveResult) onListen ?: onIdentify else onIdentify)(token) }) { Text(str.retry) }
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

@Composable
private fun TokenField(token: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = token,
        onValueChange = onChange,
        singleLine = true,
        label = { Text("AudD API token") },
        visualTransformation = PasswordVisualTransformation()
    )
}
