package com.pocketforge.app.domain.model

enum class DiffLineType {
    CONTEXT,
    ADDITION,
    DELETION,
    HUNK_HEADER
}

data class DiffLine(
    val type: DiffLineType,
    val content: String,
    val oldLineNumber: Int?,
    val newLineNumber: Int?
)

data class DiffHunk(
    val header: String,
    val oldStart: Int,
    val oldCount: Int,
    val newStart: Int,
    val newCount: Int,
    val lines: List<DiffLine>
)

enum class SideBySideRowType {
    CONTEXT,
    MODIFIED,
    ADDED,
    DELETED,
    HUNK_HEADER
}

data class SideBySideRow(
    val type: SideBySideRowType,
    val oldLineNumber: Int?,
    val oldText: String?,
    val newLineNumber: Int?,
    val newText: String?
)

enum class FileChangeStatus(val label: String) {
    MODIFIED("Modified"),
    ADDED("Added"),
    DELETED("Deleted"),
    RENAMED("Renamed")
}

data class ParsedDiffFile(
    val id: String,
    val oldPath: String,
    val newPath: String,
    val status: FileChangeStatus,
    val hunks: List<DiffHunk>,
    val rawPatch: String,
    val additions: Int,
    val deletions: Int
) {
    val displayPath: String
        get() = when {
            newPath.isNotBlank() && newPath != "/dev/null" -> newPath
            oldPath.isNotBlank() && oldPath != "/dev/null" -> oldPath
            else -> "untitled.diff"
        }
}

data class ParsedCodeBlock(
    val id: String,
    val language: String,
    val filePathHint: String?,
    val code: String,
    val lineCount: Int
)

data class ParsedArtifacts(
    val diffs: List<ParsedDiffFile>,
    val codeBlocks: List<ParsedCodeBlock>
) {
    val isEmpty: Boolean
        get() = diffs.isEmpty() && codeBlocks.isEmpty()
}

enum class DiffViewMode(val label: String) {
    UNIFIED("Unified"),
    SIDE_BY_SIDE("Side-by-Side"),
    CODE_BLOCKS("Code")
}

sealed interface ApplyDiffResult {
    data class Success(
        val targetPath: String,
        val patchedContent: String,
        val hunksApplied: Int
    ) : ApplyDiffResult

    data class Failure(
        val reason: String
    ) : ApplyDiffResult
}
