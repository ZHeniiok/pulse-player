package com.pulse.player.ui.i18n

data class SearchStageStrings(
    val historyButton: String,
    val historyTitle: String,
    val historySearchPlaceholder: String,
    val historyEmpty: String,
    val historyClear: String,
    val variantOriginal: String,
    val variantRemix: String,
    val variantSlowed: String,
    val variantSpedUp: String,
    val previewPlay: String,
    val previewStop: String,
    val previewUnavailable: String
)

fun searchStageStringsFor(lang: AppLanguage): SearchStageStrings = when (lang) {
    AppLanguage.EN -> SearchStageStrings(
        historyButton = "TikTok History",
        historyTitle = "TikTok Recognition History",
        historySearchPlaceholder = "Search by title...",
        historyEmpty = "No matching history entries",
        historyClear = "Clear",
        variantOriginal = "Original",
        variantRemix = "Remix",
        variantSlowed = "Slowed",
        variantSpedUp = "Sped Up",
        previewPlay = "Preview",
        previewStop = "Stop",
        previewUnavailable = "Preview unavailable"
    )
    AppLanguage.RU -> SearchStageStrings(
        historyButton = "История TikTok",
        historyTitle = "История распознаваний TikTok",
        historySearchPlaceholder = "Поиск по названию...",
        historyEmpty = "Совпадений в истории нет",
        historyClear = "Очистить",
        variantOriginal = "Оригинал",
        variantRemix = "Ремикс",
        variantSlowed = "Slowed",
        variantSpedUp = "Sped Up",
        previewPlay = "Превью",
        previewStop = "Стоп",
        previewUnavailable = "Превью недоступно"
    )
    AppLanguage.ES -> SearchStageStrings(
        historyButton = "Historial TikTok",
        historyTitle = "Historial de TikTok",
        historySearchPlaceholder = "Buscar por título...",
        historyEmpty = "Sin coincidencias en el historial",
        historyClear = "Borrar",
        variantOriginal = "Original",
        variantRemix = "Remix",
        variantSlowed = "Slowed",
        variantSpedUp = "Sped Up",
        previewPlay = "Vista previa",
        previewStop = "Detener",
        previewUnavailable = "Vista previa no disponible"
    )
    AppLanguage.DE -> SearchStageStrings(
        historyButton = "TikTok-Verlauf",
        historyTitle = "TikTok-Erkennungsverlauf",
        historySearchPlaceholder = "Nach Titel suchen...",
        historyEmpty = "Keine passenden Einträge",
        historyClear = "Leeren",
        variantOriginal = "Original",
        variantRemix = "Remix",
        variantSlowed = "Slowed",
        variantSpedUp = "Sped Up",
        previewPlay = "Vorschau",
        previewStop = "Stopp",
        previewUnavailable = "Vorschau nicht verfügbar"
    )
    AppLanguage.FR -> SearchStageStrings(
        historyButton = "Historique TikTok",
        historyTitle = "Historique TikTok",
        historySearchPlaceholder = "Rechercher par titre...",
        historyEmpty = "Aucune entrée correspondante",
        historyClear = "Effacer",
        variantOriginal = "Original",
        variantRemix = "Remix",
        variantSlowed = "Slowed",
        variantSpedUp = "Sped Up",
        previewPlay = "Aperçu",
        previewStop = "Arrêter",
        previewUnavailable = "Aperçu indisponible"
    )
}
