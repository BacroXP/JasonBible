package ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import data.NoteQr
import data.NoteShareToken
import model.ParsedNote
import java.awt.FileDialog
import java.awt.Frame
import java.nio.file.Paths


/**
 * Share dialog for the note in the editor: the note as one copyable token
 * plus the same token drawn as a QR code, so another device can take it in
 * by scanning the screen or pasting the text.
 *
 * The token holds the whole note, so there is nothing to upload: no
 * server, no account. The dialog says so, because anyone who sees the
 * token can read the note.
 */
@Composable
internal fun NoteShareDialog(
    note: ParsedNote,
    onDismiss: () -> Unit
) {
    val token = remember(note.fileName, note.content) { NoteShareToken.encode(note) }
    val modules = remember(token) { NoteQr.modules(token) }
    var status by remember { mutableStateOf<String?>(null) }

    fun saveQrImage() {
        val dialog = FileDialog(null as Frame?, "Save QR code", FileDialog.SAVE)
        val base = note.title.ifBlank { "note" }.replace(Regex("[^A-Za-z0-9 _-]"), "").trim()
        dialog.file = "${base.ifBlank { "note" }}.png"
        dialog.isVisible = true
        val directory = dialog.directory ?: return
        val name = dialog.file ?: return
        val fileName = if (name.endsWith(".png", ignoreCase = true)) name else "$name.png"
        val target = Paths.get(directory, fileName)
        status = if (NoteQr.savePng(token, target)) {
            "QR code saved to $target"
        } else {
            "Could not save the QR code image."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share note") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.widthIn(max = 460.dp)
            ) {
                Text(
                    text = note.title.ifBlank { note.fileName },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (modules != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        QrCodeImage(modules = modules, modifier = Modifier.size(230.dp))
                    }
                } else {
                    Text(
                        text = "This note is too long for a QR code. " +
                            "Copy the token and send it as text.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // The token: selectable, scrollable, monospaced — long notes
                // produce long strings, so the box never grows past 5 lines.
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                ) {
                    SelectionContainer {
                        Text(
                            text = token,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .heightIn(max = 84.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CopyIconButton(copyText = token, description = "Copy share token")
                    Text(
                        text = "Copy token",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (modules != null) {
                        TextButton(onClick = { saveQrImage() }) {
                            Text("Save QR image\\u2026")
                        }
                    }
                }

                Text(
                    text = "${token.length} characters. Anyone who has this token " +
                        "can read the whole note, so share it only with people you trust.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                status?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}


/** Draws a QR module grid: white quiet zone, black modules, crisp squares. */
@Composable
private fun QrCodeImage(modules: List<BooleanArray>, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.White,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)) {
            val count = modules.size
            if (count == 0) return@Canvas
            val cell = size.minDimension / count
            drawRect(Color.White, size = Size(cell * count, cell * count))
            for (y in 0 until count) {
                val row = modules[y]
                for (x in 0 until count) {
                    if (row[x]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(x * cell, y * cell),
                            size = Size(cell, cell)
                        )
                    }
                }
            }
        }
    }
}
