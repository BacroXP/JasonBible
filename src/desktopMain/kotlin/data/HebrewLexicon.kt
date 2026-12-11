package data


/**
 * Hebrew word study for the verse panel: splitting a Hebrew verse into
 * clickable words and resolving each one to the translation options of its
 * Strong's entry, so tapping a word can say "…can be translated as …".
 *
 * The bundled Hebrew module (`he_modern`) ships as plain unpointed text
 * without Strong's markup, so the lookup matches on the consonant skeleton:
 * niqqud / cantillation is stripped from both sides, then inseparable
 * prefixes (וְ / הַ / בְּ / לְ / מִ / כְּ …) are peeled off and the remainder
 * must match a lemma EXACTLY. Loose matching (a word merely starting with a
 * lemma) is deliberately avoided: it confidently turned "the heavens" into
 * "water" and "I shall lack" into "brother". Words that still find no entry
 * simply have no options — the verse panel dims them instead of inventing a
 * translation.
 */
object HebrewLexicon {

    /** One lemma reachable from a consonant skeleton. */
    private data class Entry(
        val number: String,
        val options: List<String>,
        /** How the lemma is said aloud — the Strong's transliteration
         *  ("'e\u0306lo\u0304h\u0131\u0304ym"), or its pronunciation guide
         *  when there is no transliteration. Empty when it has neither. */
        val pronunciation: String
    )

    /** Niqqud (vowel points) and cantillation accents. */
    private val MARKS = Regex("[\\u0591-\\u05C7]")

    /** Maqaf, sof pasuq, geresh / gershayim, quotes and ASCII punctuation. */
    private val PUNCT = Regex("[\\u05BE\\u05C0\\u05C3\\u05F3\\u05F4\"'.,;:!?\\-\\u2013\\u2014]")

    private val SPACES = Regex("\\s+")

    private const val MAX_OPTIONS = 5

    /**
     * Inseparable prepositions, the article, the conjunction, the relative
     * particle and the verbal prefixes (י/ת/א/נ). Peeling them off only ever
     * succeeds when the remainder is a real lemma, so root letters that
     * happen to start a word cost nothing.
     */
    private val PREFIX_LETTERS =
        setOf('\u05D1', '\u05D4', '\u05D5', '\u05DB', '\u05DC', '\u05DE', '\u05E9', '\u05D9', '\u05EA', '\u05D0', '\u05E0')

    /** The consonant skeleton used for matching (points and punctuation out). */
    fun normalize(word: String): String =
        PUNCT.replace(MARKS.replace(word, ""), "").trim()

    /** Words of [verse] in reading order, punctuation-free. */
    fun words(verse: String): List<String> =
        SPACES.split(PUNCT.replace(verse, " "))
            .map { it.trim() }
            .filter { word -> word.isNotEmpty() && word.any { it.isLetter() } }

    /**
     * The skeletons to try for [word], most specific first: the word itself,
     * then with one and then two leading prefix letters removed.
     */
    private fun skeletons(word: String): List<String> {
        val needle = normalize(word)
        if (needle.length < 2) return emptyList()
        val out = ArrayList<String>(3)
        out += needle
        var bare = needle
        var stripped = 0
        while (stripped < 2 && bare.length > 2 && bare.first() in PREFIX_LETTERS) {
            bare = bare.drop(1)
            stripped++
            if (bare.length >= 2) out += bare
        }
        return out
    }

    // Skeleton → lemmas. Rebuilt only when the definition collection
    // changes: the caller passes `StrongsRepository.allDefinitions()`, a
    // view over one immutable map, so the size plus the first/last records
    // are enough to tell snapshots apart without re-hashing the whole
    // concordance (the records' own equality covers test lists that differ
    // only in content).
    private data class IndexKey(
        val size: Int,
        val first: StrongsRepository.StrongsDefinition?,
        val last: StrongsRepository.StrongsDefinition?
    )

    private var indexKey: IndexKey? = null
    private var indexMap: Map<String, List<Entry>> = emptyMap()

    private fun index(definitions: Collection<StrongsRepository.StrongsDefinition>): Map<String, List<Entry>> {
        val key = IndexKey(
            size = definitions.size,
            first = definitions.firstOrNull(),
            last = definitions.lastOrNull()
        )
        synchronized(this) {
            if (indexKey == key) return indexMap
            val map = HashMap<String, MutableList<Entry>>(definitions.size * 2)
            for (def in definitions) {
                if (!def.number.startsWith("H", ignoreCase = true)) continue
                // No gloss list means the concordance offers no translation
                // for the lemma (e.g. H853, the untranslatable object
                // marker) — leave it out so its words read as untranslatable.
                val options = strongsGlossList(def.entry, MAX_OPTIONS)
                if (options.isEmpty()) continue
                val entry = Entry(
                    number = def.number,
                    options = options,
                    pronunciation = StrongsRepository.pronunciationOf(def)
                )
                for (skeleton in normalize(def.rootWord).split(SPACES)) {
                    if (skeleton.length < 2) continue
                    map.getOrPut(skeleton) { ArrayList(2) } += entry
                }
            }
            indexKey = key
            indexMap = map
            return map
        }
    }

    /**
     * The lemmas on [word]'s most specific matching skeleton (the word
     * itself first, then with one / two prefix letters peeled off), or an
     * empty list when no skeleton is in the index.
     */
    private fun matchedEntries(
        word: String,
        index: Map<String, List<Entry>>
    ): List<Entry> {
        for (skeleton in skeletons(word)) {
            index[skeleton]?.let { return it }
        }
        return emptyList()
    }

    private fun optionsOf(word: String, index: Map<String, List<Entry>>, max: Int): List<String> =
        matchedEntries(word, index)
            .flatMap { it.options }
            .distinct()
            .take(max)

    /**
     * Plain-language translation options for [word] (at most [max]), taken
     * from the gloss lists of the lemmas on its consonant skeleton. Empty
     * when the word has no concordance entry — the caller shows it dimmed.
     */
    fun translationOptions(
        word: String,
        definitions: Collection<StrongsRepository.StrongsDefinition>,
        max: Int = MAX_OPTIONS
    ): List<String> = optionsOf(word, index(definitions), max)

    /**
     * The same lookup for every word of one verse, resolved from a single
     * pass over the concordance. Words with no options map to an empty list.
     */
    fun translationOptionsForVerse(
        words: List<String>,
        definitions: Collection<StrongsRepository.StrongsDefinition>,
        max: Int = MAX_OPTIONS
    ): Map<String, List<String>> {
        val index = index(definitions)
        return words.associateWith { word -> optionsOf(word, index, max) }
    }

    /**
     * How each word of one verse is said aloud, resolved from the same
     * single pass over the concordance as [translationOptionsForVerse]:
     * the transliteration of the first matching lemma (e.g. "'e\u0306lo\u0304h\u0131\u0304ym"),
     * else its pronunciation guide. Words with no entry map to "".
     */
    fun pronunciationsForVerse(
        words: List<String>,
        definitions: Collection<StrongsRepository.StrongsDefinition>
    ): Map<String, String> {
        val index = index(definitions)
        return words.associateWith { word ->
            matchedEntries(word, index)
                .firstNotNullOfOrNull { it.pronunciation.ifEmpty { null } }
                .orEmpty()
        }
    }
}
