package data

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import model.ParsedNote


/**
 * The note payload carried by a share token. [schema] lets a future
 * release change the fields and still recognise (and refuse) old or new
 * tokens with a clear message instead of a parse error.
 */
@Serializable
data class SharedNote(
    val schema: Int = NoteShareToken.SCHEMA,
    val title: String,
    val folder: String = "",
    val content: String
)


/**
 * A note as one copyable text token: JSON → deflate → URL-safe base64,
 * behind a short prefix so pasted text is easy to check.
 *
 * The token IS the note (no server, no account): whoever holds the string
 * can read the whole note. [NoteQr] draws the same string as a QR code.
 *
 * Format (`jbnote1:` + payload):
 *   1. `{"schema":1,"title":…,"folder":…,"content":…}` as UTF-8 JSON.
 *   2. Deflate (raw, no zlib header) — note text compresses well.
 *   3. Base64 URL-safe, no padding.
 */
object NoteShareToken {

    /** Current token schema version. */
    const val SCHEMA = 1

    /** Prefix of every token, so pasted text is validated before decoding. */
    const val PREFIX = "jbnote1:"

    /**
     * Byte capacity of the largest QR code (version 40) at error-correction
     * level L. Longer tokens are shared as text only.
     */
    const val MAX_QR_BYTES = 2900

    private const val DAMAGED = "The token is damaged. Check that you copied all of it."

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }


    /** Encodes [note] with the current schema. */
    fun encode(note: ParsedNote): String = encode(
        SharedNote(
            schema = SCHEMA,
            title = note.title,
            folder = note.folder,
            content = note.content
        )
    )


    /**
     * Encodes [note] exactly as given — [SharedNote.schema] included, so a
     * test can build a token from a newer (or older) schema.
     */
    fun encode(note: SharedNote): String {
        val payload = json.encodeToString(SharedNote.serializer(), note)
        val packed = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(deflate(payload.toByteArray(Charsets.UTF_8)))
        return PREFIX + packed
    }


    /** True when [text] carries the token prefix (whitespace ignored). */
    fun looksLikeToken(text: String): Boolean = normalize(text).startsWith(PREFIX)


    /** True when [token] fits in a QR code at the lowest correction level. */
    fun fitsQr(token: String): Boolean =
        normalize(token).toByteArray(Charsets.UTF_8).size <= MAX_QR_BYTES


    /**
     * Decodes [raw] into a [SharedNote]. Every failure carries a message
     * meant for the import dialog, never an exception name.
     */
    fun decode(raw: String): Result<SharedNote> {
        val token = normalize(raw)
        if (token.isEmpty()) return fail("Paste a share token first.")
        if (!token.startsWith(PREFIX)) {
            return fail("This is not a note token. A token starts with \"$PREFIX\".")
        }
        val packed = try {
            Base64.getUrlDecoder().decode(token.removePrefix(PREFIX))
        } catch (_: IllegalArgumentException) {
            return fail(DAMAGED)
        }
        val text = try {
            String(inflate(packed), Charsets.UTF_8)
        } catch (_: Exception) {
            return fail(DAMAGED)
        }
        val note = try {
            json.decodeFromString(SharedNote.serializer(), text)
        } catch (_: Exception) {
            return fail(DAMAGED)
        }
        if (note.schema > SCHEMA) {
            return fail(
                "This token comes from a newer version of the app. " +
                    "Update the app to import it."
            )
        }
        if (note.schema < 1) return fail(DAMAGED)
        if (note.content.isBlank()) return fail("The token holds an empty note.")
        return Result.success(note)
    }


    /**
     * Drops the whitespace that chat apps, mail clients and line wrapping
     * add to a copied token. Base64 never contains whitespace, so this is
     * always safe.
     */
    fun normalize(text: String): String = text.filterNot { it.isWhitespace() }


    private fun fail(message: String): Result<SharedNote> =
        Result.failure(IllegalArgumentException(message))


    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        try {
            deflater.setInput(input)
            deflater.finish()
            while (!deflater.finished()) {
                val written = deflater.deflate(buffer)
                if (written > 0) out.write(buffer, 0, written)
            }
        } finally {
            deflater.end()
        }
        return out.toByteArray()
    }


    /**
     * Inflates [input]. A cut token stops early and returns what it could
     * read, so the JSON step reports the damage as one clear message.
     */
    private fun inflate(input: ByteArray): ByteArray {
        val inflater = Inflater(true)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        try {
            inflater.setInput(input)
            while (!inflater.finished()) {
                val written = inflater.inflate(buffer)
                if (written > 0) {
                    out.write(buffer, 0, written)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                }
            }
        } finally {
            inflater.end()
        }
        return out.toByteArray()
    }
}
