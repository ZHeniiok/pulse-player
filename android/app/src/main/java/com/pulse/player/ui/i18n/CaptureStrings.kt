package com.pulse.player.ui.i18n

internal data class CaptureStrings(
    val listen: String, val privacy: String, val listening: String,
    val silent: String, val failed: String, val byLink: String
)

internal fun captureStrings(language: AppLanguage) = when (language) {
    AppLanguage.RU -> CaptureStrings(
        "Слушать TikTok",
        "Разреши запись аудио и выбери TikTok в системном окне. Включи ролик. Pulse отправит в AudD до 12 секунд звука только из TikTok. Экран и микрофон не записываются.",
        "Включи ролик в TikTok. Результат появится в уведомлении и в Pulse.",
        "Звук TikTok не получен. Возможно, ролик был на паузе или приложение запретило захват. Попробуй выбрать сохранённое видео.",
        "Не удалось начать или продолжить захват. Проверь разрешения на запись аудио и показ TikTok.",
        "По ссылке"
    )
    AppLanguage.EN -> CaptureStrings(
        "Listen to TikTok",
        "Allow audio recording and select TikTok in the system prompt. Play the video. Pulse sends up to 12 seconds of TikTok audio to AudD. No screen or microphone recording.",
        "Play the video in TikTok. Check the notification or return to Pulse for the result.",
        "No TikTok audio received. Playback may be paused or capture blocked. Try a saved video.",
        "Capture stopped or unavailable. Check audio and TikTok sharing permissions.",
        "Use link"
    )
    AppLanguage.ES -> CaptureStrings(
        "Escuchar TikTok",
        "Permite grabar audio, elige TikTok y reproduce el vídeo. Pulse envía hasta 12 segundos de sonido de TikTok a AudD. No graba la pantalla ni el micrófono.",
        "Reproduce el vídeo en TikTok. Consulta la notificación o vuelve a Pulse.",
        "No se recibió sonido. TikTok puede bloquear la captura. Prueba un vídeo guardado.",
        "Captura interrumpida o no disponible. Revisa los permisos de audio y pantalla.",
        "Usar enlace"
    )
    AppLanguage.DE -> CaptureStrings(
        "TikTok hören",
        "Erlaube Audioaufnahmen, wähle TikTok und spiele das Video ab. Pulse sendet bis zu 12 Sekunden TikTok-Ton an AudD. Bildschirm und Mikrofon werden nicht aufgenommen.",
        "Spiele das Video in TikTok ab. Das Ergebnis erscheint in der Benachrichtigung und in Pulse.",
        "Kein TikTok-Ton empfangen. Die Aufnahme ist eventuell gesperrt. Versuche eine gespeicherte Datei.",
        "Aufnahme beendet oder nicht möglich. Prüfe die Audio- und Freigaberechte.",
        "Link nutzen"
    )
    AppLanguage.FR -> CaptureStrings(
        "Écouter TikTok",
        "Autorise l’enregistrement audio, choisis TikTok et lance la vidéo. Pulse envoie jusqu’à 12 secondes de son TikTok à AudD. Ni écran ni micro ne sont enregistrés.",
        "Lance la vidéo sur TikTok. Consulte la notification ou reviens dans Pulse.",
        "Aucun son reçu. TikTok peut bloquer la capture. Essaie une vidéo enregistrée.",
        "Capture arrêtée ou indisponible. Vérifie les autorisations audio et de partage.",
        "Utiliser le lien"
    )
}
