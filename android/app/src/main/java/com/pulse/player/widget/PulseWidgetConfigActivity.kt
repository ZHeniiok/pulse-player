package com.pulse.player.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.playerLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PulseWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (!isValidTargetWidget(appWidgetId)) {
            finish()
            return
        }

        val initialConfig = WidgetPreferences.load(this, appWidgetId)
        val language = playerLanguage

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF8B5CF6),
                    background = Color(0xFF0A0A0F),
                    surface = Color(0xFF151520),
                    onPrimary = Color.White,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                WidgetConfigScreen(
                    language = language,
                    initialConfig = initialConfig,
                    onCancel = { finish() },
                    onSave = { config -> saveAndFinish(config) }
                )
            }
        }
    }

    private fun isValidTargetWidget(widgetId: Int): Boolean {
        if (!WidgetLogic.isValidWidgetId(widgetId)) return false
        val info = runCatching {
            AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)
        }.getOrNull() ?: return false
        return WidgetLogic.isMatchingProvider(
            actualProviderClass = info.provider?.className,
            expectedProviderClass = PulseWidgetProvider::class.java.name
        )
    }

    private fun saveAndFinish(config: WidgetConfig) {
        WidgetPreferences.save(this, appWidgetId, config)
        val resultIntent = Intent().apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        setResult(RESULT_OK, resultIntent)
        val appContext = applicationContext
        val targetId = appWidgetId
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                PulseWidgetUpdater.updateWidgetsFromSnapshot(appContext, intArrayOf(targetId))
            }
            finish()
        }
    }
}

@Composable
private fun WidgetConfigScreen(
    language: AppLanguage,
    initialConfig: WidgetConfig,
    onCancel: () -> Unit,
    onSave: (WidgetConfig) -> Unit
) {
    var selectedTheme by remember { mutableStateOf(initialConfig.theme) }
    var showCover by remember { mutableStateOf(initialConfig.showCover) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0F))
            .safeDrawingPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = CopyText.WidgetConfigTitle.text(language),
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = CopyText.WidgetThemeLabel.text(language),
                color = Color(0xCCFFFFFF),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WidgetTheme.entries.forEach { theme ->
                    val isSelected = selectedTheme == theme
                    val label = when (theme) {
                        WidgetTheme.DARK -> CopyText.WidgetThemeDark.text(language)
                        WidgetTheme.OLED -> CopyText.WidgetThemeOled.text(language)
                        WidgetTheme.VIOLET -> CopyText.WidgetThemeViolet.text(language)
                    }
                    val swatchColor = when (theme) {
                        WidgetTheme.DARK -> Color(0xFF171722)
                        WidgetTheme.OLED -> Color(0xFF000000)
                        WidgetTheme.VIOLET -> Color(0xFF251142)
                    }
                    Surface(
                        onClick = { selectedTheme = theme },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = swatchColor,
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) Color(0xFF8B5CF6) else Color(0x33FFFFFF)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 16.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF151520),
            border = BorderStroke(1.dp, Color(0x1FFFFFFF))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = CopyText.WidgetShowCover.text(language),
                    color = Color.White,
                    fontSize = 15.sp
                )
                Switch(
                    checked = showCover,
                    onCheckedChange = { showCover = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF8B5CF6)
                    )
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0x33FFFFFF))
            ) {
                Text(
                    text = CopyText.WidgetCancel.text(language),
                    color = Color.White
                )
            }
            Button(
                onClick = { onSave(WidgetConfig(theme = selectedTheme, showCover = showCover)) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
            ) {
                Text(
                    text = CopyText.WidgetSave.text(language),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
