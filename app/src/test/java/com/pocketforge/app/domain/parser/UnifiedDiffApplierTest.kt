package com.pocketforge.app.domain.parser

import com.pocketforge.app.domain.model.ApplyDiffResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedDiffApplierTest {

    @Test
    fun `applies unified diff cleanly including fuzzy offset`() {
        val original = """
            // extra header line 1
            // extra header line 2
            package com.demo

            fun calc(x: Int): Int {
                val base = 10
                return x + base
            }
        """.trimIndent() + "\n"

        // Line numbers shifted by 2 compared to original, testing fuzzy matching
        val patch = """
            --- a/Calc.kt
            +++ b/Calc.kt
            @@ -3,4 +3,5 @@
             fun calc(x: Int): Int {
            -    val base = 10
            -    return x + base
            +    val base = 20
            +    val bonus = 5
            +    return x + base + bonus
             }
        """.trimIndent()

        val parsed = DiffAndCodeParser.parseUnifiedDiff(patch).single()
        val result = UnifiedDiffApplier.apply(original, parsed)

        assertTrue(result is ApplyDiffResult.Success)
        val success = result as ApplyDiffResult.Success
        assertEquals(1, success.hunksApplied)
        assertTrue(success.patchedContent.contains("val bonus = 5"))
        assertTrue(success.patchedContent.contains("return x + base + bonus"))
    }

    @Test
    fun `returns failure when hunk context mismatches`() {
        val original = "fun hello() = 1\n"
        val patch = """
            --- a/Hello.kt
            +++ b/Hello.kt
            @@ -1,1 +1,1 @@
            -fun nonexistent() = 99
            +fun replacement() = 2
        """.trimIndent()

        val parsed = DiffAndCodeParser.parseUnifiedDiff(patch).single()
        val result = UnifiedDiffApplier.apply(original, parsed)

        assertTrue(result is ApplyDiffResult.Failure)
    }

    @Test
    fun `creates unified diff from before and after content`() {
        val before = "line1\nline2\nline3\n"
        val after = "line1\nline2_updated\nline3\n"
        val unified = UnifiedDiffApplier.createUnifiedDiff("notes.txt", before, after)

        assertTrue(unified.contains("--- a/notes.txt"))
        assertTrue(unified.contains("+++ b/notes.txt"))
        assertTrue(unified.contains("-line2"))
        assertTrue(unified.contains("+line2_updated"))
    }
}
