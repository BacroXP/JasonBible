package ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import data.NoteQr
import data.NoteShareToken
import data.SharedNote
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.nio.file.Paths


/**
 * Import dialog for a shared note: paste a token, or read one from a
 * picture of a QR code that another device shows. The note is previewed
 * before it is written, and a failure explains itself in one line.
 *
 * There is no live camera capture in this version — a phone can photograph
 * the code on the other screen and send the image over, and the same
 * import path reads it.
 */
@Composable
internal fun NoteImportDialog(
    onDismiss: () -> Unit,
    onImport: (SharedNote) -> Unit
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    // Errors from picking an image (no code found, unreadable file) — kept
    // apart from token errors so re-reading the token clears them.
    var pickError by remember { mutableStateOf<String?>(null) }

    val result = remember(text) {
        if (text.isBlank()) null else NoteShareToken.decode(text)
    }
    val shared = result?.getOrNull()
    val error = pickError ?: result?.exceptionOrNull()?.message

    fun pickImage() {
        val dialog = FileDialog(null as Frame?, "Open a QR code image", FileDialog.LOAD)
        dialog.setFilenameFilter { _, name ->
            val lower = name.lowercase()
            lower.endsWith(".png") || lower.endsWith(".jpg") ||
                lower.endsWith(".jpeg") || lower.endsWith(".bmp") ||
                lower.endsWith(".webp") || lower.endsWith(".gif")
        }
        dialog.isVisible = true
        val directory = dialog.directory ?: return
        val name = dialog.file ?: return
        val decoded = NoteQr.decode(Paths.get(directory, name))
        if (decoded == null) {
            pickError = "No QR code found in that image."
        } else {
            pickError = null
            text = decoded
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import shared note") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.widthIn(max = 460.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        pickError = null
                    },
                    label = { Text("Share token") },
                    placeholder = { Text("${NoteShareToken.PREFIX}\\u2026") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val pasted = clipboard.getClipEntry().readPlainText()
                                if (pasted.isNullOrBlank()) {
                                    pickError = "The clipboard is empty."
                                } else {
                                    pickError = null
                                    text = pasted.trim()
                                }
                            }
                        }
                    ) {
                        Text("Paste")
                    }
                    OutlinedButton(onClick = { pickImage() }) {
                        Text("Scan QR image\\u2026")
                    }
                }

                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (shared != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Text(
                                text = shared.title.ifBlank { "Untitled note" },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${shared.content.length} characters",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = shared.content
                                    .lineSequence()
                                    .filter { it.isNotBlank() }
                                    .take(4)
                                    .joinToString("\\n")
                                    .take(300),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Text(
                    text = "The note is added to the notes root. A note with the " +
                        "same name is kept and the new one gets a new file name.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = shared != null,
                onClick = { shared?.let(onImport) }
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
