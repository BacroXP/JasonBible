package data

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream


/**
 * QR codes for share tokens (Android edition): the same [NoteShareToken]
 * string drawn as a square grid, and read back from an image.
 *
 * Uses ZXing's core encoder / decoder; the luminance conversion lives in
 * this file because the `javase` helper module is not part of the phone
 * build.
 */
object NoteQr {

    /** Quiet-zone width in modules, kept small so the code reads big. */
    private const val QUIET_ZONE = 2

    /** Scale of a saved PNG, in pixels per module. */
    private const val SAVED_SCALE = 10


    /**
     * The module grid of [token] as `true` = dark. Rows come back in order,
     * so the grid can be drawn and saved without any ZXing type leaving
     * this file. Null when the token does not fit a QR code.
     */
    fun modules(token: String): List<BooleanArray>? {
        if (!NoteShareToken.fitsQr(token)) return null
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.MARGIN to QUIET_ZONE,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = try {
            QRCodeWriter().encode(token, BarcodeFormat.QR_CODE, 0, 0, hints)
        } catch (_: Exception) {
            return null
        }
        return (0 until matrix.height).map { y ->
            BooleanArray(matrix.width) { x -> matrix.get(x, y) }
        }
    }


    /** Draws [modules] as a white-and-black bitmap, [scale] pixels per module. */
    fun toBitmap(modules: List<BooleanArray>, scale: Int = SAVED_SCALE): Bitmap {
        val side = modules.size * scale
        val pixels = IntArray(side * side) { Color.WHITE }
        modules.forEachIndexed { y, row ->
            row.forEachIndexed { x, dark ->
                if (dark) {
                    for (dy in 0 until scale) {
                        val offset = (y * scale + dy) * side + x * scale
                        for (dx in 0 until scale) pixels[offset + dx] = Color.BLACK
                    }
                }
            }
        }
        return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
    }


    /** Writes [token]'s QR code to a PNG byte array; null when it cannot. */
    fun pngBytes(token: String): ByteArray? {
        val modules = modules(token) ?: return null
        val bitmap = toBitmap(modules)
        return runCatching {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
        }.also { bitmap.recycle() }.getOrNull()
    }


    /** Reads a QR code from [bitmap]; null when none is found. */
    fun decode(bitmap: Bitmap): String? {
        val readable = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        }
        val source = BitmapLuminanceSource(readable)
        val binary = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        return runCatching { QRCodeReader().decode(binary, hints).text }.getOrNull()
    }
}


/** Grayscale view of a [Bitmap] for ZXing. */
private class BitmapLuminanceSource(bitmap: Bitmap) :
    LuminanceSource(bitmap.width, bitmap.height) {

    private val luminances: ByteArray

    init {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        luminances = ByteArray(pixels.size) { i ->
            val pixel = pixels[i]
            val red = (pixel shr 16) and 0xFF
            val green = (pixel shr 8) and 0xFF
            val blue = pixel and 0xFF
            ((red * 306 + green * 601 + blue * 117) shr 10).toByte()
        }
    }

    override fun getRow(y: Int, row: ByteArray?): ByteArray {
        val out = if (row != null && row.size == width) row else ByteArray(width)
        System.arraycopy(luminances, y * width, out, 0, width)
        return out
    }

    override fun getMatrix(): ByteArray = luminances.copyOf()
}
