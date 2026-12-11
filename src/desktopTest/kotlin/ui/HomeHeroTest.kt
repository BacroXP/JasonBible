package ui

import kotlin.test.Test
import kotlin.test.assertEquals


/**
 * Tests for [heroLeadingWord], the first word of the home hero. It cycles
 * between the heading's HOLY and the app's name so the two states stay in
 * one place instead of being spelled out in the composable.
 */
class HomeHeroTest {

    @Test
    fun startsOnHoly() {
        assertEquals("HOLY", heroLeadingWord(showJason = false))
    }

    @Test
    fun swapsToJason() {
        assertEquals("JASON", heroLeadingWord(showJason = true))
    }
}
