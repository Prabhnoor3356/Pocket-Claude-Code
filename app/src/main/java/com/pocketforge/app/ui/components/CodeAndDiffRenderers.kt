package com.pocketforge.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketforge.app.R
import com.pocketforge.app.domain.model.DiffLine
import com.pocketforge.app.domain.model.DiffLineType
import com.pocketforge.app.domain.model.ParsedCodeBlock
import com.pocketforge.app.domain.model.ParsedDiffFile
import com.pocketforge.app.domain.model.SideBySideRow
import com.pocketforge.app.domain.model.SideBySideRowType
import com.pocketforge.app.domain.parser.CodeSyntaxHighlighter
import com.pocketforge.app.domain.parser.DiffAndCodeParser
import com.pocketforge.app.domain.parser.SyntaxPalette
import com.pocketforge.app.ui.theme.LocalForgeColors

private data class PreparedUnifiedRow(
    val hunkIndex: Int,
    val line: DiffLine,
    val highlighted: AnnotatedString?
)

private data class PreparedSideBySideRow(
    val row: SideBySideRow,
    val oldHighlighted: AnnotatedString?,
    val newHighlighted: AnnotatedString?
)

@Composable
fun UnifiedDiffCanvas(
    diffFile: ParsedDiffFile,
    softWrap: Boolean,
    focusedHunkIndex: Int,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    val forgeColors = LocalForgeColors.current
    val palette = if (forgeColors.isDark) SyntaxPalette.Dark else SyntaxPalette.Light
    val language = remember(diffFile.displayPath) {
        diffFile.displayPath.substringAfterLast('.', "text").lowercase()
    }

    // Pre-highlight once per file/theme so LazyColumn flings at 60+ FPS with zero regex work per frame
    val preparedRows = remember(diffFile.id, diffFile.hunks, language, palette) {
        diffFile.hunks.flatMapIndexed { hunkIndex, hunk ->
            hunk.lines.map { line ->
                val hl = if (line.type == DiffLineType.HUNK_HEADER) {
                    null
                } else {
                    CodeSyntaxHighlighter.highlight(line.content, language, palette)
                }
                PreparedUnifiedRow(hunkIndex, line, hl)
            }
        }
    }

    val horizontalScrollState = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = forgeColors.codeBackground,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, forgeColors.subtleBorder)
    ) {
        val listModifier = if (softWrap) {
            Modifier.fillMaxWidth()
        } else {
            Modifier
                .fillMaxWidth()
                .horizontalScroll(horizontalScrollState)
        }

        LazyColumn(
            state = listState,
            modifier = listModifier
        ) {
            itemsIndexed(
                items = preparedRows,
                key = { idx, _ -> idx }
            ) { _, item ->
                UnifiedDiffLineRow(
                    line = item.line,
                    highlighted = item.highlighted,
                    softWrap = softWrap,
                    isFocusedHunk = item.hunkIndex == focusedHunkIndex
                )
            }
        }
    }
}

