package org.jetbrains.kotlinx.dataframe.impl.columns

import io.kotest.matchers.shouldBe
import org.jetbrains.kotlinx.dataframe.AnyCol
import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.aggregate
import org.jetbrains.kotlinx.dataframe.api.asColumnGroup
import org.jetbrains.kotlinx.dataframe.api.columnOf
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.filter
import org.jetbrains.kotlinx.dataframe.api.groupBy
import org.jetbrains.kotlinx.dataframe.api.mean
import org.jetbrains.kotlinx.dataframe.api.named
import org.jetbrains.kotlinx.dataframe.api.sum
import org.jetbrains.kotlinx.dataframe.columns.ColumnGroup
import org.jetbrains.kotlinx.dataframe.kind
import org.junit.Test
import kotlin.reflect.typeOf

class LazyGroupColumnsTest {

    // groups by "key": 1 -> rows 0, 2, 5; 2 -> rows 1, 4; 3 -> row 3
    private val df = dataFrameOf(
        columnOf(1, 2, 1, 3, 2, 1) named "key",
        // nulls in groups 1 and 2, not in 3
        columnOf(1, null, 3, 4, 5, null) named "int",
        columnOf("a", "b", null, "d", "e", "f") named "string",
        // a group without nulls gets a frame column, the others a value column
        DataColumn.createValueColumn(
            name = "frame",
            values = listOf(dataFrameOf("x")(1), null, dataFrameOf("x")(3), dataFrameOf("x")(4), null, null),
            type = typeOf<AnyFrame?>(),
        ),
        dataFrameOf(
            columnOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0) named "double",
            columnOf('a', 'b', 'c', null, 'e', 'f') named "char",
        ).asColumnGroup("group"),
    )

    @Test
    fun `groups have the same columns as filtering the rows of each key`() {
        val groups = df.groupBy("key").groups.toList()
        groups.size shouldBe 3
        for (group in groups) {
            val key = group["key"][0]
            val expected = df.filter { it["key"] == key }
            group shouldBe expected
            group.columnsAtAnyDepth().map { it.kind() } shouldBe expected.columnsAtAnyDepth().map { it.kind() }
        }
    }

    @Test
    fun `group columns are only computed when used`() {
        val groupBy = df.groupBy("key")
        val groups = groupBy.groups.toList()
        groups.forEach { group ->
            for (column in listOf("key", "int", "string")) group.hasValues(column) shouldBe false
            group.getColumnGroup("group").hasValues("double") shouldBe false
        }

        groupBy.mean("int") shouldBe dataFrameOf(columnOf(1, 2, 3) named "key", columnOf(2.0, 5.0, 4.0) named "int")
        groups.forEach { group ->
            group.hasValues("int") shouldBe true
            group.hasValues("string") shouldBe false
        }

        groupBy.aggregate { sum { "group"["double"]<Double>() } into "sum" } shouldBe
            dataFrameOf(columnOf(1, 2, 3) named "key", columnOf(10.0, 7.0, 4.0) named "sum")
        groups.forEach { group ->
            group.getColumnGroup("group").hasValues("double") shouldBe true
            group.getColumnGroup("group").hasValues("char") shouldBe false
            group.hasValues("string") shouldBe false
        }
    }

    private fun AnyFrame.columnsAtAnyDepth(): List<AnyCol> =
        columns().flatMap { if (it is ColumnGroup<*>) listOf(it) + it.columnsAtAnyDepth() else listOf(it) }

    private fun AnyFrame.hasValues(column: String): Boolean = (this[column] as DataColumnImpl<*>).hasValues

    private fun AnyFrame.getColumnGroup(column: String): AnyFrame = this[column] as ColumnGroup<*>
}
