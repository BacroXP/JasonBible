package ui

import data.BibleCatalog
import kotlin.test.Test
import kotlin.test.assertEquals


/**
 * Tests for [translationLanguageFor], which decides which language the Bible
 * index's Translations section starts on. The saved language is only trusted
 * while the catalog still contains it, so a removed module can't leave the
 * section pointing at an empty language.
 */
class BibleTranslationsSectionTest {

    private fun entry(id: String, language: String) = BibleCatalog.BibleEntry(
        moduleId = id,
        displayName = id,
        languageName = language,
        languageFolder = "XX-$language",
        resourcePath = "bible/XX-$language/$id.json"
    )

    private val entries = listOf(
        entry("luther", "German"),
        entry("kjv", "English"),
        entry("web", "English")
    )

    @Test
    fun savedLanguageWithTranslationsWins() {
        assertEquals(
            "English",
            translationLanguageFor(entries, savedLanguage = "English", translationId = "luther")
        )
    }

    @Test
    fun staleSavedLanguageFallsBackToActiveTranslation() {
        assertEquals(
            "German",
            translationLanguageFor(entries, savedLanguage = "Klingon", translationId = "luther")
        )
    }

    @Test
    fun missingTranslationFallsBackToFirstLanguage() {
        assertEquals(
            "German",
            translationLanguageFor(entries, savedLanguage = "", translationId = "removed")
        )
    }

    @Test
    fun emptyCatalogHasNoLanguage() {
        assertEquals(
            "",
            translationLanguageFor(emptyList(), savedLanguage = "German", translationId = "kjv")
        )
    }
}
