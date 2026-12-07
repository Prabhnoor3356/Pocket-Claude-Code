package com.pocketforge.app.domain.parser

import com.pocketforge.app.domain.model.DiffHunk
import com.pocketforge.app.domain.model.DiffLine
import com.pocketforge.app.domain.model.DiffLineType
import com.pocketforge.app.domain.model.FileChangeStatus
import com.pocketforge.app.domain.model.ParsedArtifacts
import com.pocketforge.app.domain.model.ParsedCodeBlock
import com.pocketforge.app.domain.model.ParsedDiffFile
import com.pocketforge.app.domain.model.SideBySideRow
import com.pocketforge.app.domain.model.SideBySideRowType

object DiffAndCodeParser {

    private val fencedBlockRegex = Regex(
        pattern = """(?m)^```([^\n]*)\n([\s\S]*?)^```[ \t]*$"""
    )

    private val hunkHeaderRegex = Regex(
        pattern = """^@@\s+-(\d+)(?:,(\d+))?\s+\+(\d+)(?:,(\d+))?\s+@@(.*)$"""
    )

    private val fileCommentHintRegex = Regex(
        pattern = """^(?://|#|--|/\*)\s*(?:file\s*:\s*|path\s*:\s*)?([A-Za-z0-9_.\-/]+\.[A-Za-z0-9]+)\s*(?:\*/)?$""",
        option = RegexOption.IGNORE_CASE
    )

    fun parseMarkdownResponse(markdown: String, idPrefix: String = "item"): ParsedArtifacts {
        if (markdown.isBlank()) return ParsedArtifacts(emptyList(), emptyList())

        val diffs = mutableListOf<ParsedDiffFile>()
        val codeBlocks = mutableListOf<ParsedCodeBlock>()

        val normalized = markdown.replace("\r\n", "\n")
        val matches = fencedBlockRegex.findAll(normalized).toList()

        if (matches.isEmpty()) {
            // Check if the user pasted or AI emitted a raw unified diff without fences
            if (looksLikeUnifiedDiff(normalized)) {
                diffs += parseUnifiedDiff(
                    rawPatch = normalized,
                    idPrefix = "${idPrefix}_raw"
                )
            }
            return ParsedArtifacts(diffs = diffs, codeBlocks = codeBlocks)
        }

        matches.forEachIndexed { index, match ->
            val info = match.groupValues[1].trim()
            val body = match.groupValues[2].trimEnd('\n')
            val (language, fencePathHint) = parseFenceInfo(info)

            val isDiffFence = language.equals("diff", ignoreCase = true) ||
                language.equals("patch", ignoreCase = true) ||
                (language.isBlank() && looksLikeUnifiedDiff(body))

            if (isDiffFence) {
                val parsed = parseUnifiedDiff(
                    rawPatch = body,
                    fallbackPath = fencePathHint,
                    idPrefix = "${idPrefix}_diff_$index"
                )
                if (parsed.isNotEmpty()) {
                    diffs += parsed
                } else if (body.isNotBlank()) {
                    codeBlocks += buildCodeBlock(
                        id = "${idPrefix}_code_$index",
                        language = language.ifBlank { "diff" },
                        fencePathHint = fencePathHint,
                        body = body
                    )
                }
            } else if (body.isNotBlank()) {
                codeBlocks += buildCodeBlock(
                    id = "${idPrefix}_code_$index",
                    language = language.ifBlank { "text" },
                    fencePathHint = fencePathHint,
                    body = body
                )
            }
        }

        return ParsedArtifacts(diffs = diffs, codeBlocks = codeBlocks)
    }

