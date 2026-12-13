package com.example.util.i18n

import com.example.util.Localization
import java.util.Locale

internal object TranslationCatalog {
    private val esMerged: Map<String, String> by lazy { StringsEs.map + StringsV113West.es + StringsV120.es }
    private val frMerged: Map<String, String> by lazy { StringsFr.map + StringsV113West.fr + StringsV120.fr }
    private val deMerged: Map<String, String> by lazy { StringsDe.map + StringsV113West.de + StringsV120.de }
    private val itMerged: Map<String, String> by lazy { StringsIt.map + StringsV113West.it + StringsV120.it }
    private val ptMerged: Map<String, String> by lazy { StringsPt.map + StringsV113East.pt + StringsV120.pt }
    private val nlMerged: Map<String, String> by lazy { StringsNl.map + StringsV113East.nl + StringsV120.nl }
    private val plMerged: Map<String, String> by lazy { StringsPl.map + StringsV113East.pl + StringsV120.pl }
    private val roMerged: Map<String, String> by lazy { StringsRo.map + StringsV113East.ro + StringsV120.ro }

    fun lookup(lang: Localization.Language, en: String, el: String): String {
        return when (lang) {
            Localization.Language.ENGLISH -> en
            Localization.Language.GREEK -> el
            Localization.Language.SPANISH -> esMerged[en] ?: en
            Localization.Language.FRENCH -> frMerged[en] ?: en
            Localization.Language.GERMAN -> deMerged[en] ?: en
            Localization.Language.ITALIAN -> itMerged[en] ?: en
            Localization.Language.PORTUGUESE -> ptMerged[en] ?: en
            Localization.Language.DUTCH -> nlMerged[en] ?: en
            Localization.Language.POLISH -> plMerged[en] ?: en
            Localization.Language.ROMANIAN -> roMerged[en] ?: en
        }
    }

    fun format(
        lang: Localization.Language,
        enTemplate: String,
        elTemplate: String,
        vararg args: Any
    ): String {
        val template = lookup(lang, enTemplate, elTemplate)
        return try {
            String.format(Localization.getDateLocale(lang), template, *args)
        } catch (_: Throwable) {
            try {
                String.format(Locale.US, enTemplate, *args)
            } catch (_: Throwable) {
                template
            }
        }
    }

    fun mapFor(lang: Localization.Language): Map<String, String> = when (lang) {
        Localization.Language.SPANISH -> esMerged
        Localization.Language.FRENCH -> frMerged
        Localization.Language.GERMAN -> deMerged
        Localization.Language.ITALIAN -> itMerged
        Localization.Language.PORTUGUESE -> ptMerged
        Localization.Language.DUTCH -> nlMerged
        Localization.Language.POLISH -> plMerged
        Localization.Language.ROMANIAN -> roMerged
        else -> emptyMap()
    }
}
