package com.pulse.player.ui.i18n

internal data class CaptureStrings(
    val listen: String, val privacy: String, val listening: String,
    val silent: String, val failed: String, val byLink: String, val conflict: String
)

internal fun captureStrings(language: AppLanguage) = when (language) {
    AppLanguage.RU -> CaptureStrings(
        "Слушать TikTok",
        "Разреши запись аудио и выбери TikTok в системном окне. Включи нужный момент и не листай 12 секунд. Pulse отправит в AudD до 12 секунд звука TikTok за один или два запроса. Экран и микрофон не записываются.",
        "Включи ролик в TikTok. Результат появится в уведомлении и в Pulse.",
        "Слишком мало звука из TikTok. Возможно, ролик был на паузе или приложение запретило захват. Попробуй выбрать сохранённое видео.",
        "Не удалось начать или продолжить захват. Проверь разрешения на запись аудио и показ TikTok.",
        "По ссылке",
        "В двух фрагментах нашлись разные песни. Попробуй ещё раз с момента, где слышна одна песня."
    )
    AppLanguage.EN -> CaptureStrings(
        "Listen to TikTok",
        "Allow audio recording and select TikTok in the system prompt. Play the part you want and stay on it for 12 seconds. Pulse sends up to 12 seconds of TikTok audio to AudD in one or two requests. No screen or microphone recording.",
        "Play the video in TikTok. Check the notification or return to Pulse for the result.",
        "Too little audio from TikTok. Playback may be paused or capture blocked. Try a saved video.",
        "Capture stopped or unavailable. Check audio and TikTok sharing permissions.",
        "Use link",
        "The two clips matched different songs. Try a part where only one song plays."
    )
    AppLanguage.ES -> CaptureStrings(
        "Escuchar TikTok",
        "Permite grabar audio, elige TikTok y reproduce el mismo vídeo durante 12 segundos. Pulse envía hasta 12 segundos de sonido de TikTok a AudD en una o dos solicitudes. No graba la pantalla ni el micrófono.",
        "Reproduce el vídeo en TikTok. Consulta la notificación o vuelve a Pulse.",
        "No se recibió sonido. TikTok puede bloquear la captura. Prueba un vídeo guardado.",
        "Captura interrumpida o no disponible. Revisa los permisos de audio y pantalla.",
        "Usar enlace",
        "Los fragmentos dieron canciones distintas. Prueba una parte con una sola canción."
    )
    AppLanguage.DE -> CaptureStrings(
        "TikTok hören",
        "Erlaube Audioaufnahmen, wähle TikTok und bleibe 12 Sekunden beim selben Video. Pulse sendet bis zu 12 Sekunden TikTok-Ton in ein oder zwei Anfragen an AudD. Bildschirm und Mikrofon werden nicht aufgenommen.",
        "Spiele das Video in TikTok ab. Das Ergebnis erscheint in der Benachrichtigung und in Pulse.",
        "Kein TikTok-Ton empfangen. Die Aufnahme ist eventuell gesperrt. Versuche eine gespeicherte Datei.",
        "Aufnahme beendet oder nicht möglich. Prüfe die Audio- und Freigaberechte.",
        "Link nutzen",
        "Die Ausschnitte ergaben verschiedene Titel. Versuche eine Stelle mit nur einem Lied."
    )
    AppLanguage.FR -> CaptureStrings(
        "Écouter TikTok",
        "Autorise l’enregistrement audio, choisis TikTok et reste sur la même vidéo pendant 12 secondes. Pulse envoie jusqu’à 12 secondes de son TikTok à AudD en une ou deux requêtes. Ni écran ni micro ne sont enregistrés.",
        "Lance la vidéo sur TikTok. Consulte la notification ou reviens dans Pulse.",
        "Aucun son reçu. TikTok peut bloquer la capture. Essaie une vidéo enregistrée.",
        "Capture arrêtée ou indisponible. Vérifie les autorisations audio et de partage.",
        "Utiliser le lien",
        "Les deux extraits donnent des titres différents. Essaie un passage avec un seul morceau."
    )
}
