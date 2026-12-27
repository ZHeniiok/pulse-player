package com.pulse.player.ui.i18n

internal data class RecognitionStrings(
    val identify: String,
    val formats: String,
    val privacy: String,
    val working: String,
    val found: String,
    val noMatch: String,
    val invalidFile: String,
    val tokenError: String,
    val unavailable: String,
    val copy: String,
    val retry: String,
    val cancel: String,
    val close: String
)

internal fun recognitionStrings(lang: AppLanguage) = when (lang) {
    AppLanguage.EN -> RecognitionStrings(
        "Identify a song from a file",
        "Choose audio or video.", "Pulse sends up to the first 12 seconds of audio to AudD.",
        "Identifying the song…", "Song found",
        "No match. Try a clip with clearer music and less speech.",
        "Cannot read the audio. Try an MP3, M4A or MP4 with sound.",
        "Limit reached or invalid key. Try again tomorrow or enter an AudD API token for this session.",
        "Cannot reach AudD. Check your connection and try again.",
        "Copy", "Retry", "Cancel", "Close"
    )
    AppLanguage.RU -> RecognitionStrings(
        "Узнать песню по файлу",
        "Выбери аудио или видео.", "Pulse отправит в AudD до 12 секунд звука с начала файла.",
        "Распознаём песню…", "Песня найдена",
        "Совпадений нет. Попробуй фрагмент, где музыку хорошо слышно и мало речи.",
        "Не удалось прочитать звук. Попробуй MP3, M4A или MP4 со звуком.",
        "Лимит исчерпан или ключ неверный. Попробуй завтра или введи ключ AudD на этот сеанс.",
        "Сервис AudD недоступен. Проверь интернет и попробуй ещё раз.",
        "Скопировать", "Повторить", "Отмена", "Закрыть"
    )
    AppLanguage.ES -> RecognitionStrings(
        "Identificar canción por archivo",
        "Elige audio o vídeo.", "Pulse envía hasta los primeros 12 segundos de audio a AudD.",
        "Identificando la canción…", "Canción encontrada",
        "Sin coincidencias. Prueba un fragmento con música clara y menos voces.",
        "No se pudo leer el audio. Prueba un MP3, M4A o MP4 con sonido.",
        "Límite alcanzado o clave no válida. Vuelve mañana o introduce una clave de AudD para esta sesión.",
        "AudD no está disponible. Comprueba tu conexión e inténtalo de nuevo.",
        "Copiar", "Reintentar", "Cancelar", "Cerrar"
    )
    AppLanguage.DE -> RecognitionStrings(
        "Song aus Datei erkennen",
        "Wähle eine Audio- oder Videodatei.", "Pulse sendet bis zu 12 Sekunden Ton vom Anfang an AudD.",
        "Song wird erkannt…", "Song gefunden",
        "Kein Treffer. Versuche es mit deutlicher Musik und weniger Sprache.",
        "Ton nicht lesbar. Versuche eine MP3-, M4A- oder MP4-Datei mit Ton.",
        "Limit erreicht oder Schlüssel ungültig. Versuche es morgen erneut oder gib für diese Sitzung einen AudD-Schlüssel ein.",
        "AudD ist nicht erreichbar. Prüfe deine Verbindung und versuche es erneut.",
        "Kopieren", "Erneut versuchen", "Abbrechen", "Schließen"
    )
    AppLanguage.FR -> RecognitionStrings(
        "Identifier un titre par fichier",
        "Choisis un fichier audio ou vidéo.", "Pulse envoie jusqu’à 12 secondes de son du début du fichier à AudD.",
        "Identification en cours…", "Titre trouvé",
        "Aucun résultat. Essaie un extrait où la musique est plus nette et les voix moins présentes.",
        "Son illisible. Essaie un fichier MP3, M4A ou MP4 avec du son.",
        "Limite atteinte ou clé incorrecte. Réessaie demain ou saisis une clé AudD pour cette session.",
        "AudD est indisponible. Vérifie ta connexion et réessaie.",
        "Copier", "Réessayer", "Annuler", "Fermer"
    )
}
