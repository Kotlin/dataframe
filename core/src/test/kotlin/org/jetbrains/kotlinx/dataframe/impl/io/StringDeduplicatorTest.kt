package org.jetbrains.kotlinx.dataframe.impl.io

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.kotest.matchers.types.shouldNotBeSameInstanceAs
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorageBuilder
import org.jetbrains.kotlinx.dataframe.impl.columns.IntColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.createDataCollector
import org.junit.Test
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.reflect.typeOf

class StringDeduplicatorTest {

    /** A new instance of [string], as a reader creates for every value. */
    private fun copyOf(string: String): String = String(string.toCharArray())

    private fun distinctInstances(values: Iterable<Any?>): Int =
        Collections.newSetFromMap(IdentityHashMap<Any?, Boolean>()).apply { addAll(values) }.size

    @Test
    fun `equal strings become the first instance`() {
        val deduplicator = StringDeduplicator()
        val a = copyOf("a")
        deduplicator.deduplicate(a) shouldBeSameInstanceAs a
        deduplicator.deduplicate(copyOf("a")) shouldBeSameInstanceAs a
        val b = copyOf("b")
        deduplicator.deduplicate(b) shouldBeSameInstanceAs b
        deduplicator.deduplicate(copyOf("a")) shouldBeSameInstanceAs a
    }

    @Test
    fun `strings are not deduplicated beyond the max number of distinct strings`() {
        val deduplicator = StringDeduplicator()
        val a = deduplicator.deduplicate(copyOf("a"))
        repeat(StringDeduplicator.MAX_DISTINCT_STRINGS_TO_DEDUPLICATE - 1) { deduplicator.deduplicate("s$it") }
        deduplicator.isDeduplicating shouldBe true
        deduplicator.deduplicate(copyOf("a")) shouldBeSameInstanceAs a

        deduplicator.deduplicate("one too many")
        deduplicator.isDeduplicating shouldBe false
        val newA = copyOf("a")
        deduplicator.deduplicate(newA) shouldBeSameInstanceAs newA
        newA shouldNotBeSameInstanceAs a
    }

    @Test
    fun `builder deduplicates strings when asked`() {
        val values = List(1000) { copyOf(listOf("a", "bb", "ccc")[it % 3]) } + null + 1

        val deduplicating = ColumnStorageBuilder<Any?>().deduplicateStrings().apply { addAll(values) }.build()
        deduplicating shouldBe values
        distinctInstances(deduplicating) shouldBe 5 // "a", "bb", "ccc", null, 1

        val plain = ColumnStorageBuilder<Any?>().apply { addAll(values) }.build()
        distinctInstances(plain) shouldBe values.size

        // other values are kept as they are
        ColumnStorageBuilder<Int>().deduplicateStrings().apply { addAll(listOf(1, 2)) }.build()
            .shouldBeInstanceOf<IntColumnStorage>()
    }

    @Test
    fun `data collectors deduplicate strings when asked`() {
        val values = List(100) { copyOf(listOf("a", "bb")[it % 2]) }
        val guessing = createDataCollector(deduplicateStrings = true).apply { values.forEach(::add) }
        distinctInstances(guessing.toColumn("strings").values()) shouldBe 2
        val typed = createDataCollector<String>(type = typeOf<String>(), deduplicateStrings = true)
            .apply { values.forEach(::add) }
        distinctInstances(typed.toColumn("strings").values()) shouldBe 2
        distinctInstances(createDataCollector().apply { values.forEach(::add) }.toColumn("strings").values()) shouldBe
            100
    }
}
