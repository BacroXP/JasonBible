# Share a note by token or QR code, and import one back

**Type:** feature
**Labels:** `notes`, `sharing`, `ui`
**Status:** resolved in v1 (pull request `feat/note-share-token`)
**Created:** 2026-12-13

> **Resolution.** v1 ships share (token + QR code + "Save QR image…") and
> import (paste a token, or read a QR code from an image file). A live
> camera scan is **not** in v1: this project has no camera code, and a
> desktop camera library is a large dependency for one dialog. Instead the
> import reads a picture of the code (a phone photo or a screenshot), which
> uses the same token path. Code: `data/NoteShareToken.kt`,
> `data/NoteQr.kt`, `ui/NoteShareDialog.kt`, `ui/NoteImportDialog.kt`.
> Tests: `desktopTest/.../data/NoteShareTokenTest.kt`.

## Summary

A note can leave the app in two new ways: as a **share token** (text) and as a
**QR code** (the same token drawn as a square image). Another device can take
that note in two new ways: **paste the token** or **scan the QR code**.

The token is the whole note, so no server and no account are needed. The person
who shares sends the token by any chat app, mail or clipboard. The person who
imports pastes it, or points a camera at the QR code.

## Why

The app stores every note as a local `.note` file (`NotesRepository`). A note
created on one machine cannot reach another machine today. The only export is
PDF, which loses the editable text, the `$Book$C$V` references and the
`[[Title]]` links. Users who read on two devices must copy the text by hand.

## Proposed behaviour

### Share (in the note editor)

- Add a **Share** button to the note editor header, next to the existing
  **Export note as PDF** button (`ui/NoteEditorChrome.kt`).
- The button opens a small dialog with:
  - the token in a read-only, selectable text field;
  - a **Copy** button (reuse `CopyIconButton` / the clipboard helper in
    `ui/BibleStyle.kt`);
  - a **QR code** of the token, about 240 dp square, drawn on the dialog
    surface (light background, dark modules, so any camera can read it);
  - the note title and a short "this token contains the whole note" line.
- Show the token length and a warning when the note is too large for a QR code
  (see *Size limit* below). In that case the QR code is hidden and only the
  token and Copy are offered.

### Import (note list and note editor)

- Add an **Import** button to the note list header.
- The button opens a dialog with:
  - a text field: **paste a token**;
  - a **Scan QR code** button that opens the camera preview and fills the field
    when it finds a code;
  - an **Import** button that is enabled only when the field holds a valid
    token;
  - a preview of the incoming note (title, first lines, reference count)
    before it is written to disk.
- After import, the new note opens in the editor and the save banner reports
  the result.
- When a note with the same title already exists, keep both: the existing
  `NotesRepository.saveNote` already adds ` (2)` to the file name, so reuse
  that rule instead of overwriting.

## Token format

Needs a decision, but the shape is fixed:

1. Serialize a small JSON object: `schema` version, `title`, `folder`,
   `content`, `createdAt`.
2. Compress it (deflate) and encode as URL-safe base64 with no padding.
3. Add a short prefix so pasted text is easy to check, for example
   `jbnote1:`.

Suggested JSON:

```json
{
  "schema": 1,
  "title": "Romans 8 study",
  "folder": "",
  "createdAt": "2026-12-13T10:00:00Z",
  "content": "# Romans 8 study\n..."
}
```

The same string goes into the QR code and into the text field. One code path,
one test.

## Acceptance criteria

1. A note in the editor shows a **Share** button that opens the share dialog.
2. The share dialog shows the token, a working Copy button and a QR code.
3. The QR code decodes (any standard QR reader) to exactly the token string.
4. The note list shows an **Import** button that opens the import dialog.
5. A pasted token shows a preview of the note, and **Import** writes the note
   to the notes folder and opens it.
6. A QR code shown on one device can be scanned by the camera on another
   device, and the field fills with the same token.
7. A malformed token shows a clear error message and does not create a file.
8. A token from a newer `schema` version is refused with a clear message.
9. The token round-trips: share then import gives the same title, folder and
   content, byte for byte, including `$Book$C$V` references, `[[Title]]`
   links, lists, quotes and marker colours.
10. Unit tests cover the encode/decode pair, a bad prefix, a corrupt payload
    and a newer schema. The camera path stays manual.

## Technical notes

- **No QR library in the project.** `build.gradle.kts` has Compose, JavaFX,
  kotlinx-serialization, coroutines and PDFBox only. A QR encoder is small
  (ZXing core, or about 200 lines of pure Kotlin). The decoder side needs
  ZXing (`com.google.zxing:core` + `javase`) unless the camera path uses
  another library.
- **No camera code in the project.** JavaFX is already a dependency and has no
  camera API. Options, cheapest first:
  1. **Paste only** in v1. The QR code is for phone-side readers, and the
     desktop app imports by pasting the token.
  2. **Scan with a webcam** through an extra library, or through the OS camera
     app and a "read image file" fallback (usable on a phone photo of the
     screen).
  3. Use the phone camera app and import the token from a picture file.
  Decide this before coding the import dialog; it changes the dependency list
  and the UI.
- **Size limit.** A QR code holds at most about 2,900 bytes at the lowest
  error correction level. Long notes will not fit. The share dialog must
  check the token length and fall back to token-only.
- **Implementation points:**
  - New `data/NoteShareToken.kt`: `encode(ParsedNote): String` and
    `decode(String): Result<SharedNote>`. Pure Kotlin, no UI — easy to test.
  - New `ui/NoteShareDialog.kt` and `ui/NoteImportDialog.kt`.
  - Wire both in `ui/NotesScreen.kt` next to `doExport()` (line ~780) and in
    `ui/NoteEditorChrome.kt` next to the Export button (line ~111).
  - Import writes through `NotesRepository.saveNote`.
- **Security.** A token is plain text, so anything shared is readable by
  anyone who sees it. Say this in the dialog. Do not run media imports or
  open links from an imported note without the same checks a typed note gets.

## Out of scope

- Any server, relay or account.
- Syncing a whole notes folder at once.
- Sharing Bible text, verse cards or PDF exports (already covered by the
  existing export paths).
- Conflict resolution between two edited copies of the same note.

## Open questions

1. Does the import dialog need a real camera scan in v1, or is paste plus
   "import from a picture file" enough? (See *Technical notes*.)
2. Should the token carry the note's folder, or always land in the notes root?
3. Do we need a second, shorter form (title plus a link to a note the other
   device already has)? This only works with a shared folder or a server, so
   it is probably not worth it.
