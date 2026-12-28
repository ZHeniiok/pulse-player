package com.pulse.player.ui.i18n

internal data class RecognitionStrings(
    val identify: String,
    val formats: String,
    val privacy: String,
    val linkTitle: String,
    val linkPrivacy: String,
    val keyRequired: String,
    val possible: String,
    val linkError: String,
    val fileFallback: String,
    val recognize: String,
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
        "Identify a TikTok song",
        "If the post allows downloads, Pulse will temporarily download the video and send only the first 12 seconds of audio to AudD in one request.",
        "AudD requires a personal key for this request. Enter it for this session or select a saved file.",
        "Possible match",
        "Could not get a downloadable video for this post.",
        "If you have the video or audio saved, choose the file. Pulse sends up to 12 seconds of audio to AudD.",
        "Identify",
        "Identifying the song…", "Song found",
        "No match. Try a clip with clearer music and less speech.",
        "Cannot read the audio. Try an MP3, M4A or MP4 with sound.",
        "AudD rejected this key. Check it in your dashboard.",
        "Cannot reach AudD. Check your connection and try again.",
        "Copy", "Retry", "Cancel", "Close"
    )
    AppLanguage.RU -> RecognitionStrings(
        "Узнать песню по файлу",
        "Выбери аудио или видео.", "Pulse отправит в AudD до 12 секунд звука с начала файла.",
        "Узнать песню из TikTok",
        "Pulse временно скачает доступное для загрузки видео и отправит в AudD только первые 12 секунд звука. Один запрос.",
        "Для этого запроса AudD требует личный ключ. Введи его на этот сеанс или выбери сохранённый файл.",
        "Возможное совпадение",
        "Не удалось получить видео для распознавания.",
        "Если видео или аудио сохранено на телефоне, выбери файл. Pulse отправит в AudD до 12 секунд звука.",
        "Распознать",
        "Распознаём песню…", "Песня найдена",
        "Совпадений нет. Попробуй фрагмент, где музыку хорошо слышно и мало речи.",
        "Не удалось прочитать звук. Попробуй MP3, M4A или MP4 со звуком.",
        "AudD не принял ключ. Проверь его в личном кабинете.",
        "Сервис AudD недоступен. Проверь интернет и попробуй ещё раз.",
        "Скопировать", "Повторить", "Отмена", "Закрыть"
    )
    AppLanguage.ES -> RecognitionStrings(
        "Identificar canción por archivo",
        "Elige audio o vídeo.", "Pulse envía hasta los primeros 12 segundos de audio a AudD.",
        "Identificar una canción de TikTok",
        "Si la descarga está permitida, Pulse descargará el vídeo temporalmente y enviará solo los primeros 12 segundos de audio a AudD en una solicitud.",
        "AudD requiere una clave personal para esta consulta. Introdúcela para esta sesión o elige un archivo guardado.",
        "Posible coincidencia",
        "No se pudo acceder al vídeo.",
        "Si tienes el vídeo o el audio guardado, elige el archivo. Pulse enviará hasta 12 segundos de audio a AudD.",
        "Identificar",
        "Identificando la canción…", "Canción encontrada",
        "Sin coincidencias. Prueba un fragmento con música clara y menos voces.",
        "No se pudo leer el audio. Prueba un MP3, M4A o MP4 con sonido.",
        "AudD rechazó la clave. Revísala en tu cuenta.",
        "AudD no está disponible. Comprueba tu conexión e inténtalo de nuevo.",
        "Copiar", "Reintentar", "Cancelar", "Cerrar"
    )
    AppLanguage.DE -> RecognitionStrings(
        "Song aus Datei erkennen",
        "Wähle eine Audio- oder Videodatei.", "Pulse sendet bis zu 12 Sekunden Ton vom Anfang an AudD.",
        "TikTok-Song erkennen",
        "Falls erlaubt, lädt Pulse das Video vorübergehend herunter und sendet nur die ersten 12 Sekunden Ton in einer Anfrage an AudD.",
        "AudD benötigt einen persönlichen Schlüssel. Gib ihn für diese Sitzung ein oder wähle eine gespeicherte Datei.",
        "Möglicher Treffer",
        "Video nicht verfügbar.",
        "Wähle eine gespeicherte Video- oder Audiodatei. Pulse sendet bis zu 12 Sekunden Ton an AudD.",
        "Erkennen",
        "Song wird erkannt…", "Song gefunden",
        "Kein Treffer. Versuche es mit deutlicher Musik und weniger Sprache.",
        "Ton nicht lesbar. Versuche eine MP3-, M4A- oder MP4-Datei mit Ton.",
        "AudD hat den Schlüssel abgelehnt. Prüfe ihn in deinem Konto.",
        "AudD ist nicht erreichbar. Prüfe deine Verbindung und versuche es erneut.",
        "Kopieren", "Erneut versuchen", "Abbrechen", "Schließen"
    )
    AppLanguage.FR -> RecognitionStrings(
        "Identifier un titre par fichier",
        "Choisis un fichier audio ou vidéo.", "Pulse envoie jusqu’à 12 secondes de son du début du fichier à AudD.",
        "Identifier un titre sur TikTok",
        "Si autorisé, Pulse télécharge temporairement la vidéo et envoie uniquement les 12 premières secondes de son à AudD en une requête.",
        "AudD demande une clé personnelle. Saisis-la pour cette session ou choisis un fichier enregistré.",
        "Correspondance possible",
        "Vidéo indisponible.",
        "Si tu as enregistré la vidéo ou le son, choisis le fichier. Pulse envoie jusqu’à 12 secondes de son à AudD.",
        "Identifier",
        "Identification en cours…", "Titre trouvé",
        "Aucun résultat. Essaie un extrait où la musique est plus nette et les voix moins présentes.",
        "Son illisible. Essaie un fichier MP3, M4A ou MP4 avec du son.",
        "AudD a refusé la clé. Vérifie-la dans ton compte.",
        "AudD est indisponible. Vérifie ta connexion et réessaie.",
        "Copier", "Réessayer", "Annuler", "Fermer"
    )
}