    fun parseUnifiedDiff(
        rawPatch: String,
        fallbackPath: String? = null,
        idPrefix: String = "diff"
    ): List<ParsedDiffFile> {
        val normalized = rawPatch.replace("\r\n", "\n")
        val lines = normalized.split("\n")
        val results = mutableListOf<ParsedDiffFile>()

        var currentOldPath: String? = null
        var currentNewPath: String? = null
        var currentStatus: FileChangeStatus = FileChangeStatus.MODIFIED
        val currentRawLines = mutableListOf<String>()
        val currentHunks = mutableListOf<DiffHunk>()

        var activeHunkHeader: String? = null
        var activeOldStart = 0
        var activeOldCount = 0
        var activeNewStart = 0
        var activeNewCount = 0
        var oldCursor = 0
        var newCursor = 0
        val activeHunkLines = mutableListOf<DiffLine>()

        fun flushHunk() {
            val header = activeHunkHeader ?: return
            currentHunks += DiffHunk(
                header = header,
                oldStart = activeOldStart,
                oldCount = activeOldCount,
                newStart = activeNewStart,
                newCount = activeNewCount,
                lines = activeHunkLines.toList()
            )
            activeHunkHeader = null
            activeHunkLines.clear()
        }

        fun flushFile() {
            flushHunk()
            if (currentHunks.isEmpty() && currentOldPath == null && currentNewPath == null) {
                currentRawLines.clear()
                return
            }
            val oldClean = cleanDiffPath(currentOldPath) ?: fallbackPath ?: "unknown"
            val newClean = cleanDiffPath(currentNewPath) ?: fallbackPath ?: oldClean
            val resolvedStatus = when {
                currentOldPath == "/dev/null" -> FileChangeStatus.ADDED
                currentNewPath == "/dev/null" -> FileChangeStatus.DELETED
                currentStatus == FileChangeStatus.RENAMED -> FileChangeStatus.RENAMED
                oldClean != newClean && currentOldPath != null && currentNewPath != null -> FileChangeStatus.RENAMED
                else -> currentStatus
            }
            val additions = currentHunks.sumOf { hunk ->
                hunk.lines.count { it.type == DiffLineType.ADDITION }
            }
            val deletions = currentHunks.sumOf { hunk ->
                hunk.lines.count { it.type == DiffLineType.DELETION }
            }
            if (currentHunks.isNotEmpty()) {
                results += ParsedDiffFile(
                    id = "${idPrefix}_${results.size}",
                    oldPath = oldClean,
                    newPath = newClean,
                    status = resolvedStatus,
                    hunks = currentHunks.toList(),
                    rawPatch = currentRawLines.joinToString("\n").trim(),
                    additions = additions,
                    deletions = deletions
                )
            }
            currentOldPath = null
            currentNewPath = null
            currentStatus = FileChangeStatus.MODIFIED
            currentHunks.clear()
            currentRawLines.clear()
        }

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            when {
                line.startsWith("diff --git ") -> {
                    if (currentHunks.isNotEmpty() || currentOldPath != null || currentNewPath != null) {
                        flushFile()
                    }
                    currentRawLines += line
                    val gitPaths = parseGitDiffHeader(line)
                    if (gitPaths != null) {
                        currentOldPath = gitPaths.first
                        currentNewPath = gitPaths.second
                    }
                }

                line.startsWith("new file mode") -> {
                    currentStatus = FileChangeStatus.ADDED
                    currentRawLines += line
                }

                line.startsWith("deleted file mode") -> {
                    currentStatus = FileChangeStatus.DELETED
                    currentRawLines += line
                }

                line.startsWith("rename from ") -> {
                    currentStatus = FileChangeStatus.RENAMED
                    currentOldPath = line.removePrefix("rename from ").trim()
                    currentRawLines += line
                }

                line.startsWith("rename to ") -> {
                    currentStatus = FileChangeStatus.RENAMED
                    currentNewPath = line.removePrefix("rename to ").trim()
                    currentRawLines += line
                }

                line.startsWith("--- ") && activeHunkHeader == null -> {
                    if (currentHunks.isNotEmpty()) {
                        flushFile()
                    }
                    currentRawLines += line
                    currentOldPath = line.removePrefix("--- ").trim().substringBefore('\t')
                }

                line.startsWith("+++ ") && activeHunkHeader == null -> {
                    currentRawLines += line
                    currentNewPath = line.removePrefix("+++ ").trim().substringBefore('\t')
                }

                hunkHeaderRegex.matches(line) -> {
                    flushHunk()
                    currentRawLines += line
                    val match = hunkHeaderRegex.matchEntire(line)!!
                    activeOldStart = match.groupValues[1].toInt()
                    activeOldCount = match.groupValues[2].ifEmpty { "1" }.toInt()
                    activeNewStart = match.groupValues[3].toInt()
                    activeNewCount = match.groupValues[4].ifEmpty { "1" }.toInt()
                    oldCursor = activeOldStart
                    newCursor = activeNewStart
                    activeHunkHeader = line
                    activeHunkLines += DiffLine(
                        type = DiffLineType.HUNK_HEADER,
                        content = line,
                        oldLineNumber = null,
                        newLineNumber = null
                    )
                }

                activeHunkHeader != null -> {
                    currentRawLines += line
                    when {
                        line.startsWith("+") -> {
                            activeHunkLines += DiffLine(
                                type = DiffLineType.ADDITION,
                                content = line.substring(1),
                                oldLineNumber = null,
                                newLineNumber = newCursor++
                            )
                        }

                        line.startsWith("-") -> {
                            activeHunkLines += DiffLine(
                                type = DiffLineType.DELETION,
                                content = line.substring(1),
                                oldLineNumber = oldCursor++,
                                newLineNumber = null
                            )
                        }

                        line.startsWith(" ") -> {
                            activeHunkLines += DiffLine(
                                type = DiffLineType.CONTEXT,
                                content = line.substring(1),
                                oldLineNumber = oldCursor++,
                                newLineNumber = newCursor++
                            )
                        }

                        line == "\\ No newline at end of file" -> {
                            // Ignore metadata marker safely
                        }

                        line.isEmpty() && i == lines.lastIndex -> {
                            // Trailing newline split artifact
                        }

                        line.isEmpty() -> {
                            // Some LLMs emit empty context lines without a leading space
                            activeHunkLines += DiffLine(
                                type = DiffLineType.CONTEXT,
                                content = "",
                                oldLineNumber = oldCursor++,
                                newLineNumber = newCursor++
                            )
                        }

                        else -> {
                            // Unexpected non-diff line ends the current hunk
                            flushHunk()
                        }
                    }
                }

                else -> {
                    if (line.startsWith("index ") || line.startsWith("similarity index ")) {
                        currentRawLines += line
                    }
                }
            }
            i++
        }

