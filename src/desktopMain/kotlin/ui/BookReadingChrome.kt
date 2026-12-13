package ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import data.SettingsManager
import data.SoundEvent
import data.SoundManager
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import model.Book

// ---------------------------------------------------------------------------
// Book reading view chrome
//
// The dedicated reading view of one book, following the Settings / book-list
// language: the book opens on a hero with its title and a ring showing how
// much of the book is read, the chapter list sits in a left rail (with a
// read toggle per chapter), and the chapter text fills the right side. Once
// the reader scrolls past the hero, the hero scrolls away and a compact top
// bar takes its place with the book title and the way back out.
// ---------------------------------------------------------------------------


/**
 * Fraction of [totalChapters] marked read, clamped to 0..1. Zero for an
 * empty book (or a module where a book has no chapters), so the progress
 * ring never divides by zero.
 */
internal fun bookReadFraction(readChapters: Int, totalChapters: Int): Float =
    if (totalChapters <= 0) {
        0f
    } else {
        (readChapters.toFloat() / totalChapters).coerceIn(0f, 1f)
    }


/**
 * Circular reading-progress ring of one book with the percentage in the
 * middle. Reads the same observable read-chapter state as the rest of the
 * app, so marking a chapter read updates the ring immediately.
 */
@Composable
internal fun BookProgressRing(
    readChapters: Int,
    totalChapters: Int,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp
) {
    val fraction = bookReadFraction(readChapters, totalChapters)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        CircularProgressIndicator(
            progress = { fraction },
            strokeWidth = 4.dp,
            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxSize()
        )
        Text(
            text = "${(fraction * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}


/**
 * Top of the reading view before it scrolls away: the book title written
 * large, the chapter on screen, and below them the reading-progress ring
 * with how many chapters of the book are marked read.
 */
@Composable
internal fun BookReadingHero(
    bookName: String,
    chapterNumber: Int,
    readChapters: Int,
    totalChapters: Int,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        BibleEyebrow("READING", textAlign = TextAlign.Center)
        Text(
            text = bookName,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Chapter $chapterNumber",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
        ) {
            BookProgressRing(
                readChapters = readChapters,
                totalChapters = totalChapters
            )
            Text(
                text = "$readChapters of $totalChapters chapters read",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}


/**
 * Compact bar that replaces the hero once it has scrolled away: the book
 * and chapter, a button back to the book list and one back to the main
 * menu. [showMenu] is false for the embedded (split-view) pane, which has
 * no menu of its own.
 */
@Composable
internal fun BookReadingBar(
    title: String,
    subtitle: String,
    showMenu: Boolean,
    onBackToBook: () -> Unit,
    onBackToMenu: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(BIBLE_BAR_HEIGHT)
    ) {
        ChromeIconButton(
            icon = RibbonIcons.Back,
            description = "Back to the book list",
            onClick = onBackToBook
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showMenu) {
            Surface(
                shape = PillShape,
                color = Color.Transparent,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            ) {
                Text(
                    text = "\u2190 Menu",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable {
                            SoundManager.play(SoundEvent.Click)
                            onBackToMenu()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}


/**
 * Left side of the reading view: every chapter of the book, the one on
 * screen highlighted, a check on each chapter marked read (click it to
 * toggle that chapter without leaving the current one), and the way back
 * at the bottom. Long books (Psalms) scroll here independently of the
 * text, and the active chapter is scrolled into view on open.
 */
@Composable
internal fun BookChapterRail(
    book: Book,
    selectedChapter: Int,
    showMenu: Boolean,
    onSelectChapter: (Int) -> Unit,
    onToggleRead: (Int) -> Unit,
    onBackToBook: () -> Unit,
    onBackToMenu: () -> Unit
) {
    val listState = rememberLazyListState()
    val readChapters = SettingsManager.readChapterCount(book.book)

    // Bring the chapter being read into view when the book (or chapter)
    // changes, so opening Psalm 119 doesn't leave the rail at chapter 1.
    LaunchedEffect(book.book, selectedChapter) {
        val index = book.chapters.indexOfFirst { it.chapter == selectedChapter }
        if (index >= 0) listState.scrollToItem(index)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .width(204.dp)
            .fillMaxHeight()
            .padding(start = 14.dp, top = 14.dp, end = 8.dp, bottom = 14.dp)
    ) {
        Text(
            text = "CHAPTERS",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier.padding(start = 8.dp)
        )
        Text(
            text = "$readChapters of ${book.chapters.size} read",
            style = MaterialTheme.typography.labelSmall,
            color = if (readChapters > 0) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
        )
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(
                count = book.chapters.size,
                key = { index -> book.chapters[index].chapter }
            ) { index ->
                val chapterNumber = book.chapters[index].chapter
                ChapterRailRow(
                    chapterNumber = chapterNumber,
                    active = chapterNumber == selectedChapter,
                    read = SettingsManager.isChapterRead(book.book, chapterNumber),
                    onSelect = { onSelectChapter(chapterNumber) },
                    onToggleRead = { onToggleRead(chapterNumber) }
                )
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
        )
        RailNavItem(text = "\u2190 Book list", onClick = onBackToBook)
        if (showMenu) {
            RailNavItem(text = "\u2190 Menu", onClick = onBackToMenu)
        }
    }
}


/** One chapter of the rail: its number, its title and its read toggle. */
@Composable
private fun ChapterRailRow(
    chapterNumber: Int,
    active: Boolean,
    read: Boolean,
    onSelect: () -> Unit,
    onToggleRead: () -> Unit
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    LaunchedEffect(hovered) {
        if (hovered) {
            delay(60.milliseconds)
            SoundManager.play(SoundEvent.Hover)
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    active -> activeChromeFill()
                    hovered -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    else -> Color.Transparent
                }
            )
            .hoverable(hover)
            .clickable {
                SoundManager.play(SoundEvent.Click)
                onSelect()
            }
            .padding(start = 8.dp, end = 4.dp, top = 3.dp, bottom = 3.dp)
    ) {
        SectionNumber("%02d".format(chapterNumber))
        Text(
            text = "Chapter $chapterNumber",
            style = MaterialTheme.typography.labelMedium,
            color = if (active) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        // Read marker, its own tap target: toggling it never selects the
        // chapter, and selecting a chapter never toggles it.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .clickable {
                    SoundManager.play(SoundEvent.Click)
                    onToggleRead()
                }
        ) {
            Text(
                text = if (read) "\u2713" else "\u25CB",
                style = MaterialTheme.typography.labelSmall,
                color = if (read) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                }
            )
        }
    }
}


/** Footer navigation row of the chapter rail. */
@Composable
private fun RailNavItem(text: String, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    LaunchedEffect(hovered) {
        if (hovered) {
            delay(60.milliseconds)
            SoundManager.play(SoundEvent.Hover)
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (hovered) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                } else {
                    Color.Transparent
                }
            )
            .hoverable(hover)
            .clickable {
                SoundManager.play(SoundEvent.Click)
                onClick()
            }
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
