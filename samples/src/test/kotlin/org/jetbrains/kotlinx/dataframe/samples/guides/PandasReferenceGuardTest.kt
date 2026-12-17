package org.jetbrains.kotlinx.dataframe.samples.guides

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.io.File

/**
 * Drift guard for `pandasToKotlinDataFrameReference.md`.
 *
 * The tables of that page are hand-written inline code, so Korro cannot refresh them. This test takes every Kotlin
 * cell of every table and requires it to be, verbatim, one statement of [PandasReferenceCells] - a file the compiler
 * checks. A new or edited cell without a compiled twin turns this test red. Spacing is ignored; the whole statement
 * has to match, so a truncated cell does not pass because a longer statement contains it.
 *
 * A Kotlin column is one whose header starts with `Kotlin DataFrame` or is `Write instead`. Inside it, a code span is
 * a cell when it looks like a call: it starts with `df`, `df1`, `DataFrame.`, `dataFrameOf(` or `for (`. Other spans
 * are words from a note (`by`, `B`, `89.17`) and are skipped. A cell with `...` is a template and is skipped too.
 * A pipe inside a cell must be escaped as `\|`; an unescaped one cuts a code span, and the test fails on it.
 *
 * What this test does NOT look at: the `Notes` column, the prose and the "Rules" section, the Pandas columns, and the
 * left column of the table of names that do not exist. Those are checked by hand, by the cases of
 * `pandas-reference-cases.json` and by [PandasReferenceClaimsTest], or not at all.
 */
class PandasReferenceGuardTest {

    private val root = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private val page = File(root, "docs/StardustDocs/topics/guides/pandasToKotlinDataFrameReference.md")

    private val cellsFile = File(
        root,
        "samples/src/test/kotlin/org/jetbrains/kotlinx/dataframe/samples/guides/PandasReferenceCells.kt",
    )

    private val callLike = Regex("""^(df\d?[.\s\[{]|DataFrame\.|dataFrameOf\(|for \()""")

    private val unescapedPipe = Regex("""(?<!\\)\|""")

    private fun compact(text: String) = text.filterNot { it.isWhitespace() }

    private fun isKotlinColumn(header: String) = header.startsWith("Kotlin DataFrame") || header == "Write instead"

    private fun kotlinCells(lines: List<String> = page.readLines()): List<String> {
        val cells = mutableListOf<String>()
        var kotlinColumns: List<Int>? = null
        for (line in lines) {
            if (!line.startsWith("|")) {
                kotlinColumns = null
                continue
            }
            // A pipe inside a cell is written as `\|`: split only on unescaped pipes, then unescape.
            val parts = line.trim().trim('|').split(unescapedPipe).map { it.trim().replace("\\|", "|") }
            if (parts.all { part -> part.all { it in "-: " } }) continue // the |---|---| line
            val columns = kotlinColumns
            if (columns == null) { // the header line
                kotlinColumns = parts.indices.filter { isKotlinColumn(parts[it]) }
                continue
            }
            for (i in columns) {
                if (i >= parts.size) continue
                // An odd number of backticks means a code span was cut, and its cell would be silently skipped.
                check(parts[i].count { it == '`' } % 2 == 0) { "Unterminated code span in a Kotlin cell: $line" }
                Regex("`([^`]+)`").findAll(parts[i]).map { it.groupValues[1] }.forEach { span ->
                    if (callLike.containsMatchIn(span) && "..." !in span) cells += span
                }
            }
        }
        return cells
    }

    @Test
    fun everyKotlinCellOfTheReferenceIsCompiled() {
        // Only code counts: a cell mentioned in a comment or in KDoc must not "confirm" itself.
        val statements = cellsFile.readLines()
            .map { it.trim() }
            .filterNot { it.isEmpty() || it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
            .map { compact(it) }
            .toSet()
        val cells = kotlinCells()

        // The page has well over this many call-like cells. A parser that quietly finds far fewer is broken,
        // and an empty list would pass the check below.
        cells.size shouldBeGreaterThanOrEqual MINIMUM_CELLS_THE_PARSER_MUST_FIND

        cells.filter { compact(it) !in statements }.distinct().shouldBeEmpty()
    }

    @Test
    fun aKotlinCellWithAnEscapedPipeIsFound() {
        // In a Markdown table a pipe inside a cell is written as `\|`; it must not split the cell.
        val table = listOf(
            "| Pandas | Kotlin DataFrame |",
            "|---|---|",
            "| `df[(df.a > 1) \\| (df.b < 2)]` | `df.filter { a > 1 \\|\\| b < 2 }` |",
        )
        kotlinCells(table) shouldBe listOf("df.filter { a > 1 || b < 2 }")
    }

    @Test
    fun aKotlinCellWithAnUnterminatedCodeSpanFails() {
        // An unescaped pipe inside code cuts the span in two; the guard must not skip such a cell quietly.
        val table = listOf(
            "| Pandas | Kotlin DataFrame |",
            "|---|---|",
            "| `df[(df.a > 1) \\| (df.b < 2)]` | `df.filter { a > 1 || b < 2 }` |",
        )
        shouldThrow<IllegalStateException> { kotlinCells(table) }
    }

    private companion object {
        const val MINIMUM_CELLS_THE_PARSER_MUST_FIND = 60
    }
}
