package com.pocketforge.app.domain.parser

import com.pocketforge.app.domain.model.FileChangeStatus
import com.pocketforge.app.domain.model.SideBySideRowType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiffAndCodeParserTest {

    @Test
    fun `parses markdown with multi-file diff and fenced code block`() {
        val markdown = """
            Here are the requested changes:

            ```diff
            diff --git a/app/src/Main.kt b/app/src/Main.kt
            --- a/app/src/Main.kt
            +++ b/app/src/Main.kt
            @@ -1,4 +1,5 @@
             fun greet() {
            -    println("old")
            +    println("new")
            +    println("extra")
             }
            diff --git a/README.md b/README.md
            new file mode 100644
            --- /dev/null
            +++ b/README.md
            @@ -0,0 +1,2 @@
            +# PocketForge
            +Cloud builds enabled.
            ```

            And here is a helper snippet:

            ```kotlin:app/src/Helper.kt
            package demo

            fun helper(): Int = 42
            ```
        """.trimIndent()

        val artifacts = DiffAndCodeParser.parseMarkdownResponse(markdown, "msg1")

        assertEquals(2, artifacts.diffs.size)
        val firstDiff = artifacts.diffs[0]
        assertEquals("app/src/Main.kt", firstDiff.displayPath)
        assertEquals(FileChangeStatus.MODIFIED, firstDiff.status)
        assertEquals(2, firstDiff.additions)
        assertEquals(1, firstDiff.deletions)

        val secondDiff = artifacts.diffs[1]
        assertEquals("README.md", secondDiff.displayPath)
        assertEquals(FileChangeStatus.ADDED, secondDiff.status)
        assertEquals(2, secondDiff.additions)
        assertEquals(0, secondDiff.deletions)

        assertEquals(1, artifacts.codeBlocks.size)
        val codeBlock = artifacts.codeBlocks[0]
        assertEquals("kotlin", codeBlock.language)
        assertEquals("app/src/Helper.kt", codeBlock.filePathHint)
        assertTrue(codeBlock.code.contains("fun helper()"))
    }

    @Test
    fun `builds aligned side-by-side rows for modifications and insertions`() {
        val raw = """
            --- a/Sample.kt
            +++ b/Sample.kt
            @@ -1,3 +1,4 @@
             val a = 1
            -val b = 2
            +val b = 20
            +val c = 30
             val d = 4
        """.trimIndent()

        val diff = DiffAndCodeParser.parseUnifiedDiff(raw).single()
        val rows = DiffAndCodeParser.buildSideBySideRows(diff.hunks.single())

        assertEquals(SideBySideRowType.HUNK_HEADER, rows[0].type)
        assertEquals(SideBySideRowType.CONTEXT, rows[1].type)
        assertEquals(SideBySideRowType.MODIFIED, rows[2].type)
        assertEquals("val b = 2", rows[2].oldText)
        assertEquals("val b = 20", rows[2].newText)
        assertEquals(SideBySideRowType.ADDED, rows[3].type)
        assertEquals(null, rows[3].oldText)
        assertEquals("val c = 30", rows[3].newText)
        assertEquals(SideBySideRowType.CONTEXT, rows[4].type)
    }
}