@Composable
private fun UnifiedDiffLineRow(
    line: DiffLine,
    highlighted: AnnotatedString?,
    softWrap: Boolean,
    isFocusedHunk: Boolean
) {
    val forgeColors = LocalForgeColors.current
    val rowBg = when (line.type) {
        DiffLineType.ADDITION -> forgeColors.additionBg
        DiffLineType.DELETION -> forgeColors.deletionBg
        DiffLineType.HUNK_HEADER -> if (isFocusedHunk) forgeColors.hunkBg.copy(alpha = 0.35f) else forgeColors.hunkBg
        DiffLineType.CONTEXT -> Color.Transparent
    }

    val prefixChar = when (line.type) {
        DiffLineType.ADDITION -> "+"
        DiffLineType.DELETION -> "-"
        DiffLineType.HUNK_HEADER -> ""
        DiffLineType.CONTEXT -> " "
    }

    val prefixColor = when (line.type) {
        DiffLineType.ADDITION -> forgeColors.additionBadge
        DiffLineType.DELETION -> forgeColors.deletionBadge
        DiffLineType.HUNK_HEADER -> forgeColors.hunkText
        DiffLineType.CONTEXT -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .then(if (softWrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = 720.dp))
            .background(rowBg)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (line.type == DiffLineType.HUNK_HEADER) {
            Text(
                text = line.content,
                color = forgeColors.hunkText,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        } else {
            Text(
                text = line.oldLineNumber?.toString() ?: "",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                modifier = Modifier
                    .width(36.dp)
                    .padding(start = 6.dp, end = 4.dp)
            )
            Text(
                text = line.newLineNumber?.toString() ?: "",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                modifier = Modifier
                    .width(36.dp)
                    .padding(end = 6.dp)
            )
            Text(
                text = prefixChar,
                color = prefixColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                modifier = Modifier.width(14.dp)
            )
            Text(
                text = highlighted ?: AnnotatedString(line.content),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                softWrap = softWrap,
                maxLines = if (softWrap) Int.MAX_VALUE else 1,
                modifier = Modifier.padding(end = 12.dp)
            )
        }
    }
}

@Composable
fun SideBySideDiffCanvas(
    diffFile: ParsedDiffFile,
    softWrap: Boolean,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    val forgeColors = LocalForgeColors.current
    val palette = if (forgeColors.isDark) SyntaxPalette.Dark else SyntaxPalette.Light
    val language = remember(diffFile.displayPath) {
        diffFile.displayPath.substringAfterLast('.', "text").lowercase()
    }

    val preparedRows = remember(diffFile.id, diffFile.hunks, language, palette) {
        diffFile.hunks.flatMap { hunk ->
            DiffAndCodeParser.buildSideBySideRows(hunk).map { row ->
                PreparedSideBySideRow(
                    row = row,
                    oldHighlighted = row.oldText?.let { CodeSyntaxHighlighter.highlight(it, language, palette) },
                    newHighlighted = row.newText?.let { CodeSyntaxHighlighter.highlight(it, language, palette) }
                )
            }
        }
    }

    // Single outer horizontalScroll when wrap is OFF (never attach ScrollState per LazyColumn item)
    val outerHorizontalScroll = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = forgeColors.codeBackground,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, forgeColors.subtleBorder)
    ) {
        val innerModifier = if (softWrap) {
            Modifier.fillMaxWidth()
        } else {
            Modifier
                .fillMaxWidth()
                .horizontalScroll(outerHorizontalScroll)
        }

        Column(modifier = innerModifier) {
            Row(
                modifier = Modifier
                    .then(if (softWrap) Modifier.fillMaxWidth() else Modifier.width(720.dp))
                    .background(forgeColors.gutterBackground)
                    .padding(vertical = 6.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "OLD • ${diffFile.oldPath}",
                    style = MaterialTheme.typography.labelSmall,
                    color = forgeColors.deletionBadge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "NEW • ${diffFile.newPath}",
                    style = MaterialTheme.typography.labelSmall,
                    color = forgeColors.additionBadge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(color = forgeColors.subtleBorder)

            LazyColumn(
                state = listState,
                modifier = if (softWrap) Modifier.fillMaxWidth() else Modifier.width(720.dp)
            ) {
                itemsIndexed(
                    items = preparedRows,
                    key = { idx, _ -> idx }
                ) { _, item ->
                    SideBySideDiffRowView(
                        item = item,
                        softWrap = softWrap
                    )
                }
            }
        }
    }
}

@Composable
private fun SideBySideDiffRowView(
    item: PreparedSideBySideRow,
    softWrap: Boolean
) {
    val forgeColors = LocalForgeColors.current
    val row = item.row

    if (row.type == SideBySideRowType.HUNK_HEADER) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(forgeColors.hunkBg)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = row.oldText.orEmpty(),
                color = forgeColors.hunkText,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
        }
        return
    }

    val leftBg = when (row.type) {
        SideBySideRowType.MODIFIED, SideBySideRowType.DELETED -> forgeColors.deletionBg
        SideBySideRowType.ADDED -> forgeColors.gutterBackground.copy(alpha = 0.4f)
        else -> Color.Transparent
    }
    val rightBg = when (row.type) {
        SideBySideRowType.MODIFIED, SideBySideRowType.ADDED -> forgeColors.additionBg
        SideBySideRowType.DELETED -> forgeColors.gutterBackground.copy(alpha = 0.4f)
        else -> Color.Transparent
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .weight(1f)
                .background(leftBg)
                .padding(vertical = 2.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = row.oldLineNumber?.toString() ?: "",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                modifier = Modifier.width(28.dp)
            )
            if (item.oldHighlighted != null) {
                Text(
                    text = item.oldHighlighted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    softWrap = softWrap,
                    maxLines = if (softWrap) Int.MAX_VALUE else 1
                )
            }
        }

        VerticalDivider(
            color = forgeColors.subtleBorder,
            modifier = Modifier.padding(vertical = 1.dp)
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .background(rightBg)
                .padding(vertical = 2.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = row.newLineNumber?.toString() ?: "",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                modifier = Modifier.width(28.dp)
            )
            if (item.newHighlighted != null) {
                Text(
                    text = item.newHighlighted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    softWrap = softWrap,
                    maxLines = if (softWrap) Int.MAX_VALUE else 1
                )
            }
        }
    }
}

@Composable
fun SyntaxHighlightedCodeCanvas(
    codeBlock: ParsedCodeBlock,
    softWrap: Boolean,
    onCopy: () -> Unit,
    onApply: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    compactHeight: Boolean = false
) {
    val forgeColors = LocalForgeColors.current
    val palette = if (forgeColors.isDark) SyntaxPalette.Dark else SyntaxPalette.Light
    val highlightedLines = remember(codeBlock.id, codeBlock.code, palette) {
        codeBlock.code.split('\n').map { lineText ->
            CodeSyntaxHighlighter.highlight(lineText, codeBlock.language, palette)
        }
    }
    val horizontalScroll = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = forgeColors.codeBackground,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, forgeColors.subtleBorder)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(forgeColors.gutterBackground)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    StatusPill(
                        text = codeBlock.language.uppercase().ifBlank { "TEXT" },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = codeBlock.filePathHint ?: "${codeBlock.lineCount} lines",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = onCopy,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Copy", style = MaterialTheme.typography.labelSmall)
                    }
                    if (onApply != null) {
                        FilledTonalButton(
                            onClick = onApply,
                            contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stage", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            HorizontalDivider(color = forgeColors.subtleBorder)

            val listModifier = if (compactHeight) {
                Modifier
                    .fillMaxWidth()
                    .height((highlightedLines.size.coerceAtMost(20) * 20 + 16).dp.coerceAtLeast(100.dp))
            } else {
                Modifier.fillMaxWidth()
            }

            LazyColumn(
                modifier = listModifier
                    .then(if (softWrap) Modifier else Modifier.horizontalScroll(horizontalScroll))
                    .padding(vertical = 6.dp)
            ) {
                itemsIndexed(
                    items = highlightedLines,
                    key = { idx, _ -> idx }
                ) { index, highlighted ->
                    Row(
                        modifier = Modifier
                            .then(if (softWrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = 680.dp))
                            .padding(horizontal = 8.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = (index + 1).toString(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            modifier = Modifier.width(36.dp)
                        )
                        Text(
                            text = highlighted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            softWrap = softWrap,
                            maxLines = if (softWrap) Int.MAX_VALUE else 1
                        )
                    }
                }
            }
        }
    }
}