        flushFile()
        return results
    }

    fun buildSideBySideRows(hunk: DiffHunk): List<SideBySideRow> {
        val rows = mutableListOf<SideBySideRow>()
        val lines = hunk.lines
        var idx = 0

        while (idx < lines.size) {
            val line = lines[idx]
            when (line.type) {
                DiffLineType.HUNK_HEADER -> {
                    rows += SideBySideRow(
                        type = SideBySideRowType.HUNK_HEADER,
                        oldLineNumber = null,
                        oldText = line.content,
                        newLineNumber = null,
                        newText = line.content
                    )
                    idx++
                }

                DiffLineType.CONTEXT -> {
                    rows += SideBySideRow(
                        type = SideBySideRowType.CONTEXT,
                        oldLineNumber = line.oldLineNumber,
                        oldText = line.content,
                        newLineNumber = line.newLineNumber,
                        newText = line.content
                    )
                    idx++
                }

                DiffLineType.DELETION, DiffLineType.ADDITION -> {
                    val deletions = mutableListOf<DiffLine>()
                    val additions = mutableListOf<DiffLine>()

                    while (idx < lines.size && lines[idx].type == DiffLineType.DELETION) {
                        deletions += lines[idx]
                        idx++
                    }
                    while (idx < lines.size && lines[idx].type == DiffLineType.ADDITION) {
                        additions += lines[idx]
                        idx++
                    }

                    val paired = minOf(deletions.size, additions.size)
                    for (p in 0 until paired) {
                        rows += SideBySideRow(
                            type = SideBySideRowType.MODIFIED,
                            oldLineNumber = deletions[p].oldLineNumber,
                            oldText = deletions[p].content,
                            newLineNumber = additions[p].newLineNumber,
                            newText = additions[p].content
                        )
                    }
                    for (d in paired until deletions.size) {
                        rows += SideBySideRow(
                            type = SideBySideRowType.DELETED,
                            oldLineNumber = deletions[d].oldLineNumber,
                            oldText = deletions[d].content,
                            newLineNumber = null,
                            newText = null
                        )
                    }
                    for (a in paired until additions.size) {
                        rows += SideBySideRow(
                            type = SideBySideRowType.ADDED,
                            oldLineNumber = null,
                            oldText = null,
                            newLineNumber = additions[a].newLineNumber,
                            newText = additions[a].content
                        )
                    }
                }
            }
        }
        return rows
    }

    private fun looksLikeUnifiedDiff(text: String): Boolean {
        val hasHunk = text.lineSequence().any { hunkHeaderRegex.matches(it) }
        val hasHeaders = text.contains("\n--- ") || text.startsWith("--- ") ||
            text.contains("\ndiff --git ") || text.startsWith("diff --git ")
        return hasHunk && (hasHeaders || text.lineSequence().any { it.startsWith("+") || it.startsWith("-") })
    }

    private fun parseFenceInfo(info: String): Pair<String, String?> {
        if (info.isBlank()) return "" to null
        val token = info.split(' ', '\t').firstOrNull().orEmpty()
        val colonIdx = token.indexOf(':')
        return if (colonIdx > 0 && colonIdx < token.lastIndex) {
            val lang = token.substring(0, colonIdx)
            val path = token.substring(colonIdx + 1).trim()
            lang to path.takeIf { it.isNotBlank() }
        } else {
            val extra = info.removePrefix(token).trim()
            val pathHint = extra.takeIf { it.contains('/') || it.contains('.') }
            token to pathHint
        }
    }

    private fun buildCodeBlock(
        id: String,
        language: String,
        fencePathHint: String?,
        body: String
    ): ParsedCodeBlock {
        val firstLine = body.lineSequence().firstOrNull()?.trim().orEmpty()
        val hintFromFirstLine = fileCommentHintRegex.matchEntire(firstLine)?.groupValues?.getOrNull(1)
        val resolvedPath = fencePathHint ?: hintFromFirstLine
        val lines = body.split('\n').size
        return ParsedCodeBlock(
            id = id,
            language = language.lowercase(),
            filePathHint = resolvedPath,
            code = body,
            lineCount = lines
        )
    }

    private fun parseGitDiffHeader(line: String): Pair<String, String>? {
        val rest = line.removePrefix("diff --git ").trim()
        val parts = rest.split(" ")
        if (parts.size >= 2) {
            val left = parts[0]
            val right = parts[1]
            return left to right
        }
        return null
    }

    private fun cleanDiffPath(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "/dev/null") return raw
        return when {
            raw.startsWith("a/") || raw.startsWith("b/") -> raw.substring(2)
            else -> raw
        }
    }
}
