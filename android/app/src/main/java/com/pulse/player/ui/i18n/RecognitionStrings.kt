package com.pulse.player.ui.i18n

internal data class RecognitionStrings(
    val identify: String,
    val formats: String,
    val privacy: String,
    val linkTitle: String,
    val linkPrivacy: String,
    val keyRequired: String,
    val trackCredit: String,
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
        "Pulse sends the sound or post link to AudD. A personal key may be required.",
        "AudD requires a personal key for this request. Enter it for this session or select a saved file.",
        "Track listed on TikTok",
        "Couldn't read the audio from this link.",
        "If you have the video or audio saved, choose the file. Pulse sends up to 12 seconds of audio to AudD.",
        "Identify",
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
        "Узнать песню из TikTok",
        "Pulse отправит ссылку на звук или ролик в AudD. Может потребоваться личный ключ.",
        "Для этого запроса AudD требует личный ключ. Введи его на этот сеанс или выбери сохранённый файл.",
        "Трек указан в TikTok",
        "Не удалось получить звук по ссылке.",
        "Если видео или аудио сохранено на телефоне, выбери файл. Pulse отправит в AudD до 12 секунд звука.",
        "Распознать",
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
        "Identificar una canción de TikTok",
        "Pulse envía el enlace del sonido o del vídeo a AudD. Puede requerir una clave personal.",
        "AudD requiere una clave personal para esta consulta. Introdúcela para esta sesión o elige un archivo guardado.",
        "Tema indicado en TikTok",
        "No se pudo obtener el audio de este enlace.",
        "Si tienes el vídeo o el audio guardado, elige el archivo. Pulse enviará hasta 12 segundos de audio a AudD.",
        "Identificar",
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
        "TikTok-Song erkennen",
        "Pulse sendet den Ton- oder Videolink an AudD. Ein persönlicher Schlüssel kann erforderlich sein.",
        "AudD benötigt einen persönlichen Schlüssel. Gib ihn für diese Sitzung ein oder wähle eine gespeicherte Datei.",
        "Titel laut TikTok",
        "Der Ton konnte über diesen Link nicht abgerufen werden.",
        "Wähle eine gespeicherte Video- oder Audiodatei. Pulse sendet bis zu 12 Sekunden Ton an AudD.",
        "Erkennen",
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
        "Identifier un titre sur TikTok",
        "Pulse envoie le lien du son ou de la vidéo à AudD. Une clé personnelle peut être nécessaire.",
        "AudD demande une clé personnelle. Saisis-la pour cette session ou choisis un fichier enregistré.",
        "Titre indiqué sur TikTok",
        "Impossible de récupérer le son depuis ce lien.",
        "Si tu as enregistré la vidéo ou le son, choisis le fichier. Pulse envoie jusqu’à 12 secondes de son à AudD.",
        "Identifier",
        "Identification en cours…", "Titre trouvé",
        "Aucun résultat. Essaie un extrait où la musique est plus nette et les voix moins présentes.",
        "Son illisible. Essaie un fichier MP3, M4A ou MP4 avec du son.",
        "Limite atteinte ou clé incorrecte. Réessaie demain ou saisis une clé AudD pour cette session.",
        "AudD est indisponible. Vérifie ta connexion et réessaie.",
        "Copier", "Réessayer", "Annuler", "Fermer"
    )
}
