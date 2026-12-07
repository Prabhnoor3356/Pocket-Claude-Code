package com.pocketforge.app.domain.parser

import com.pocketforge.app.domain.model.ApplyDiffResult
import com.pocketforge.app.domain.model.DiffHunk
import com.pocketforge.app.domain.model.DiffLineType
import com.pocketforge.app.domain.model.FileChangeStatus
import com.pocketforge.app.domain.model.ParsedDiffFile

object UnifiedDiffApplier {

    fun apply(
        originalContent: String,
        diffFile: ParsedDiffFile
    ): ApplyDiffResult {
        if (diffFile.status == FileChangeStatus.DELETED) {
            return ApplyDiffResult.Success(
                targetPath = diffFile.displayPath,
                patchedContent = "",
                hunksApplied = diffFile.hunks.size
            )
        }

        val normalizedOriginal = originalContent.replace("\r\n", "\n")
        val hadTrailingNewline = normalizedOriginal.endsWith("\n")
        val lines = if (normalizedOriginal.isEmpty()) {
            mutableListOf()
        } else {
            val split = normalizedOriginal.split("\n").toMutableList()
            if (hadTrailingNewline && split.isNotEmpty() && split.last().isEmpty()) {
                split.removeAt(split.lastIndex)
            }
            split
        }

        if (diffFile.status == FileChangeStatus.ADDED && lines.isEmpty()) {
            val newLines = mutableListOf<String>()
            for (hunk in diffFile.hunks) {
                for (dl in hunk.lines) {
                    if (dl.type == DiffLineType.ADDITION || dl.type == DiffLineType.CONTEXT) {
                        newLines += dl.content
                    }
                }
            }
            val result = if (newLines.isEmpty()) "" else newLines.joinToString("\n") + "\n"
            return ApplyDiffResult.Success(
                targetPath = diffFile.displayPath,
                patchedContent = result,
                hunksApplied = diffFile.hunks.size
            )
        }

        var cumulativeDelta = 0
        var hunksApplied = 0

        for ((hunkIdx, hunk) in diffFile.hunks.withIndex()) {
            val expectedOldLines = hunk.lines
                .filter { it.type == DiffLineType.CONTEXT || it.type == DiffLineType.DELETION }
                .map { it.content }

            val replacementLines = hunk.lines
                .filter { it.type == DiffLineType.CONTEXT || it.type == DiffLineType.ADDITION }
                .map { it.content }

            val preferredIndex = (hunk.oldStart - 1 + cumulativeDelta).coerceAtLeast(0)
            val matchIndex = findHunkMatchIndex(
                fileLines = lines,
                expectedOldLines = expectedOldLines,
                preferredIndex = preferredIndex
            )

            if (matchIndex == null) {
                return ApplyDiffResult.Failure(
                    reason = "Hunk #${hunkIdx + 1} (${hunk.header}) could not match context lines in ${diffFile.displayPath}."
                )
            }

            // Replace matched range
            for (k in expectedOldLines.indices) {
                if (matchIndex < lines.size) {
                    lines.removeAt(matchIndex)
                }
            }
            lines.addAll(matchIndex, replacementLines)

            cumulativeDelta += (replacementLines.size - expectedOldLines.size)
            hunksApplied++
        }

        val joined = when {
            lines.isEmpty() -> ""
            hadTrailingNewline || originalContent.isEmpty() -> lines.joinToString("\n") + "\n"
            else -> lines.joinToString("\n")
        }

        return ApplyDiffResult.Success(
            targetPath = diffFile.displayPath,
            patchedContent = joined,
            hunksApplied = hunksApplied
        )
    }

    private fun findHunkMatchIndex(
        fileLines: List<String>,
        expectedOldLines: List<String>,
        preferredIndex: Int,
        maxFuzzyOffset: Int = 50
    ): Int? {
        if (expectedOldLines.isEmpty()) {
            return preferredIndex.coerceIn(0, fileLines.size)
        }

        fun matchesAt(start: Int): Boolean {
            if (start < 0 || start + expectedOldLines.size > fileLines.size) return false
            for (i in expectedOldLines.indices) {
                if (fileLines[start + i] != expectedOldLines[i]) return false
            }
            return true
        }

        if (matchesAt(preferredIndex)) return preferredIndex

        for (offset in 1..maxFuzzyOffset) {
            val forward = preferredIndex + offset
            if (matchesAt(forward)) return forward
            val backward = preferredIndex - offset
            if (matchesAt(backward)) return backward
        }

        // Last resort: full scan if unique
        var found: Int? = null
        for (start in 0..(fileLines.size - expectedOldLines.size).coerceAtLeast(0)) {
            if (matchesAt(start)) {
                if (found != null) return null // Ambiguous match
                found = start
            }
        }
        return found
    }

    /**
     * Generates a clean unified diff for reviewing staged local edits vs base GitHub file content.
     */
    fun createUnifiedDiff(
        path: String,
        originalContent: String,
        updatedContent: String
    ): String {
        val oldLines = originalContent.replace("\r\n", "\n").split("\n")
        val newLines = updatedContent.replace("\r\n", "\n").split("\n")

        // Find common prefix and suffix for compact single-hunk diff
        var prefix = 0
        while (prefix < oldLines.size && prefix < newLines.size && oldLines[prefix] == newLines[prefix]) {
            prefix++
        }
        var oldEnd = oldLines.size - 1
        var newEnd = newLines.size - 1
        while (oldEnd >= prefix && newEnd >= prefix && oldLines[oldEnd] == newLines[newEnd]) {
            oldEnd--
            newEnd--
        }

        if (prefix > oldEnd && prefix > newEnd) {
            return ""
        }

        val ctxBefore = (prefix - 3).coerceAtLeast(0)
        val oldCtxAfter = (oldEnd + 3).coerceAtMost(oldLines.size - 1)
        val newCtxAfter = (newEnd + 3).coerceAtMost(newLines.size - 1)

        val oldStart = ctxBefore + 1
        val oldCount = (oldCtxAfter - ctxBefore + 1).coerceAtLeast(0)
        val newStart = ctxBefore + 1
        val newCount = (newCtxAfter - ctxBefore + 1).coerceAtLeast(0)

        return buildString {
            appendLine("--- a/$path")
            appendLine("+++ b/$path")
            appendLine("@@ -$oldStart,$oldCount +$newStart,$newCount @@")
            for (i in ctxBefore until prefix) {
                appendLine(" ${oldLines[i]}")
            }
            for (i in prefix..oldEnd) {
                appendLine("-${oldLines[i]}")
            }
            for (i in prefix..newEnd) {
                appendLine("+${newLines[i]}")
            }
            val trailingStart = oldEnd + 1
            for (i in trailingStart..oldCtxAfter) {
                appendLine(" ${oldLines[i]}")
            }
        }.trimEnd()
    }
}
