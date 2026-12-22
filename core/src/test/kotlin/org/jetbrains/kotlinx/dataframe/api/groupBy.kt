package org.jetbrains.kotlinx.dataframe.api

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.matchers.shouldBe
import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.junit.Test
import kotlin.reflect.typeOf

@Suppress("ktlint:standard:argument-list-wrapping")
class GroupByTests {

    @Test
    fun `groupBy values with nulls`() {
        val df = dataFrameOf(
            "a", "b",
        )(
            1, 1,
            1, null,
            2, null,
            3, 1,
        )

        df.groupBy("a").values { "b" into "c" } shouldBe
            dataFrameOf(
                "a", "c",
            )(
                1, listOf(1, null),
                2, listOf(null),
                3, listOf(1),
            )

        df.groupBy("a").values(dropNA = true) { "b" into "c" } shouldBe
            dataFrameOf(
                "a", "c",
            )(
                1, listOf(1),
                2, emptyList<Int>(),
                3, listOf(1),
            )
    }

    @Test
    fun `aggregate FrameColumns into new column`() {
        val df = dataFrameOf(
            "a", "b", "c",
        )(
            1, 2, 3,
            4, 5, 6,
        )
        val grouped = df.groupBy("a", "b").into("d")

        grouped.groupBy("a").aggregate {
            getColumn("d") into "e"
        }["e"].type() shouldBe typeOf<List<AnyFrame>>()

        grouped.groupBy("a").aggregate {
            getFrameColumn("d") into "e"
        }["e"].type() shouldBe typeOf<List<AnyFrame>>()
    }

    @Test
    fun `into on a group by collects values computed on all rows of each group into lists`() {
        val df = dataFrameOf(
            "city", "age",
        )(
            "London", 30,
            "London", 20,
            "Paris", 25,
        )

        val result = df.groupBy("city").into("ages") { "age"<Int>() }

        // the values of each group in the original row order
        result["city"].toList() shouldBe listOf("London", "Paris")
        result["ages"].toList() shouldBe listOf(listOf(30, 20), listOf(25))
        result["ages"].type() shouldBe typeOf<List<Int>>()
    }

    @Test
    fun `groupBy preserves value rows and group order`() {
        val df = dataFrameOf(
            "key1" to listOf(2, 1, 2, 1, null, null),
            "key2" to listOf("b", "a", "b", "c", "a", "a"),
            "value" to listOf(20, null, 21, 11, 30, null),
            "group" to listOf("existing", "column", "name", "collision", "is", "covered"),
        )

        val singleKey = df.groupBy { cols("key1") }
        singleKey.keys["key1"].toList() shouldBe listOf(2, 1, null)
        singleKey.groups.toList() shouldBe listOf(df[0, 2], df[1, 3], df[4, 5])

        val multipleKeys = df.groupBy { "key1" and "key2" }
        multipleKeys.keys["key1"].toList() shouldBe listOf(2, 1, 1, null)
        multipleKeys.keys["key2"].toList() shouldBe listOf("b", "a", "c", "a")
        multipleKeys.groups.toList() shouldBe listOf(df[0, 2], df[listOf(1)], df[listOf(3)], df[4, 5])

        val noKeys = df.groupBy { none() }
        noKeys.groups.toList() shouldBe listOf(df)
    }

    @Test
    fun `groupBy preserves hierarchical and frame columns`() {
        val nestedFrameColumn = DataColumn.createFrameColumn(
            name = "nestedFrames",
            groups = List(4) { index -> dataFrameOf("nestedInner")(index, index + 1) },
        )
        val topLevelFrameColumn = DataColumn.createFrameColumn(
            name = "frames",
            groups = List(4) { index -> dataFrameOf("inner")(index, index + 1) },
        )
        val df = dataFrameOf(
            "nestedKey" to listOf(1, 2, 1, 2),
            "nestedValue" to listOf("a", "b", "c", "d"),
            "value" to listOf(10, 20, 30, 40),
        ).addAll(nestedFrameColumn)
            .group { "nestedValue" and "nestedFrames" }.into("details")
            .group { "nestedKey" and "details" }.into("nested")
            .addAll(topLevelFrameColumn)

        listOf(false, true).forEach { moveToTop ->
            val grouped = df.groupBy(moveToTop) { it["nested"]["nestedKey"] }
            grouped.groups.toList() shouldBe listOf(df[0, 2], df[1, 3])
            grouped.groups.toList().forEach { it.schema() shouldBe df.schema() }
        }
    }

