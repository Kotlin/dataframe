package org.jetbrains.kotlinx.dataframe.impl.columns

import com.danrusu.pods4k.immutableArrays.ImmutableIntArray
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.add
import org.jetbrains.kotlinx.dataframe.api.columnOf
import org.jetbrains.kotlinx.dataframe.api.convert
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.filter
import org.jetbrains.kotlinx.dataframe.api.groupBy
import org.jetbrains.kotlinx.dataframe.api.map
import org.jetbrains.kotlinx.dataframe.api.named
import org.jetbrains.kotlinx.dataframe.api.prev
import org.jetbrains.kotlinx.dataframe.api.sortBy
import org.jetbrains.kotlinx.dataframe.api.take
import org.jetbrains.kotlinx.dataframe.api.update
import org.jetbrains.kotlinx.dataframe.api.with
import org.jetbrains.kotlinx.dataframe.columns.ColumnKind
import org.jetbrains.kotlinx.dataframe.impl.api.createComparator
import org.junit.Test
import java.util.BitSet
import kotlin.reflect.typeOf

class ColumnStorageTest {

    @Test
    fun `primitive columns are stored in primitive arrays`() {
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
    fun `nullable primitive columns are stored in primitive arrays with a null mask`() {
        val nullable = columnOf(1, null, 3)
        nullable.values().shouldBeInstanceOf<IntColumnStorage>()
        nullable.values() shouldBe listOf(1, null, 3)
        nullable.storage().hasNulls() shouldBe true
        nullable.storage().isNull(1) shouldBe true
        nullable.storage().isNull(0) shouldBe false
        nullable.hasNulls() shouldBe true
        nullable.type() shouldBe typeOf<Int?>()

        columnOf(true, null).values().shouldBeInstanceOf<BooleanColumnStorage>()
        columnOf(true, null).values() shouldBe listOf(true, null)
        columnOf(null, 'a').values().shouldBeInstanceOf<CharColumnStorage>()
        columnOf(1.0, null).values().shouldBeInstanceOf<DoubleColumnStorage>()
        DataColumn.createValueColumn("a", listOf(null, 1L), typeOf<Long?>()).values()
            .shouldBeInstanceOf<LongColumnStorage>()
        // nothing to tell the primitive type from
        DataColumn.createValueColumn("a", listOf(null, null), typeOf<Int?>()).values() shouldBe listOf(null, null)
    }

    @Test
    fun `nullable primitive storage behaves like a list with nulls`() {
        val values = columnOf(null, 2, null, 4).values() as List<Int?>
        values shouldBe listOf(null, 2, null, 4)
        values.hashCode() shouldBe listOf(null, 2, null, 4).hashCode()
        values.indexOf(null) shouldBe 0
        values.lastIndexOf(null) shouldBe 2
        values.contains(0) shouldBe false // the placeholder of a null value is not a value
        values.filterNotNull() shouldBe listOf(2, 4)
        shouldThrow<IndexOutOfBoundsException> { values[4] }
        shouldThrow<IndexOutOfBoundsException> { values[-1] }
    }

    @Test
    fun `slicing nullable primitive storage keeps the null mask in place`() {
        val values = (0..<200).map { if (it % 3 == 0) null else it }
        val col = DataColumn.createValueColumn("a", values, typeOf<Int?>())
        col.values().shouldBeInstanceOf<IntColumnStorage>()

        val range = col[60..140]
        range.values().shouldBeInstanceOf<IntColumnStorage>()
        range.values() shouldBe values.subList(60, 141)

        val indices = listOf(199, 0, 130, 64, 63)
        col[indices].values() shouldBe indices.map { values[it] }

        // without nulls, the slice gets a non-nullable type and no mask
        val withoutNulls = col[listOf(1, 2, 4)]
        withoutNulls.values().shouldBeInstanceOf<IntColumnStorage>()
        withoutNulls.storage().hasNulls() shouldBe false
        withoutNulls.type() shouldBe typeOf<Int>()

        val df = dataFrameOf(col named "a", columnOf(*Array(200) { it % 2 }) named "key")
        val (even, odd) = df.groupBy("key").groups.toList()
        even["a"].values().shouldBeInstanceOf<IntColumnStorage>()
        even["a"].values() shouldBe values.filterIndexed { i, _ -> i % 2 == 0 }
        odd["a"].values() shouldBe values.filterIndexed { i, _ -> i % 2 == 1 }
        df.sortBy("a")["a"].values() shouldBe values.sortedWith(nullsFirst(naturalOrder())) // nulls first by default
    }

    @Test
    fun `null mask tracks the positions and count of nulls`() {
        val builder = NullMask.Builder()
        builder.build(10) shouldBe null
        builder.setNull(0)
        builder.setNull(64)
        builder.setNull(64)
        builder.setNull(129)
        val mask = builder.build(130)!!
        mask.size shouldBe 130
        mask.nullCount shouldBe 3
        (0..<130).filter { mask[it] } shouldBe listOf(0, 64, 129)
        shouldThrow<IndexOutOfBoundsException> { mask[130] }
        shouldThrow<IndexOutOfBoundsException> { mask[-1] }

        // building for fewer values drops the nulls past them
        builder.build(64)!!.nullCount shouldBe 1
        builder.build(65)!!.nullCount shouldBe 2

        NullMask.of(BitSet(), 3) shouldBe null
        NullMask.of(BitSet().apply { set(5) }, 3) shouldBe null
        NullMask.of(BitSet().apply { set(1) }, 3)!!.nullCount shouldBe 1

        shouldThrow<IllegalArgumentException> { IntColumnStorage(ImmutableIntArray(2) { it }, mask) }
    }

    @Test
    fun `non-primitive columns are stored in object arrays`() {
        columnOf("a", null).values().shouldBeInstanceOf<ObjectColumnStorage<*>>()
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

    @Test
    fun `nulls are tracked when the storage is created, not searched for`() {
        val storage = listOf(1, null, 3).toColumnStorage(typeOf<Int?>())
        storage.hasNulls() shouldBe true
        storage.slice(listOf(0, 2)).hasNulls() shouldBe false
        storage.slice(1..1).hasNulls() shouldBe true
        listOf("a", "b").toColumnStorage(typeOf<String>()).hasNulls() shouldBe false
        emptyColumnStorage<Int?>().hasNulls() shouldBe false
    }

    @Test
    fun `builder keeps values of one primitive type unboxed`() {
        val ints = buildColumnStorage<Int>(2) {
            addInt(1)
            add(2)
            addInt(3)
        }
        ints.shouldBeInstanceOf<IntColumnStorage>()
        ints shouldBe listOf(1, 2, 3)

        listOf(1.0, 2.0).mapToColumnStorage { it * 2 }.shouldBeInstanceOf<DoubleColumnStorage>()
        listOf(true).mapToColumnStorage { !it }.shouldBeInstanceOf<BooleanColumnStorage>()
        listOf('a').mapToColumnStorage { it }.shouldBeInstanceOf<CharColumnStorage>()
        buildColumnStorage<Long>(0) { addLong(1L) }.shouldBeInstanceOf<LongColumnStorage>()
        buildColumnStorage<Float>(0) { addFloat(1f) }.shouldBeInstanceOf<FloatColumnStorage>()
        buildColumnStorage<Short>(0) { addShort(1) }.shouldBeInstanceOf<ShortColumnStorage>()
        buildColumnStorage<Byte>(0) { addByte(1) }.shouldBeInstanceOf<ByteColumnStorage>()
        buildColumnStorage<Int>(0) { }.shouldBe(emptyList())
    }

    @Test
    fun `builder keeps nullable primitive values unboxed`() {
        val withNull = buildColumnStorage<Int?>(1) {
            addInt(1)
            addNull()
            add(null)
            addInt(4)
        }
        withNull.shouldBeInstanceOf<IntColumnStorage>()
        withNull shouldBe listOf(1, null, null, 4)
        withNull.hasNulls() shouldBe true

        val startingWithNulls = buildColumnStorage<Double?>(1) {
            addNull()
            addNull()
            addDouble(3.0)
        }
        startingWithNulls.shouldBeInstanceOf<DoubleColumnStorage>()
        startingWithNulls shouldBe listOf(null, null, 3.0)

        val onlyNulls = buildColumnStorage<Int?>(1) {
            addNull()
            addNull()
        }
        onlyNulls shouldBe listOf(null, null)
        onlyNulls.hasNulls() shouldBe true
    }

    @Test
    fun `builder switches to references at a value of another type`() {
        val withNull = buildColumnStorage<Any?>(1) {
            addNull()
            addInt(2)
            addNull()
            add("x")
        }
        withNull.shouldBeInstanceOf<ObjectColumnStorage<*>>()
        withNull shouldBe listOf(null, 2, null, "x")
        withNull.hasNulls() shouldBe true

        val nullThenObject = buildColumnStorage<String?>(1) {
            addNull()
            add("a")
        }
        nullThenObject.shouldBeInstanceOf<ObjectColumnStorage<*>>()
        nullThenObject shouldBe listOf(null, "a")

        val mixed = buildColumnStorage<Number>(1) {
            addInt(1)
            addLong(2L)
            addDouble(3.0)
        }
        mixed.shouldBeInstanceOf<ObjectColumnStorage<*>>()
        mixed shouldBe listOf<Number>(1, 2L, 3.0)
        mixed.hasNulls() shouldBe false

        listOf("a", "b").mapToColumnStorage { it }.shouldBeInstanceOf<ObjectColumnStorage<*>>()
    }

    @Test
    fun `builder can continue after building`() {
        val builder = ColumnStorageBuilder<Int?>()
        builder.addInt(1)
        val first = builder.build()
        builder.addNull()
        val second = builder.build()

        builder.addInt(3)
        val third = builder.build()

        first shouldBe listOf(1)
        first.hasNulls() shouldBe false
        second shouldBe listOf(1, null)
        second.hasNulls() shouldBe true
        third shouldBe listOf(1, null, 3)
        third.shouldBeInstanceOf<IntColumnStorage>()
        builder.size shouldBe 3
    }

    @Test
    fun `builder shows the values added so far as a list`() {
        val sequences: List<List<Any?>> = listOf(
            listOf(1, null, 3, null),
            listOf(null, null, 3.0, Double.NaN),
            listOf(null, 2, null, "x", 5),
            listOf(null, null),
            listOf("a", null, "c"),
            List(100) { if (it % 3 == 0) null else it.toLong() },
            List(100) { if (it == 70) "x" else it },
        )
        // the list from before adding values, and the list from halfway, which starts with the values added before
        for (values in sequences) {
            for (listFrom in listOf(0, values.size / 2)) {
                val builder = ColumnStorageBuilder<Any?>(1)
                var list: List<Any?>? = null
                values.forEachIndexed { index, value ->
                    if (index == listFrom) list = builder.asList()
                    when (value) {
                        is Int -> builder.addInt(value)
                        is Double -> builder.addDouble(value)
                        null -> if (index % 2 == 0) builder.addNull() else builder.add(null)
                        else -> builder.add(value)
                    }
                    // boxed `equals`, as kotest compares `NaN` to `NaN` as different
                    if (index >= listFrom) {
                        (list!! == values.take(index + 1)) shouldBe true
                        (list!![index] == value) shouldBe true
                    }
                }
                shouldThrow<IndexOutOfBoundsException> { list!![values.size] }
                (builder.build() == values) shouldBe true
            }
        }
    }

    @Test
    fun `new values of earlier rows can be read while computing a column`() {
        val df = dataFrameOf(columnOf(1, 2, null, 4, 5) named "a")
        val expected = listOf(1, 3, 3, 7, 12)

        df.add("total") { ("a"<Int?>() ?: 0) + (prev()?.newValue<Int>() ?: 0) }["total"].toList() shouldBe expected
        df.update("a").with { (it as Int? ?: 0) + (prev()?.newValue<Int>() ?: 0) }["a"].toList() shouldBe expected
        df.convert("a").with { (it as Int? ?: 0) + (prev()?.newValue<Int>() ?: 0) }["a"].toList() shouldBe expected
        // the values switch from primitives to references, and back to the earlier values
        df.add("mixed") { if (index() == 3) "x" else prev()?.newValue<Any?>() ?: index() }["mixed"].toList() shouldBe
            listOf(0, 0, 0, "x", "x")
    }

    @Test
    fun `storage from arrays copies the used part and the nulls`() {
        val values = intArrayOf(1, 2, 3, 4)
        val noNulls = intColumnStorage(values, 3, BitSet())
        noNulls.shouldBeInstanceOf<IntColumnStorage>()
        noNulls shouldBe listOf(1, 2, 3)
        values[0] = 10
        noNulls[0] shouldBe 1

        // a null past the size doesn't count
        intColumnStorage(values, 3, BitSet().apply { set(3) }).hasNulls() shouldBe false

        val withNulls = doubleColumnStorage(doubleArrayOf(1.0, 0.0, 3.0), 3, BitSet().apply { set(1) })
        withNulls.shouldBeInstanceOf<DoubleColumnStorage>()
        withNulls shouldBe listOf(1.0, null, 3.0)
        withNulls.hasNulls() shouldBe true

        val strings = objectColumnStorage(arrayOf("a", "ignored", "c", "unused"), 3, BitSet().apply { set(1) })
        strings shouldBe listOf("a", null, "c")
        strings.hasNulls() shouldBe true
        objectColumnStorage(arrayOf("a"), 1, null).hasNulls() shouldBe false
    }

    @Test
    fun `sorting primitive columns orders like compareTo of the boxed values`() {
        val doubles = listOf(1.0, null, -0.0, Double.NaN, 0.0, -1.0, null, 0.0, Double.NEGATIVE_INFINITY, -0.0, 1.0)
        val columns = listOf(
            doubles,
            doubles.map { it?.toFloat() },
            doubles.map { it?.toInt() },
            doubles.map { it?.toLong() },
            doubles.map { it?.toInt()?.toShort() },
            doubles.map { it?.toInt()?.toByte() },
            doubles.map { it?.let { it > 0 } },
            doubles.map { it?.let { 'a' + it.toInt().coerceIn(-1, 1) + 1 } },
        )
        for (values in columns) {
            val primitive = DataColumn.createByInference("a", values)
            primitive.values().shouldBeInstanceOf<PrimitiveColumnStorage<*>>()
            // the same values in reference storage, compared boxed
            val boxed = DataColumn.createValueColumn("a", values.toObjectStorageForPrimitiveTypes(), primitive.type())
            boxed.values().shouldBeInstanceOf<ObjectColumnStorage<*>>()

            for (nullsLast in listOf(false, true)) {
                // sorting is stable, so the indices also tell whether equal values keep their order
                val expected = values.indices.sortedWith(boxed.createComparator(nullsLast))
                values.indices.sortedWith(primitive.createComparator(nullsLast)) shouldBe expected
                values.indices.sortedWith(primitive.createComparator(nullsLast).reversed()) shouldBe
                    values.indices.sortedWith(boxed.createComparator(nullsLast).reversed())
            }
        }
    }

    private fun DataColumn<*>.storage(): ColumnStorage<*> = values() as ColumnStorage<*>

    // compiles to a plain `checkcast`, like a cast in Java, bypassing Kotlin's read-only collection check
    @Suppress("UNCHECKED_CAST")
    private fun <T> erasedCast(value: Any): T = value as T
}
