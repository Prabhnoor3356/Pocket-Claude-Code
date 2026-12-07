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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    val flatRows = remember(diffFile.id, diffFile.hunks) {
        diffFile.hunks.flatMapIndexed { hunkIndex, hunk ->
            hunk.lines.map { line -> hunkIndex to line }
        }
    }

    val horizontalScrollState = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = forgeColors.codeBackground,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, forgeColors.subtleBorder)
    ) {
        SelectionContainer {
            val contentModifier = if (softWrap) {
                Modifier.fillMaxWidth()
            } else {
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(horizontalScrollState)
            }

            LazyColumn(
                state = listState,
                modifier = contentModifier
            ) {
                itemsIndexed(flatRows) { _, (hunkIdx, line) ->
                    UnifiedDiffLineRow(
                        line = line,
                        language = language,
                        palette = palette,
                        softWrap = softWrap,
                        isFocusedHunk = hunkIdx == focusedHunkIndex
                    )
                }
            }
        }
    }
}

@Composable
private fun UnifiedDiffLineRow(
    line: DiffLine,
    language: String,
    palette: SyntaxPalette,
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

    val highlighted = remember(line.content, line.type, language, palette) {
        if (line.type == DiffLineType.HUNK_HEADER) {
            null
        } else {
            CodeSyntaxHighlighter.highlight(line.content, language, palette)
        }
    }

    Row(
        modifier = Modifier
            .then(if (softWrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = 760.dp))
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
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        } else {
            Text(
                text = line.oldLineNumber?.toString() ?: "",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                modifier = Modifier
                    .width(38.dp)
                    .padding(start = 6.dp, end = 4.dp)
            )
            Text(
                text = line.newLineNumber?.toString() ?: "",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                modifier = Modifier
                    .width(38.dp)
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
                text = highlighted!!,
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

    val rows = remember(diffFile.id, diffFile.hunks) {
        diffFile.hunks.flatMap { DiffAndCodeParser.buildSideBySideRows(it) }
    }

    val leftHScroll = rememberScrollState()
    val rightHScroll = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = forgeColors.codeBackground,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, forgeColors.subtleBorder)
    ) {
        Column {
            // Pane column header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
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

            SelectionContainer {
                LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                    itemsIndexed(rows) { _, row ->
                        SideBySideDiffRowView(
                            row = row,
                            language = language,
                            palette = palette,
                            softWrap = softWrap,
                            leftScroll = leftHScroll,
                            rightScroll = rightHScroll
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SideBySideDiffRowView(
    row: SideBySideRow,
    language: String,
    palette: SyntaxPalette,
    softWrap: Boolean,
    leftScroll: androidx.compose.foundation.ScrollState,
    rightScroll: androidx.compose.foundation.ScrollState
) {
    val forgeColors = LocalForgeColors.current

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

    val oldHighlight = remember(row.oldText, language, palette) {
        row.oldText?.let { CodeSyntaxHighlighter.highlight(it, language, palette) }
    }
    val newHighlight = remember(row.newText, language, palette) {
        row.newText?.let { CodeSyntaxHighlighter.highlight(it, language, palette) }
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        // Left (Old)
        Row(
            modifier = Modifier
                .weight(1f)
                .background(leftBg)
                .then(if (softWrap) Modifier else Modifier.horizontalScroll(leftScroll))
                .padding(vertical = 2.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = row.oldLineNumber?.toString() ?: "",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                modifier = Modifier.width(30.dp)
            )
            if (oldHighlight != null) {
                Text(
                    text = oldHighlight,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    softWrap = softWrap
                )
            }
        }

        VerticalDivider(
            color = forgeColors.subtleBorder,
            modifier = Modifier.padding(vertical = 1.dp)
        )

        // Right (New)
        Row(
            modifier = Modifier
                .weight(1f)
                .background(rightBg)
                .then(if (softWrap) Modifier else Modifier.horizontalScroll(rightScroll))
                .padding(vertical = 2.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = row.newLineNumber?.toString() ?: "",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                modifier = Modifier.width(30.dp)
            )
            if (newHighlight != null) {
                Text(
                    text = newHighlight,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    softWrap = softWrap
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
    val lines = remember(codeBlock.id, codeBlock.code) {
        codeBlock.code.split('\n')
    }
    val horizontalScroll = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = forgeColors.codeBackground,
        shape = RoundedCornerShape(12.dp),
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
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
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

            SelectionContainer {
                val listModifier = if (compactHeight) {
                    Modifier
                        .fillMaxWidth()
                        .height((lines.size.coerceAtMost(20) * 20 + 16).dp.coerceAtLeast(100.dp))
                } else {
                    Modifier.fillMaxWidth()
                }
                LazyColumn(
                    modifier = listModifier
                        .then(if (softWrap) Modifier else Modifier.horizontalScroll(horizontalScroll))
                        .padding(vertical = 6.dp)
                ) {
                    itemsIndexed(lines) { index, lineText ->
                        val highlighted = remember(lineText, codeBlock.language, palette) {
                            CodeSyntaxHighlighter.highlight(lineText, codeBlock.language, palette)
                        }
                        Row(
                            modifier = Modifier
                                .then(if (softWrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = 680.dp))
                                .padding(horizontal = 8.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = (index + 1).toString(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                modifier = Modifier.width(36.dp)
                            )
                            Text(
                                text = highlighted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                softWrap = softWrap
                            )
                        }
                    }
                }
            }
        }
    }
}
