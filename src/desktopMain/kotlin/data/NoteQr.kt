package data

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.awt.Color
import java.awt.image.BufferedImage
import java.nio.file.Path
import javax.imageio.ImageIO


/**
 * QR codes for share tokens: the same [NoteShareToken] string drawn as a
 * square grid, and read back from a picture.
 *
 * The encoder asks for error-correction level L (the highest capacity, so
 * the longest notes still fit) and a small quiet zone. The decoder takes
 * any photo, screenshot or saved image of a code — there is no live camera
 * capture in this version.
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


    /** Draws [modules] as a white-and-black image, [scale] pixels per module. */
    fun toImage(modules: List<BooleanArray>, scale: Int = SAVED_SCALE): BufferedImage {
        val side = modules.size * scale
        val image = BufferedImage(side, side, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = Color.WHITE
            graphics.fillRect(0, 0, side, side)
            graphics.color = Color.BLACK
            modules.forEachIndexed { y, row ->
                row.forEachIndexed { x, dark ->
                    if (dark) graphics.fillRect(x * scale, y * scale, scale, scale)
                }
            }
        } finally {
            graphics.dispose()
        }
        return image
    }


    /** Writes [token]'s QR code to [target] as a PNG. False when it cannot. */
    fun savePng(token: String, target: Path): Boolean {
        val modules = modules(token) ?: return false
        return runCatching { ImageIO.write(toImage(modules), "png", target.toFile()) }
            .getOrDefault(false)
    }


    /** Reads a QR code from the image file [file]; null when none is found. */
    fun decode(file: Path): String? =
        runCatching { ImageIO.read(file.toFile()) }.getOrNull()?.let { decode(it) }


    /** Reads a QR code from [image]; null when none is found. */
    fun decode(image: BufferedImage): String? {
        val bitmap = BinaryBitmap(HybridBinarizer(ImageLuminanceSource(image)))
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        return runCatching { QRCodeReader().decode(bitmap, hints).text }.getOrNull()
    }
}


/**
 * Grayscale view of a [BufferedImage] for ZXing. The project depends on
 * ZXing's core only (not the `javase` helper module), so the luminance
 * conversion lives here — 15 lines instead of a second dependency.
 */
private class ImageLuminanceSource(image: BufferedImage) :
    LuminanceSource(image.width, image.height) {

    private val luminances = ByteArray(image.width * image.height)

    init {
        val rgb = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        for (i in rgb.indices) {
            val pixel = rgb[i]
            val red = (pixel shr 16) and 0xFF
            val green = (pixel shr 8) and 0xFF
            val blue = pixel and 0xFF
            // ITU-R BT.601 luma, shifted instead of divided to stay integer.
            luminances[i] = ((red * 306 + green * 601 + blue * 117) shr 10).toByte()
        }
    }

    override fun getRow(y: Int, row: ByteArray?): ByteArray {
        val out = if (row != null && row.size == width) row else ByteArray(width)
        System.arraycopy(luminances, y * width, out, 0, width)
        return out
    }

    override fun getMatrix(): ByteArray = luminances.copyOf()
}
