package org.jetbrains.kotlinx.dataframe.io

import io.kotest.matchers.shouldBe
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.io.JSON.TypeClashTactic.ANY_COLUMNS
import org.jetbrains.kotlinx.dataframe.io.JSON.TypeClashTactic.ARRAY_AND_VALUE_COLUMNS
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.test.Test

class JsonStringDeduplicationTest {

    private val values = List(1000) { listOf("a", "bb", null, "ccc")[it % 4] }

    private fun distinctInstances(values: Iterable<Any?>): Int =
        Collections.newSetFromMap(IdentityHashMap<Any?, Boolean>()).apply { addAll(values) }.size

    @Test
    fun `equal strings in objects are read as the same instance`() {
        val json = values.joinToString(",", "[", "]") { """{"s": ${if (it == null) "null" else "\"$it\""}}""" }
        for (typeClashTactic in listOf(ARRAY_AND_VALUE_COLUMNS, ANY_COLUMNS)) {
            val column = DataFrame.readJsonStr(json, typeClashTactic = typeClashTactic)["s"]
            column.toList() shouldBe values
            distinctInstances(column.toList()) shouldBe 4 // "a", "bb", null, "ccc"
        }
    }

    @Test
    fun `equal strings in an array are read as the same instance`() {
        val json = values.joinToString(",", "[", "]") { if (it == null) "null" else "\"$it\"" }
        for (typeClashTactic in listOf(ARRAY_AND_VALUE_COLUMNS, ANY_COLUMNS)) {
            val column = DataFrame.readJsonStr(json, typeClashTactic = typeClashTactic)["value"]
            column.toList() shouldBe values
            distinctInstances(column.toList()) shouldBe 4
        }
    }

    @Test
    fun `equal strings in an array of strings and arrays are read as the same instance`() {
        // a column of type Any?, not guessed from the values
        val json = (values.map { if (it == null) "null" else "\"$it\"" } + "[1]").joinToString(",", "[", "]")
        val strings = DataFrame.readJsonStr(json, typeClashTactic = ANY_COLUMNS)["value"].toList().take(values.size)
        strings shouldBe values
        distinctInstances(strings) shouldBe 4
    }
}
