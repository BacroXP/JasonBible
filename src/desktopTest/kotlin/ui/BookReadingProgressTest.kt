package ui

import kotlin.test.Test
import kotlin.test.assertEquals


/**
 * [bookReadFraction] backs the book reading view's progress ring: the share
 * of a book's chapters marked read, clamped so the ring can never overflow.
 */
class BookReadingProgressTest {

    @Test
    fun aFreshBookShowsNoProgress() {
        assertEquals(0f, bookReadFraction(readChapters = 0, totalChapters = 50))
    }

    @Test
    fun progressIsTheShareOfChaptersRead() {
        assertEquals(0.25f, bookReadFraction(readChapters = 3, totalChapters = 12))
        assertEquals(1f, bookReadFraction(readChapters = 12, totalChapters = 12))
    }

    @Test
    fun anEmptyOrOvercountedBookStaysInRange() {
        // A module where the book has no chapters must not divide by zero.
        assertEquals(0f, bookReadFraction(readChapters = 0, totalChapters = 0))
        // A stale read count (e.g. after a translation switch to a shorter
        // book) can't push the ring past a full circle.
        assertEquals(1f, bookReadFraction(readChapters = 30, totalChapters = 12))
    }
}
