package com.pulse.player.ui.i18n

import android.content.Context
import androidx.compose.runtime.compositionLocalOf

internal val LocalLanguage = compositionLocalOf { AppLanguage.EN }

internal val Context.playerLanguage: AppLanguage
    get() = AppLanguage.fromCode(getSharedPreferences("pulse_app_prefs", Context.MODE_PRIVATE)
        .getString("app_lang", null))

internal enum class CopyText(private val en: String, private val ru: String, private val es: String,
                             private val de: String, private val fr: String) {
    Playing("NOW PLAYING", "СЕЙЧАС ИГРАЕТ", "EN REPRODUCCIÓN", "JETZT LÄUFT", "LECTURE EN COURS"),
    Collapse("Minimize player", "Свернуть плеер", "Minimizar reproductor", "Player minimieren", "Réduire le lecteur"),
    Fav("Toggle favorite", "Добавить в избранное или убрать", "Cambiar favorito", "Favoritenstatus ändern", "Ajouter aux favoris ou retirer"),
    Shuffle("Shuffle", "Перемешать", "Aleatorio", "Zufallswiedergabe", "Lecture aléatoire"),
    Previous("Previous track", "Предыдущий трек", "Canción anterior", "Vorheriger Titel", "Titre précédent"),
    Next("Next track", "Следующий трек", "Canción siguiente", "Nächster Titel", "Titre suivant"),
    Repeat("Repeat", "Повтор", "Repetir", "Wiederholen", "Répéter"),
    Play("Play or pause", "Воспроизвести или приостановить", "Reproducir o pausar", "Wiedergabe oder Pause", "Lecture ou pause"),
    Sync("Sync", "Синхронизация", "Sincronizar", "Synchronisieren", "Synchroniser"),
    Settings("Settings", "Настройки", "Ajustes", "Einstellungen", "Paramètres"),
    Clear("Clear", "Очистить", "Borrar", "Leeren", "Effacer"),
    Paste("Paste", "Вставить", "Pegar", "Einfügen", "Coller"),
    Download("Download", "Скачать", "Descargar", "Herunterladen", "Télécharger"),
    Close("Close", "Закрыть", "Cerrar", "Schließen", "Fermer"),
    Delete("Delete", "Удалить", "Eliminar", "Löschen", "Supprimer"),
    Local("On device", "На устройстве", "En el dispositivo", "Auf dem Gerät", "Sur l’appareil"),
    Token("AudD API token", "Ключ API AudD", "Clave API de AudD", "AudD-API-Schlüssel", "Clé API AudD"),
    Input("Enter a track name or link", "Введи название трека или ссылку", "Introduce un título o enlace", "Titel oder Link eingeben", "Saisis un titre ou un lien"),
    Starting("Still starting up. Try again in a moment.", "Запуск ещё идёт. Повтори через пару секунд.", "Iniciando. Vuelve a intentarlo en unos segundos.", "Start läuft. Versuche es gleich noch einmal.", "Démarrage en cours. Réessaie dans un instant."),
    Empty("No results for", "Ничего не найдено по запросу", "Sin resultados para", "Keine Treffer für", "Aucun résultat pour"),
    SearchError("Search failed", "Ошибка поиска", "Error de búsqueda", "Suche fehlgeschlagen", "Échec de la recherche"),
    Search("Search", "Поиск", "Búsqueda", "Suche", "Recherche"),
    Info("Getting track info…", "Получаем данные трека…", "Obteniendo información…", "Titelinfos werden geladen…", "Chargement des informations…"),
    Saved("Downloaded", "Скачано", "Descargado", "Heruntergeladen", "Téléchargement terminé"),
    Failed("Download failed", "Ошибка загрузки", "Error de descarga", "Download fehlgeschlagen", "Échec du téléchargement"),
    Unknown("Unknown error", "Неизвестная ошибка", "Error desconocido", "Unbekannter Fehler", "Erreur inconnue"),
    UpdateError("Update failed", "Ошибка обновления", "Error de actualización", "Update fehlgeschlagen", "Échec de la mise à jour"),
    Signed("Signed in as", "Выполнен вход как", "Sesión iniciada como", "Angemeldet als", "Connecté en tant que"),
    Logout("Signed out of sync", "Выход из аккаунта синхронизации выполнен", "Sesión de sincronización cerrada", "Von der Synchronisierung abgemeldet", "Déconnexion de la synchronisation effectuée"),
    Queue("Queued", "В очереди", "En cola", "In der Warteschlange", "En attente"),
    Searching("Searching for track…", "Ищем трек…", "Buscando canción…", "Titelsuche…", "Recherche du titre…"),
    Track("Track", "Трек", "Canción", "Titel", "Titre"),
    Audio("Downloading audio…", "Загружаем аудио…", "Descargando audio…", "Audio wird geladen…", "Téléchargement audio…"),
    Convert("Converting to M4A…", "Преобразуем в M4A…", "Convirtiendo a M4A…", "Konvertierung in M4A…", "Conversion en M4A…"),
    Progress("Downloading", "Загрузка", "Descargando", "Download", "Téléchargement"),
    Missing("Could not save audio", "Не удалось сохранить аудио", "No se pudo guardar el audio", "Audio konnte nicht gespeichert werden", "Impossible d’enregistrer l’audio"),
    Done("Done", "Готово", "Listo", "Fertig", "Terminé"),
    Updated("yt-dlp updated", "yt-dlp обновлён", "yt-dlp actualizado", "yt-dlp aktualisiert", "yt-dlp mis à jour"),
    Latest("yt-dlp is up to date", "Установлена последняя версия yt-dlp", "yt-dlp ya está actualizado", "yt-dlp ist aktuell", "yt-dlp est à jour"),
    Spotify("Check the Spotify track link", "Проверь ссылку на трек Spotify", "Revisa el enlace de Spotify", "Spotify-Link prüfen", "Vérifie le lien Spotify"),
    Artist("Unknown artist", "Неизвестный исполнитель", "Artista desconocido", "Unbekannter Interpret", "Artiste inconnu"),
    Engine("Could not start the download engine", "Не удалось запустить загрузчик", "No se pudo iniciar el gestor de descargas", "Download-Dienst konnte nicht starten", "Impossible de démarrer le téléchargement"),
    Server("Enter the PC server address", "Введи адрес сервера на ПК", "Introduce la dirección del servidor del PC", "PC-Serveradresse eingeben", "Saisis l’adresse du serveur du PC"),
    Connecting("Connecting to PC…", "Подключаемся к ПК…", "Conectando al PC…", "Verbindung zum PC…", "Connexion au PC…"),
    Connection("Connection failed", "Ошибка подключения", "Error de conexión", "Verbindung fehlgeschlagen", "Échec de la connexion"),
    NoToken("Server returned no token", "Сервер не вернул токен", "El servidor no devolvió un token", "Kein Token vom Server", "Le serveur n’a pas renvoyé de jeton"),
    Login("Sign in first", "Сначала войди в аккаунт", "Primero inicia sesión", "Zuerst anmelden", "Connecte-toi d’abord"),
    ListPC("Getting tracks from PC…", "Получаем список треков с ПК…", "Obteniendo canciones del PC…", "Titelliste vom PC wird geladen…", "Chargement des titres du PC…"),
    ToPC("Sending to PC", "Отправка на ПК", "Enviando al PC", "Senden an PC", "Envoi au PC"),
    FromPC("Receiving from PC", "Получение с ПК", "Recibiendo del PC", "Empfang vom PC", "Réception du PC"),
    Current("Already in sync", "Всё синхронизировано", "Todo sincronizado", "Alles synchronisiert", "Tout est synchronisé"),
    SyncError("Sync failed", "Ошибка синхронизации", "Error de sincronización", "Synchronisierung fehlgeschlagen", "Échec de la synchronisation"),
    ServerError("Server error", "Ошибка сервера", "Error del servidor", "Serverfehler", "Erreur du serveur");

    fun text(language: AppLanguage): String = when (language) {
        AppLanguage.EN -> en
        AppLanguage.RU -> ru
        AppLanguage.ES -> es
        AppLanguage.DE -> de
        AppLanguage.FR -> fr
    }
}
