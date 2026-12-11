package ui

import data.StrongsRepository
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue


/**
 * [strongsHasStudyEntry] decides whether tapping a word-study number opens
 * a panel. Numbers without a concordance entry are dead ends (they could
 * only show "No definition found"), so their taps are dropped.
 */
class StrongsStudyEntryTest {

    @Test
    fun clicksAreAllowedWhileTheConcordanceIsStillLoading() {
        // The first tap starts the parse, so it can never be filtered out.
        assertTrue(strongsHasStudyEntry("G99999", loaded = false))
    }

    @Test
    fun onlyNumbersWithAnEntryStayClickableOnceLoaded() {
        runBlocking { StrongsRepository.ensureLoaded() }
        // G25 = agapao, a real lemma in the bundled concordance.
        assertTrue(strongsHasStudyEntry("G25", loaded = true))
        // No such number: tapping it must do nothing.
        assertFalse(strongsHasStudyEntry("G99999", loaded = true))
    }

    @Test
    fun pronunciationPrefersTheTransliteration() {
        runBlocking { StrongsRepository.ensureLoaded() }
        // G25 (agapao) has both a transliteration and a pronunciation guide;
        // the readable transliteration wins so words read like "agape".
        val spoken = StrongsRepository.pronunciationOf("G25")
        assertTrue(spoken != null && spoken.contains("agap"))
        // Numbers the concordance doesn't know have no pronunciation.
        assertTrue(StrongsRepository.pronunciationOf("G99999") == null)
    }
}
