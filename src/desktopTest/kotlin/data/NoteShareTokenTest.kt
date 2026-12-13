package data

import model.ParsedNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue


/**
 * Tests for the note share token ([NoteShareToken]) and its QR code
 * (covered end to end: token → modules → image → decoded text). The camera
 * path stays manual; everything up to the image is checked here.
 */
class NoteShareTokenTest {

    private fun note(
        content: String = "# Romans 8 study\n\n- grace\n- freedom\n",
        title: String = "Romans 8 study",
        folder: String = ""
    ) = ParsedNote(
        title = title,
        fileName = "$title.note",
        content = content,
        blocks = emptyList(),
        references = emptyList(),
        folder = folder
    )

    @Test
    fun roundTripKeepsTitleFolderAndContent() {
        val original = note(folder = "Study")
        val token = NoteShareToken.encode(original)
        val decoded = NoteShareToken.decode(token).getOrNull()
        assertNotNull(decoded)
        assertEquals(original.title, decoded.title)
        assertEquals(original.folder, decoded.folder)
        assertEquals(original.content, decoded.content)
        assertEquals(NoteShareToken.SCHEMA, decoded.schema)
    }

    @Test
    fun tokenStartsWithThePrefix() {
        val token = NoteShareToken.encode(note())
        assertTrue(token.startsWith(NoteShareToken.PREFIX))
        assertTrue(NoteShareToken.looksLikeToken(token))
    }

    @Test
    fun whitespaceFromACopiedTokenIsIgnored() {
        val token = NoteShareToken.encode(note())
        val wrapped = token.chunked(40).joinToString("\n")
        assertEquals(token, NoteShareToken.normalize(wrapped))
        assertEquals(
            note().content,
            NoteShareToken.decode("  $wrapped  ").getOrNull()?.content
        )
    }

    @Test
    fun textWithoutThePrefixIsRefused() {
        val result = NoteShareToken.decode("just some note text")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("not a note token") == true)
    }

    @Test
    fun emptyTokenIsRefused() {
        val result = NoteShareToken.decode("   ")
        assertTrue(result.isFailure)
        assertNotNull(result.exceptionOrNull()?.message)
    }

    @Test
    fun cutTokenIsRefused() {
        val token = NoteShareToken.encode(note())
        val result = NoteShareToken.decode(token.dropLast(token.length / 3))
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("damaged") == true)
    }

    @Test
    fun tokenFromANewerSchemaIsRefused() {
        val newer = NoteShareToken.encode(
            SharedNote(
                schema = NoteShareToken.SCHEMA + 1,
                title = "From the future",
                content = "# From the future\n"
            )
        )
        val result = NoteShareToken.decode(newer)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("newer version") == true)
    }

    @Test
    fun longNoteRoundTrips() {
        val content = buildString {
            append("# Long note\n\n")
            repeat(600) { line -> append("- line $line of a long note\n") }
        }
        val token = NoteShareToken.encode(note(content = content))
        assertEquals(content, NoteShareToken.decode(token).getOrNull()?.content)
    }

    @Test
    fun qrCodeDecodesBackToTheSameToken() {
        val token = NoteShareToken.encode(note())
        val modules = NoteQr.modules(token)
        assertNotNull(modules, "a normal note must fit a QR code")
        assertEquals(token, NoteQr.decode(NoteQr.toImage(modules, scale = 4)))
    }

    @Test
    fun qrCodeIsRefusedForAnOversizedToken() {
        val oversized = NoteShareToken.PREFIX + "x".repeat(NoteShareToken.MAX_QR_BYTES)
        assertFalse(NoteShareToken.fitsQr(oversized))
        assertNull(NoteQr.modules(oversized))
    }
}
