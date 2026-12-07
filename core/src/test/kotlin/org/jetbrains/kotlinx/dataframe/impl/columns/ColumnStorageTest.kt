package org.jetbrains.kotlinx.dataframe.impl.columns

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.columnOf
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.filter
import org.jetbrains.kotlinx.dataframe.api.groupBy
import org.jetbrains.kotlinx.dataframe.api.map
import org.jetbrains.kotlinx.dataframe.api.named
import org.jetbrains.kotlinx.dataframe.api.sortBy
import org.jetbrains.kotlinx.dataframe.api.take
import org.jetbrains.kotlinx.dataframe.columns.ColumnKind
import org.junit.Test
import kotlin.reflect.typeOf

class ColumnStorageTest {

    @Test
    fun `non-nullable primitive columns are stored in primitive arrays`() {
        columnOf(1, 2, 3).values().shouldBeInstanceOf<IntColumnStorage>()
        columnOf(1L, 2L).values().shouldBeInstanceOf<LongColumnStorage>()
        columnOf(1.0, 2.0).values().shouldBeInstanceOf<DoubleColumnStorage>()
        columnOf(1.0f, 2.0f).values().shouldBeInstanceOf<FloatColumnStorage>()
        columnOf(1.toShort(), 2.toShort()).values().shouldBeInstanceOf<ShortColumnStorage>()
        columnOf(1.toByte(), 2.toByte()).values().shouldBeInstanceOf<ByteColumnStorage>()
        columnOf('a', 'b').values().shouldBeInstanceOf<CharColumnStorage>()
        columnOf(true, false).values().shouldBeInstanceOf<BooleanColumnStorage>()
    }

    @Test
    fun `nullable and non-primitive columns are stored in object arrays`() {
        val nullable = columnOf(1, null, 3)
        nullable.values().shouldBeInstanceOf<ObjectColumnStorage<*>>()
        nullable.values() shouldBe listOf(1, null, 3)

        columnOf("a", "b").values().shouldBeInstanceOf<ObjectColumnStorage<*>>()
        columnOf<Number>(1, 2.0).values().shouldBeInstanceOf<ObjectColumnStorage<*>>()
    }

    @Test
    fun `values not matching a primitive column type fall back to object storage`() {
        // Column types are only validated in debug mode, so the storage must not trust the type
        val storage = listOf<Any>(1L, 2L).toColumnStorage(typeOf<Int>())
        storage.shouldBeInstanceOf<ObjectColumnStorage<*>>()
        storage shouldBe listOf(1L, 2L)
    }

    @Test
    fun `primitive storage behaves like a list of boxed values`() {
        val values = columnOf(3, 1, 2).values() as List<Int>
        values shouldBe listOf(3, 1, 2)
        values.hashCode() shouldBe listOf(3, 1, 2).hashCode()
        values.contains(1) shouldBe true
        values.indexOf(2) shouldBe 2
        values.subList(1, 3) shouldBe listOf(1, 2)
        shouldThrow<IndexOutOfBoundsException> { values[3] }
    }

    @Test
    fun `storage is shared between columns with the same values`() {
        val col = columnOf(1, 2, 3)
        col.rename("b").values() shouldBeSameInstanceAs col.values()
        DataColumn.createValueColumn("c", col.values() as List<Int>, typeOf<Int>()).values() shouldBeSameInstanceAs
            col.values()
    }

    @Test
    fun `storage cannot be mutated, not even after a downcast`() {
        shouldThrow<ClassCastException> { columnOf(1, 2).values() as MutableList<Int> }
        // what Java code sees: a plain java.util.List
        val values: MutableList<Int> = erasedCast(columnOf(1, 2).values())
        shouldThrow<UnsupportedOperationException> { values.add(3) }
        shouldThrow<UnsupportedOperationException> { values[0] = 3 }
        shouldThrow<UnsupportedOperationException> { values.removeAt(0) }
        values shouldBe listOf(1, 2)
    }

    @Test
    fun `column doesn't change when the list it was created from is mutated`() {
        val source = mutableListOf(1, 2)
        val col = DataColumn.createValueColumn("a", source, typeOf<Int>())
        source.add(3)
        source[0] = 10
        col.values() shouldBe listOf(1, 2)
        col.size() shouldBe 2
    }

    @Test
    fun `slicing keeps primitive storage`() {
        val col = columnOf(1, 2, 3, 4)
        col[1..2].values().shouldBeInstanceOf<IntColumnStorage>()
        col[1..2].values() shouldBe listOf(2, 3)
        col[listOf(3, 0)].values() shouldBe listOf(4, 1)
        col[listOf(3, 0)].values().shouldBeInstanceOf<IntColumnStorage>()
        col[IntRange.EMPTY].values() shouldBe emptyList()
        col.map { it * 2 }.values().shouldBeInstanceOf<IntColumnStorage>()

        shouldThrow<IndexOutOfBoundsException> { col[2..4] }
        shouldThrow<IndexOutOfBoundsException> { col[listOf(4)] }
    }

    @Test
    fun `row operations keep the values and types of columns`() {
        val df = dataFrameOf("a", "b")(3, null, 1, "x", 2, "y")
        val sorted = df.sortBy("a")
        sorted["a"].values() shouldBe listOf(1, 2, 3)
        sorted["a"].values().shouldBeInstanceOf<IntColumnStorage>()
        sorted["b"].values() shouldBe listOf("x", "y", null)

        // removing all nulls of a nullable column still makes its type non-nullable
        val filtered = df.filter { it["b"] != null }
        filtered["b"].type() shouldBe typeOf<String>()
        filtered["b"].values() shouldBe listOf("x", "y")

        df.take(0)["a"].values() shouldBe emptyList()
    }

    @Test
    fun `groupBy slices the storage of each group`() {
        val df = dataFrameOf(
            columnOf("a", "b", "a") named "key",
            columnOf(1, 2, 3) named "int",
            columnOf(null, "x", "y") named "nullable",
            DataColumn.createValueColumn(
                name = "frame",
                values = listOf(null, dataFrameOf("x")(1), dataFrameOf("x")(2)),
                type = typeOf<AnyFrame?>(),
            ),
        )
        val groups = df.groupBy("key").groups.toList()
        val (a, b) = groups

        a["int"].values() shouldBe listOf(1, 3)
        a["int"].values().shouldBeInstanceOf<IntColumnStorage>()
        b["int"].values() shouldBe listOf(2)

        // a group without nulls gets a non-nullable type
        a["nullable"].type() shouldBe typeOf<String?>()
        b["nullable"].type() shouldBe typeOf<String>()

        // a group without nulls of a nullable DataFrame column becomes a FrameColumn
        a["frame"].kind() shouldBe ColumnKind.Value
        b["frame"].kind() shouldBe ColumnKind.Frame
    }

    // compiles to a plain `checkcast`, like a cast in Java, bypassing Kotlin's read-only collection check
    @Suppress("UNCHECKED_CAST")
    private fun <T> erasedCast(value: Any): T = value as T
}
