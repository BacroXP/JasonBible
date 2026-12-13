package ui

import data.BibleCatalog
import data.BibleRepository
import data.HebrewLexicon
import data.StrongsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


/**
 * What an exported verse card shows besides the verse itself.
 *
 *  - [VERSE_ONLY]  — the verse in the active translation;
 *  - [ORIGINAL]    — the verse, then the Greek (New Testament) or Hebrew
 *                    (Old Testament) words beneath it;
 *  - [TRANSLATIONS] — one column per original word, with the matching
 *                    word from every Strong's-tagged translation below it.
 */
internal enum class VerseCardVariant(val label: String, val blurb: String) {
    VERSE_ONLY("Verse only", "The verse in the active translation"),
    ORIGINAL("Original below", "The Greek or Hebrew words under the verse"),
    TRANSLATIONS("All translations", "Every tagged translation under each original word")
}


/** One translated word shown under an original-language word. */
internal data class OriginalGloss(val label: String, val word: String)


/**
 * One column of the interlinear card: the original word plus the words
 * other translations use for it.
 */
internal data class OriginalWord(
    val original: String,
    /** Strong's number (`G25`, `H430`), or null when the word has none. */
    val number: String? = null,
    /** Hebrew reads right to left. */
    val rtl: Boolean = false,
    val glosses: List<OriginalGloss> = emptyList()
)


/** Map key of one verse inside [VerseCardSpec.originals]. */
internal fun originalKey(chapter: Int, verse: Int): String = "$chapter:$verse"


/**
 * Loads the original-language words of a verse for the card exporter.
 *
 *  - New Testament: the bundled parsed Greek module (trparsed) gives one
 *    token per Greek word, each with its Strong's number.
 *  - Old Testament: the bundled Hebrew module gives the words; the
 *    concordance supplies their translation options (the Hebrew module
 *    carries no Strong's numbers, so words cannot be aligned to a
 *    translation word by number).
 *
 * The translation words come from the bundled Strong's-tagged Bibles
 * (KJV with Strongs, ASV, Reina-Valera), matched word by word on the
 * Strong's number, so word order differences are absorbed.
 *
 * Every module parse is cached by [BibleRepository]; the whole lookup runs
 * on [Dispatchers.Default], so the caller's UI stays responsive.
 */
internal object VerseOriginals {

    /** Tagged translations shown under the original words (in this order). */
    private val TAGGED_MODULES = listOf("kjv_strongs", "asvs", "rv_1909_strongs")

    /** Short label used in the card's translation legend. */
    fun tagLabel(moduleId: String): String = when (moduleId) {
        "kjv_strongs" -> "KJV"
        "asvs" -> "ASV"
        "rv_1909_strongs" -> "RV"
        else -> BibleCatalog.entryFor(moduleId)?.displayName ?: moduleId
    }

    /** Labels of the translations that can appear under the words. */
    fun taggedLabels(): List<String> = TAGGED_MODULES.map(::tagLabel)

    /**
     * The original words of one verse, each with the words of the tagged
     * translations that carry the same Strong's number. Empty when the
     * modules are missing or the verse is not covered.
     */
    suspend fun load(bookName: String, chapter: Int, verse: Int): List<OriginalWord> =
        withContext(Dispatchers.Default) {
            val bookNumber = BibleCatalog.nameToBookNumber[bookName.trim().lowercase()] ?: 0
            if (bookNumber >= 40) {
                greekWords(bookNumber, chapter, verse)
            } else {
                hebrewWords(bookNumber, chapter, verse)
            }
        }

    private suspend fun greekWords(
        bookNumber: Int,
        chapter: Int,
        verse: Int
    ): List<OriginalWord> {
        val greekBooks = BibleRepository.loadModule(BibleRepository.INTERLINEAR_MODULE_ID)
        val raw = BibleRepository.verseTextFor(greekBooks, bookNumber, chapter, verse)
            ?: return emptyList()
        val tokens = parseParsedTokens(raw)
        if (tokens.isEmpty()) return emptyList()

        // Each tagged translation's words of this verse, grouped by number
        // in reading order (a number can occur more than once).
        val byModule = ArrayList<Pair<String, Map<String, List<String>>>>(TAGGED_MODULES.size)
        for (moduleId in TAGGED_MODULES) {
            val books = runCatching { BibleRepository.loadModule(moduleId) }.getOrNull()
                ?: continue
            val text = BibleRepository.verseTextFor(books, bookNumber, chapter, verse)
                ?: continue
            val grouped = linkedMapOf<String, MutableList<String>>()
            for (token in parseStrongsTokens(text)) {
                grouped.getOrPut(token.number.uppercase()) { ArrayList(2) } += token.word
            }
            if (grouped.isNotEmpty()) byModule += tagLabel(moduleId) to grouped
        }

        val used = HashMap<String, Int>()
        return tokens.map { token ->
            val key = token.number.uppercase()
            val occurrence = used[key] ?: 0
            used[key] = occurrence + 1
            OriginalWord(
                original = token.word,
                number = token.number,
                glosses = byModule.mapNotNull { (label, grouped) ->
                    grouped[key]?.getOrNull(occurrence)?.let { word ->
                        OriginalGloss(label, word)
                    }
                }
            )
        }
    }

    private suspend fun hebrewWords(
        bookNumber: Int,
        chapter: Int,
        verse: Int
    ): List<OriginalWord> {
        val moduleId = BibleRepository.HEBREW_MODULE_ID
        if (moduleId.isEmpty()) return emptyList()
        val books = runCatching { BibleRepository.loadModule(moduleId) }.getOrNull()
            ?: return emptyList()
        val raw = BibleRepository.verseTextFor(books, bookNumber, chapter, verse)
            ?: return emptyList()
        val words = HebrewLexicon.words(raw)
        if (words.isEmpty()) return emptyList()
        // The concordance may not be parsed yet (it loads on first use in
        // the word-study panel); parse it here so the Hebrew words still
        // get their translation options.
        runCatching { StrongsRepository.ensureLoaded() }
        val definitions = runCatching { StrongsRepository.allDefinitions() }
            .getOrDefault(emptyList())
        val options = if (definitions.isEmpty()) {
            emptyMap()
        } else {
            HebrewLexicon.translationOptionsForVerse(words, definitions)
        }
        return words.map { word ->
            OriginalWord(
                original = word,
                rtl = true,
                glosses = options[word].orEmpty().map { gloss ->
                    OriginalGloss("Strong's", gloss)
                }
            )
        }
    }
}
