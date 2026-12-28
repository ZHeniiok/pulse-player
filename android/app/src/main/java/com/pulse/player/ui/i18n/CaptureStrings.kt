package com.pulse.player.ui.i18n

internal data class CaptureStrings(
    val listen: String, val privacy: String, val listening: String,
    val silent: String, val failed: String, val fromVideo: String, val conflict: String,
    val doubleCheck: String, val quota: String, val denied: String, val save: String,
    val forget: String, val saveError: String
)

internal fun captureStrings(language: AppLanguage) = when (language) {
    AppLanguage.RU -> CaptureStrings(
        "Слушать TikTok",
        "Выбери TikTok в системном окне и не листай 12 секунд. В AudD уйдёт до 12 секунд звука TikTok без микрофона и экрана. При отказе в доступе звук хранится в памяти до 3 минут для повтора.",
        "Включи ролик в TikTok. Результат появится в уведомлении и в Pulse.",
        "Слишком мало звука из TikTok. Возможно, ролик был на паузе или приложение запретило захват. Попробуй выбрать сохранённое видео.",
        "Не удалось начать или продолжить захват. Проверь разрешения на запись аудио и показ TikTok.",
        "Взять звук из видео",
        "В двух фрагментах нашлись разные песни. Попробуй ещё раз с момента, где слышна одна песня.",
        "Проверить две части (до 2 запросов)",
        "Лимит AudD исчерпан. Введи личный ключ или попробуй позже.",
        "AudD отклонил запрос. Проверь доступ в личном кабинете.",
        "Запомнить ключ на этом телефоне",
        "Удалить сохранённый ключ",
        "Не удалось сохранить ключ."
    )
    AppLanguage.EN -> CaptureStrings(
        "Listen to TikTok",
        "Select TikTok and stay on the same clip for 12 seconds. Up to 12 seconds of TikTok audio go to AudD. No screen or mic. If access is denied, audio stays in memory for up to 3 minutes for a retry.",
        "Play the video in TikTok. Check the notification or return to Pulse for the result.",
        "Too little audio from TikTok. Playback may be paused or capture blocked. Try a saved video.",
        "Capture stopped or unavailable. Check audio and TikTok sharing permissions.",
        "Use video audio",
        "The two clips matched different songs. Try a part where only one song plays.",
        "Check two parts (up to 2 requests)",
        "AudD limit reached. Enter your own key or try later.",
        "AudD denied access. Check your dashboard.",
        "Remember key on this phone",
        "Forget saved key",
        "Could not save key."
    )
    AppLanguage.ES -> CaptureStrings(
        "Escuchar TikTok",
        "Selecciona TikTok y reproduce el vídeo 12 segundos. AudD recibe hasta 12 segundos de audio sin pantalla ni micrófono. Si falla el acceso, se mantiene en memoria hasta 3 minutos.",
        "Reproduce el vídeo en TikTok. Consulta la notificación o vuelve a Pulse.",
        "No se recibió sonido. TikTok puede bloquear la captura. Prueba un vídeo guardado.",
        "Captura interrumpida o no disponible. Revisa los permisos de audio y pantalla.",
        "Usar audio del vídeo",
        "Los fragmentos dieron canciones distintas. Prueba una parte con una sola canción.",
        "Verificar dos partes (hasta 2 solicitudes)",
        "Límite de AudD alcanzado. Usa tu clave o vuelve más tarde.",
        "AudD ha denegado el acceso. Revisa tu cuenta.",
        "Recordar la clave en este teléfono",
        "Eliminar clave guardada",
        "No se pudo guardar la clave."
    )
    AppLanguage.DE -> CaptureStrings(
        "TikTok hören",
        "Wähle TikTok und bleibe 12 Sekunden beim Video. Bis zu 12 Sekunden Ton gehen an AudD. Kein Bild oder Mikrofon. Bei abgelehntem Zugriff bleibt der Ton bis zu 3 Minuten im Arbeitsspeicher.",
        "Spiele das Video in TikTok ab. Das Ergebnis erscheint in der Benachrichtigung und in Pulse.",
        "Kein TikTok-Ton empfangen. Die Aufnahme ist eventuell gesperrt. Versuche eine gespeicherte Datei.",
        "Aufnahme beendet oder nicht möglich. Prüfe die Audio- und Freigaberechte.",
        "Videoton nutzen",
        "Die Ausschnitte ergaben verschiedene Titel. Versuche eine Stelle mit nur einem Lied.",
        "Zwei Teile prüfen (bis zu 2 Anfragen)",
        "AudD-Limit erreicht. Eigenen Schlüssel eingeben oder später versuchen.",
        "Zugriff von AudD abgelehnt. Prüfe dein Konto.",
        "Schlüssel auf diesem Gerät speichern",
        "Gespeicherten Schlüssel löschen",
        "Speichern fehlgeschlagen."
    )
    AppLanguage.FR -> CaptureStrings(
        "Écouter TikTok",
        "Choisis TikTok et reste sur la vidéo 12 secondes. AudD reçoit jusqu’à 12 secondes de son, sans écran ni micro. En cas de refus, le son reste en mémoire jusqu’à 3 minutes.",
        "Lance la vidéo sur TikTok. Consulte la notification ou reviens dans Pulse.",
        "Aucun son reçu. TikTok peut bloquer la capture. Essaie une vidéo enregistrée.",
        "Capture arrêtée ou indisponible. Vérifie les autorisations audio et de partage.",
        "Utiliser le son de la vidéo",
        "Les deux extraits donnent des titres différents. Essaie un passage avec un seul morceau.",
        "Vérifier deux extraits (jusqu’à 2 requêtes)",
        "Limite AudD atteinte. Saisis ta clé ou réessaie plus tard.",
        "Accès refusé par AudD. Vérifie ton compte.",
        "Mémoriser la clé sur ce téléphone",
        "Supprimer la clé enregistrée",
        "Impossible de mémoriser la clé."
    )
}
