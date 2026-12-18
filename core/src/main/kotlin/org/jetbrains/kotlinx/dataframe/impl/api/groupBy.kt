package org.jetbrains.kotlinx.dataframe.impl.api

import org.jetbrains.kotlinx.dataframe.AnyCol
import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.ColumnsSelector
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.DataRow
import org.jetbrains.kotlinx.dataframe.api.GroupBy
import org.jetbrains.kotlinx.dataframe.api.GroupedDataRow
import org.jetbrains.kotlinx.dataframe.api.castUnchecked
import org.jetbrains.kotlinx.dataframe.api.getColumnsWithPaths
import org.jetbrains.kotlinx.dataframe.api.pathOf
import org.jetbrains.kotlinx.dataframe.api.schema
import org.jetbrains.kotlinx.dataframe.api.toDataFrame
import org.jetbrains.kotlinx.dataframe.columns.ColumnGroup
import org.jetbrains.kotlinx.dataframe.columns.FrameColumn
import org.jetbrains.kotlinx.dataframe.columns.ValueColumn
import org.jetbrains.kotlinx.dataframe.impl.GroupByImpl
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.ValueColumnImpl
import org.jetbrains.kotlinx.dataframe.impl.isSubtypeOfFrame
import org.jetbrains.kotlinx.dataframe.impl.nameGenerator
import kotlin.reflect.full.isSubtypeOf
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

internal class GroupedDataRowImpl<T, G>(private val row: DataRow<T>, private val frameCol: FrameColumn<G>) :
    GroupedDataRow<T, G>,
    DataRow<T> by row {

    override fun group() = frameCol[row.index()]
}

@PublishedApi
internal fun <T> DataFrame<T>.groupByImpl(moveToTop: Boolean, columns: ColumnsSelector<T, *>): GroupBy<T, T> {
    val nameGenerator = nameGenerator(GroupBy.groupedColumnAccessor.name())
    var keyColumns = getColumnsWithPaths(columns)
    if (!moveToTop) {
        keyColumns = keyColumns.map {
            val currentName = it.name()
            val uniqueName = nameGenerator.addUnique(currentName)
            if (uniqueName != currentName) {
                it.rename(uniqueName)
            } else {
                it
            }
        }
    }
    val keyDataColumns = keyColumns.map { it.data }
    val nRows = rowsCount()
    // Reuse row membership to redistribute every value column in a sequential pass.
    val rowToGroup = IntArray(nRows)
    val groupMap = LinkedHashMap<Any?, Int>()
    if (keyDataColumns.size == 1) {
        val column = keyDataColumns[0]
        for (index in 0 until nRows) {
            rowToGroup[index] = groupMap.getOrPut(column[index]) { groupMap.size }
        }
    } else {
        for (index in 0 until nRows) {
            val key = ArrayList<Any?>(keyDataColumns.size)
            for (column in keyDataColumns) key.add(column[index])
            rowToGroup[index] = groupMap.getOrPut(key) { groupMap.size }
        }
    }

    val nGroups = groupMap.size
    val groups = groupRows(rowToGroup, nGroups)

    val keyIndices = List(nGroups) { groups[it][0] }

    val keyColumnsToInsert = keyColumns.map {
        val column = it[keyIndices]
        val path = if (moveToTop) pathOf(it.name()) else it.path()
        ColumnToInsert(path, column, null)
    }

    val keyColumnsDf = dataFrameOf(keyColumnsToInsert).castUnchecked<T>()

    val groupSizes = IntArray(nGroups) { groups[it].size }
    val groupedColumns: List<ColumnGroupByResult> = columns().map { column ->
        distributeColumnValuesIntoGroups(column, nRows, nGroups, groupSizes, rowToGroup, groups)
    }
    val groupDataFrames: List<DataFrame<T>> = List(nGroups) { groupIndex ->
        groupedColumns.map { it[groupIndex] }.toDataFrame().castUnchecked<T>()
    }

    val groupedColumnName = keyColumnsDf.nameGenerator().addUnique(GroupBy.groupedColumnAccessor.name())
    val groupedColumn = DataColumn.createFrameColumn(
        name = groupedColumnName,
        groups = groupDataFrames,
        schema = lazy { schema() },
    )

    val df = keyColumnsDf + groupedColumn
    return GroupByImpl(df, groupedColumn, columns)
}

