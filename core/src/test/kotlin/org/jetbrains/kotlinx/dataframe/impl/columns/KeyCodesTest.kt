package org.jetbrains.kotlinx.dataframe.impl.columns

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.JoinType
import org.jetbrains.kotlinx.dataframe.api.columnOf
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.groupBy
import org.jetbrains.kotlinx.dataframe.api.join
import org.jetbrains.kotlinx.dataframe.api.named
import org.jetbrains.kotlinx.dataframe.api.toColumn
import org.jetbrains.kotlinx.dataframe.indices
import org.junit.Test
import kotlin.random.Random
import kotlin.reflect.typeOf

/**
 * `groupBy` and `join` match rows by numbering their keys ([keyCodes]) instead of comparing lists of key values:
 * check that they match the same rows as lists of key values in a [LinkedHashMap] would.
 */
class KeyCodesTest {

    private val otherNaN = Double.fromBits(0x7ff8000000000001)

    // 12 rows
    private val keys = dataFrameOf(
        columnOf(1, null, 1, 2, null, 2, 1, Int.MIN_VALUE, Int.MAX_VALUE, 0, 2, 1) named "int",
        columnOf(
            1L shl 40,
            (1L shl 40) + 1,
            1L shl 41,
            0L,
            -1L,
            Long.MIN_VALUE,
            1L shl 40,
            0L,
            null,
            -1L,
            1L,
            1L shl 41,
        )
            named "long",
        columnOf(0.0, -0.0, Double.NaN, otherNaN, 1.5, null, 0.0, -0.0, Double.NaN, 1.5, 2.0, otherNaN) named "double",
        columnOf(0f, -0f, Float.NaN, 1.5f, 1.5f, 0f, null, -0f, Float.NaN, 2f, 2f, 0f) named "float",
        columnOf(true, false, null, true, true, false, false, null, true, false, true, true) named "boolean",
        columnOf('a', 'b', 'a', 'c', 'b', 'a', null, 'c', 'a', 'b', 'c', 'a') named "char",
        columnOf<Short>(1, 2, 1, 3, 2, 1, 3, 2, 1, 3, 2, 1) named "short",
        columnOf<Byte>(1, 1, 2, 2, 3, 3, 1, 1, 2, 2, 3, 3) named "byte",
        columnOf("a", "b", "a", null, "b", "a", "c", "c", null, "a", "b", "a") named "string",
        // equal by equals only if of the same class
        DataColumn.createValueColumn(
            name = "any",
            values = listOf<Any?>(1, 1L, "1", null, 1.0, 1, 1L, "1", null, 1.0, 1, 2),
            type = typeOf<Any?>(),
        ),
    )

    private val keyColumns = keys.columnNames()

    private val keyCombinations =
        keyColumns.map { listOf(it) } +
            keyColumns.zipWithNext { a, b -> listOf(a, b) } +
            listOf(listOf("int", "string", "double"), listOf("boolean", "char", "any"), keyColumns)

    @Test
    fun `groupBy puts the rows with equal keys in a group, in the order the keys first occur`() {
        val df = keys.addRowIndex()
        for (columns in keyCombinations) {
            withClue(columns) {
                df.groupBy(*columns.toTypedArray()).groups.toList().map { it["row"].toList() } shouldBe
                    referenceGroups(df, columns)
            }
        }
    }

    @Test
    fun `groupBy with many distinct keys`() {
        val random = Random(1)
        val longs = List(10_000) { random.nextLong(5_000) shl random.nextInt(40) }
        val df = dataFrameOf(longs.toColumn("long"), List(longs.size) { it % 7 }.toColumn("int")).addRowIndex()
        for (columns in listOf(listOf("long"), listOf("long", "int"))) {
            df.groupBy(*columns.toTypedArray()).groups.toList().map { it["row"].toList() } shouldBe
                referenceGroups(df, columns)
        }
    }

    @Test
    fun `join matches the rows with equal keys, for every join type`() {
        val left = keys.addRowIndex("left")
        val right = keys.reversed().addRowIndex("right")
        for (columns in keyCombinations) {
            for (type in JoinType.entries) {
                withClue("$type join by $columns") {
                    val joined = left.join(right, *columns.toTypedArray(), type = type)
                    val expected = referenceJoin(left, right, columns, type)
                    joined["left"].toList() shouldBe expected.map { (leftRow, _) -> leftRow }
                    if (joined.containsColumn("right")) {
                        joined["right"].toList() shouldBe expected.map { (_, rightRow) -> rightRow }
                    }
                    // the keys of unmatched right rows come from the right dataframe
                    for (column in columns) {
                        joined[column].toList().map { it.exactly() } shouldBe expected.map { (leftRow, rightRow) ->
                            (if (leftRow != null) left[column][leftRow] else right[column][rightRow!!]).exactly()
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `join by key columns of different types matches by equals`() {
        val left = dataFrameOf(columnOf(1, 2, 3) named "key", columnOf(0, 1, 2) named "left")
        val longs = dataFrameOf(columnOf(1L, 2L, 3L) named "key", columnOf(0, 1, 2) named "right")
        val anys = dataFrameOf(
            DataColumn.createValueColumn("key", listOf<Any?>(3, 2L, 1), typeOf<Any?>()),
            columnOf(0, 1, 2) named "right",
        )
        // Int and Long values are never equal
        left.join(longs, "key", type = JoinType.Left)["right"].toList() shouldBe listOf(null, null, null)
        left.join(anys, "key", type = JoinType.Left)["right"].toList() shouldBe listOf(2, null, 0)
        anys.join(left, "key", type = JoinType.Left)["left"].toList() shouldBe listOf(2, null, 0)
    }

    private fun AnyFrame.addRowIndex(name: String = "row"): AnyFrame =
        dataFrameOf(columns() + indices.toList().toColumn(name))

    private fun AnyFrame.reversed(): AnyFrame = this[indices.reversed()]

    /** The bits of a floating-point value, as kotest compares `NaN` to `NaN` as different. */
    private fun Any?.exactly(): Any? =
        when (this) {
            is Double -> toRawBits()
            is Float -> toRawBits()
            else -> this
        }

    private fun AnyFrame.keyOf(row: Int, columns: List<String>): List<Any?> = columns.map { this[it][row] }

    private fun referenceGroups(df: AnyFrame, columns: List<String>): List<List<Int>> {
        val groups = LinkedHashMap<List<Any?>, MutableList<Int>>()
        for (row in df.indices) groups.getOrPut(df.keyOf(row, columns)) { mutableListOf() }.add(row)
        return groups.values.toList()
    }

    /** The left and right row of each output row of a join, by comparing all pairs of rows. */
    private fun referenceJoin(
        left: AnyFrame,
        right: AnyFrame,
        columns: List<String>,
        type: JoinType,
    ): List<Pair<Int?, Int?>> {
        val output = mutableListOf<Pair<Int?, Int?>>()
        for (leftRow in left.indices) {
            val matches = right.indices.filter { right.keyOf(it, columns) == left.keyOf(leftRow, columns) }
            when {
                matches.isEmpty() ->
                    if (type == JoinType.Left || type == JoinType.Full || type == JoinType.Exclude) {
                        output += leftRow to null
                    }

                type == JoinType.Exclude -> Unit

                else -> matches.forEach { output += leftRow to it }
            }
        }
        if (type == JoinType.Right || type == JoinType.Full) {
            for (rightRow in right.indices) {
                if (left.indices.none { left.keyOf(it, columns) == right.keyOf(rightRow, columns) }) {
                    output += null to rightRow
                }
            }
        }
        return output
    }
}
