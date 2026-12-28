package com.pulse.player.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import com.pulse.player.recognition.AudDKeyStore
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
import androidx.compose.ui.draw.clip
import com.pulse.player.ui.i18n.stringsFor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.player.recognition.LinkProblem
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
    isTikTok: Boolean,
    onSearch: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val str = remember(language) { recognitionStrings(language) }
    val capture = captureStrings(language)
    val browser = LocalUriHandler.current
    var showKey by remember(state) { mutableStateOf(state is Recognition.ConfirmLink) }
    var token by remember(state) { mutableStateOf("") }
    val context = LocalContext.current
    val keys = remember(context) { AudDKeyStore(context) }
    var saved by remember(state) { mutableStateOf(keys.hasToken()) }
    var rememberKey by remember(state) { mutableStateOf(false) }
    var saveFailed by remember(state) { mutableStateOf(false) }
    fun submit(action: (String?) -> Unit) {
        val input = token.trim().takeIf { it.isNotEmpty() }
        if (rememberKey && input != null && !keys.save(input)) {
            saveFailed = true
            return
        }
        action(input)
    }

    @Composable
    fun KeyOptions() {
        TextButton(onClick = { browser.openUri("https://dashboard.audd.io/") }) {
            Text("dashboard.audd.io")
        }
        TokenField(token) { token = it }
        if (token.isNotBlank()) {
            Choice(capture.save, rememberKey) { rememberKey = it; saveFailed = false }
        }
        if (saveFailed) Text(capture.saveError)
        if (saved) TextButton(onClick = {
            keys.forget()
            saved = false
            token = ""
            rememberKey = false
        }) { Text(capture.forget) }
    }

    val canCancel = state == Recognition.Listening || state == Recognition.Working || state == Recognition.Confirm ||
        state is Recognition.ConfirmLink
    val heading = when (state) {
        is Recognition.Match -> if (state.tentative) str.possible else str.found
        is Recognition.ConfirmLink, is Recognition.LinkFailure -> str.linkTitle
        Recognition.Working -> "Pulse"
        Recognition.Listening, Recognition.CaptureFailed, Recognition.Silent,
        Recognition.NoMatch, Recognition.Conflict -> if (isTikTok) str.linkTitle else str.identify
        Recognition.TokenError, Recognition.Quota, Recognition.AccessDenied, Recognition.KeyRequired -> "AudD"
        else -> str.identify
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xff161522),
        shape = RoundedCornerShape(30.dp),
        icon = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (isTikTok) Text("TIKTOK   /   PULSE", color = PulseCyan, fontSize = 11.sp,
                    letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.size(if (state is Recognition.Match) 144.dp else 64.dp)
                    .background(Brush.linearGradient(listOf(Color(0xff6844df), Color(0xffcf398d))),
                        RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                    Icon(when (state) {
                        is Recognition.Match -> Icons.Rounded.MusicNote
                        is Recognition.LinkFailure -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.GraphicEq
                    }, null, Modifier.fillMaxSize(0.58f), tint = Color.White)
                    if (state is Recognition.Match && state.cover != null) {
                        coil.compose.AsyncImage(
                            model = state.cover, contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp))
                        )
                    }
                }
            }
        },
        title = { Text(if (state == Recognition.Working) str.working else heading, fontSize = 19.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (state) {
                    Recognition.Confirm -> Text(str.privacy)
                    is Recognition.ConfirmLink -> {
                        Text(str.linkPrivacy)

                        TextButton(onClick = { showKey = !showKey }) {
                            Text("AudD API token" + if (saved) " ✓" else "")
                        }
                        if (showKey) KeyOptions()
                    }
                    Recognition.Listening -> {
                        Text(capture.listening)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Recognition.CaptureFailed, Recognition.Silent -> {
                        Text(if (state == Recognition.Silent) capture.silent else capture.failed)
                        Text(str.privacy, color = PulseTextSecondary)

                    }
                    is Recognition.LinkFailure -> {
                        Text(when (state.problem) {
                            LinkProblem.PAGE -> str.linkError
                            LinkProblem.HTTP -> "${str.httpError} (HTTP ${state.status})"
                            LinkProblem.DOWNLOAD -> str.transferError
                            LinkProblem.LARGE -> str.largeVideo
                            LinkProblem.AUDIO -> str.audioError
                            LinkProblem.NO_MATCH -> str.noMatch
                        })
                        if (state.problem in listOf(LinkProblem.PAGE, LinkProblem.HTTP, LinkProblem.DOWNLOAD)) {
                            TextButton(onClick = { onIdentify(null) }) { Text(str.retry) }
                        }

                    }
                    Recognition.Working -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = PulseCyan)
                    }
                    is Recognition.Match -> {
                        Text(state.title, Modifier.fillMaxWidth(), fontSize = 25.sp, lineHeight = 30.sp,
                            textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Color.White)
                        if (state.artist.isNotBlank()) Text(state.artist, Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center, color = PulseCyan, fontSize = 17.sp)
                    }
                    Recognition.Conflict -> Text(capture.conflict)
                    Recognition.NoMatch -> Text(str.noMatch)
                    Recognition.InvalidFile -> Text(str.invalidFile)
                    Recognition.Unavailable -> Text(str.unavailable)
                    Recognition.TokenError, Recognition.Quota, Recognition.AccessDenied, Recognition.KeyRequired -> {
                        Text(when (state) {
                            Recognition.KeyRequired -> str.keyRequired
                            Recognition.Quota -> capture.quota
                            Recognition.AccessDenied -> capture.denied
                            else -> str.tokenError
                        })
                        KeyOptions()
                        if (state == Recognition.KeyRequired) {
                            Text(str.privacy, color = PulseTextSecondary)

                        }
                    }
                }
                if (isTikTok && (state is Recognition.Match || state is Recognition.LinkFailure)) {
                    TextButton(onClick = { showKey = !showKey }) { Text("AudD API token") }
                    if (showKey) {
                        KeyOptions()
                        Button(enabled = token.isNotBlank(), onClick = { submit(onIdentify) }) { Text(str.retry) }
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is Recognition.ConfirmLink -> Button(onClick = { submit(onIdentify) }) { Text(capture.fromVideo) }
                Recognition.Confirm -> TextButton(onClick = { onIdentify(null) }) { Text(str.recognize) }
                Recognition.Unavailable -> TextButton(onClick = { onIdentify(null) }) { Text(str.retry) }
                Recognition.TokenError, Recognition.Quota, Recognition.AccessDenied, Recognition.KeyRequired ->
                    TextButton(enabled = token.isNotBlank(), onClick = {
                        submit { key ->
                            onIdentify(key)
                        }
                    }) { Text(str.retry) }
                is Recognition.Match -> Button(onClick = {
                    val song = listOf(state.artist, state.title).filter { it.isNotBlank() }.joinToString(" — ")
                    onSearch(song)
                }) { Text(stringsFor(language).searchBtn) }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (canCancel) str.cancel else str.close) }
        }
    )
}

@Composable
private fun Choice(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, fontSize = 14.sp)
    }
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