internal typealias ColumnGroupByResult = Array<AnyCol>

/** The indices of the rows of each group, in order, given the group of each row: unboxed, unlike a list. */
private fun groupRows(rowToGroup: IntArray, nGroups: Int): Array<IntArray> {
    val groupSizes = IntArray(nGroups)
    for (group in rowToGroup) groupSizes[group]++
    val groups = Array(nGroups) { IntArray(groupSizes[it]) }
    // the number of rows of each group filled in so far
    val filled = IntArray(nGroups)
    for ((row, group) in rowToGroup.withIndex()) groups[group][filled[group]++] = row
    return groups
}

private fun distributeColumnValuesIntoGroups(
    column: AnyCol,
    nRows: Int,
    nGroups: Int,
    groupSizes: IntArray,
    rowToGroup: IntArray,
    groups: Array<IntArray>,
): ColumnGroupByResult =
    when (column) {
        is ValueColumn<*> -> distributeColumnValuesIntoGroups(column, nRows, nGroups, groupSizes, rowToGroup, groups)

        is ColumnGroup<*> -> {
            val childResults: List<ColumnGroupByResult> = column.columns().map { child ->
                distributeColumnValuesIntoGroups(child, nRows, nGroups, groupSizes, rowToGroup, groups)
            }
            Array(nGroups) { groupIndex ->
                DataColumn.createColumnGroup(
                    name = column.name(),
                    df = childResults.map { it[groupIndex] }.toDataFrame(),
                ) as AnyCol
            }
        }

        else -> Array(nGroups) { groupIndex -> column[groups[groupIndex].asList()] }
    }

private fun distributeColumnValuesIntoGroups(
    column: ValueColumn<*>,
    nRows: Int,
    nGroups: Int,
    groupSizes: IntArray,
    rowToGroup: IntArray,
    groups: Array<IntArray>,
): ColumnGroupByResult {
    val type = column.type()
    val canBecomeFrameColumn = type.isSubtypeOfFrame(orNullable = true)
    val nonNullableType = type.withNullability(false)
    val nullableType = type.withNullability(true)

    @Suppress("UNCHECKED_CAST")
    fun createGroupColumn(values: List<Any?>, nullable: Boolean): AnyCol =
        if (!nullable && canBecomeFrameColumn) {
            DataColumn.createFrameColumn(column.name(), values as List<AnyFrame>)
        } else {
            DataColumn.createValueColumn(
                name = column.name(),
                values = values,
                type = if (nullable) nullableType else nonNullableType,
            )
        }

    val values = column.values()

    // Built-in columns: the rows of each group are copied straight into new storage (no boxing, no intermediate
    // list) the first time they're used, so an aggregation only copies the columns it uses.
    // Whether a group has nulls is needed up front, as it decides the type (and kind) of its column.
    if (values is ColumnStorage<*>) {
        val groupHasNulls = BooleanArray(nGroups)
        if (values.hasNulls()) {
            for (row in 0 until nRows) {
                if (values.isNull(row)) groupHasNulls[rowToGroup[row]] = true
            }
        }
        return Array(nGroups) { groupIndex ->
            val rows = groups[groupIndex]
            val nullable = groupHasNulls[groupIndex]
            if (!nullable && canBecomeFrameColumn) {
                createGroupColumn(values.slice(rows), nullable = false)
            } else {
                @Suppress("UNCHECKED_CAST")
                ValueColumnImpl(
                    values = null,
                    name = column.name(),
                    type = if (nullable) nullableType else nonNullableType,
                    computeValues = { values.slice(rows) as ColumnStorage<Any?> },
                    size = rows.size,
                )
            }
        }
    }

    // Other columns: distribute the values over the groups in a single pass
    @Suppress("UNCHECKED_CAST")
    val valueList = values as List<Any?>
    val groupValues = Array<MutableList<Any?>>(nGroups) { ArrayList(groupSizes[it]) }
    val groupNullable = BooleanArray(nGroups)

    for (index in 0 until nRows) {
        val groupIndex = rowToGroup[index]
        val value = valueList[index]
        if (value == null) groupNullable[groupIndex] = true
        groupValues[groupIndex].add(value)
    }

    return Array(nGroups) { groupIndex -> createGroupColumn(groupValues[groupIndex], groupNullable[groupIndex]) }
}