    @Test
    fun `groupBy handles nullable dataframe value columns`() {
        val frame = dataFrameOf("inner")(1)
        val df = dataFrameOf(
            DataColumn.createValueColumn("key", listOf(1, 2)),
            DataColumn.createValueColumn("frame", listOf(frame, null)),
        ).group { cols("frame") }.into("nested")

        shouldNotThrowAny {
            df.groupBy("key")
        }
    }

    @Test
    fun `groupBy handles empty dataframes`() {
        val df = dataFrameOf(
            "key" to emptyList<Int>(),
            "value" to emptyList<String?>(),
        )

        df.groupBy { cols("key") }.groups.size() shouldBe 0
        df.groupBy { none() }.groups.size() shouldBe 0
    }

    @Test
    fun `groupBy with one unnamed expression column`() {
        val df = dataFrameOf("a", "b")(1, 2)

        listOf(true, false).forEach { moveToTop ->
            df.groupBy(moveToTop) { expr { "a"<Int>() + 1 } }.keys shouldBe dataFrameOf("untitled")(2)
        }
    }

    // Issue #691
    @Test
    fun `groupBy with multiple unnamed expression columns`() {
        val df = dataFrameOf("a", "b")(
            1, 2,
            1, 3,
            1, 2,
        )

        listOf(true, false).forEach { moveToTop ->
            val grouped = df.groupBy(moveToTop) { expr { "a"<Int>() + 1 } and expr { "b"<Int>() - 1 } }

            grouped.keys shouldBe dataFrameOf("untitled", "untitled1")(
                2, 1,
                2, 2,
            )
            grouped.groups.toList() shouldBe listOf(df[0, 2], df[listOf(1)])
            grouped.sum("b") shouldBe dataFrameOf("untitled", "untitled1", "b")(
                2, 1, 4,
                2, 2, 3,
            )
        }
    }

    @Test
    fun `groupBy with named and unnamed expression columns`() {
        val df = dataFrameOf("a", "untitled")(1, 2)

        listOf(true, false).forEach { moveToTop ->
            df.groupBy(moveToTop) {
                expr { "a"<Int>() + 1 } and "a" and expr("c") { "a"<Int>() + 2 } and expr { "a"<Int>() + 3 }
            }.keys shouldBe dataFrameOf("untitled", "a", "c", "untitled1")(2, 1, 3, 4)

            // existing names are never changed
            df.groupBy(moveToTop) {
                expr { "a"<Int>() + 1 } and "untitled" and expr { "a"<Int>() + 3 }
            }.keys shouldBe dataFrameOf("untitled1", "untitled", "untitled2")(2, 2, 4)
        }
    }

    @Test
    fun `groupBy with nested and unnamed columns`() {
        val df = dataFrameOf("a", "b")(1, 2).group("a", "b").into("g")
        val grouped = df.groupBy(moveToTop = false) {
            "g"["a"] and expr { "g"["a"]<Int>() + 1 } and expr { "g"["b"]<Int>() + 1 }
        }

        grouped.keys shouldBe dataFrameOf("a", "untitled", "untitled1")(1, 2, 3).group("a").into("g")
    }

    @Test
    fun `groupBy with unnamed column next to nested columns called untitled`() {
        // the column group is called "untitled"
        dataFrameOf("a")(1).group("a").into("untitled")
            .groupBy(moveToTop = false) { "untitled"["a"] and expr { 2 } }
            .keys shouldBe dataFrameOf("a", "untitled1")(1, 2).group("a").into("untitled")

        // the nested column is called "untitled", which is a different path
        val df = dataFrameOf("untitled")(1).group("untitled").into("g")
        val nestedKeys = df.groupBy(moveToTop = false) { "g"["untitled"] and expr { 2 } }.keys
        nestedKeys.columnNames() shouldBe listOf("g", "untitled")
        nestedKeys["g"]["untitled"][0] shouldBe 1
        nestedKeys["untitled"][0] shouldBe 2

        // moved to the top, both would have the same path
        df.groupBy { "g"["untitled"] and expr { 2 } }.keys shouldBe dataFrameOf("untitled", "untitled1")(1, 2)
    }
}
