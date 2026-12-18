package org.jetbrains.kotlinx.dataframe.impl.api

import org.jetbrains.kotlinx.dataframe.AnyCol
import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.api.ColumnMatch
import org.jetbrains.kotlinx.dataframe.api.JoinColumnsSelector
import org.jetbrains.kotlinx.dataframe.api.JoinDsl
import org.jetbrains.kotlinx.dataframe.api.JoinType
import org.jetbrains.kotlinx.dataframe.api.allowLeftNulls
import org.jetbrains.kotlinx.dataframe.api.allowRightNulls
import org.jetbrains.kotlinx.dataframe.api.getColumnsWithPaths
import org.jetbrains.kotlinx.dataframe.api.indices
import org.jetbrains.kotlinx.dataframe.api.isColumnGroup
import org.jetbrains.kotlinx.dataframe.api.toColumnAccessor
import org.jetbrains.kotlinx.dataframe.api.toDataFrameFromPairs
import org.jetbrains.kotlinx.dataframe.columns.ColumnKind
import org.jetbrains.kotlinx.dataframe.columns.ColumnReference
import org.jetbrains.kotlinx.dataframe.columns.ColumnWithPath
import org.jetbrains.kotlinx.dataframe.columns.ColumnsResolver
import org.jetbrains.kotlinx.dataframe.columns.toColumnSet
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnListImpl
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnsList
import org.jetbrains.kotlinx.dataframe.impl.columns.asAnyFrameColumn
import org.jetbrains.kotlinx.dataframe.impl.columns.buildColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.keyCodes
import org.jetbrains.kotlinx.dataframe.indices
import org.jetbrains.kotlinx.dataframe.kind
import org.jetbrains.kotlinx.dataframe.nrow
import org.jetbrains.kotlinx.dataframe.type
import kotlin.reflect.full.withNullability

internal fun <T> defaultJoinColumns(dataFrames: Iterable<DataFrame<T>>): JoinColumnsSelector<T, T> =
    {
        dataFrames.map { it.columnNames() }
            .fold<List<String>, Set<String>?>(null) { set, names ->
                set?.intersect(names.toSet()) ?: names.toSet()
            }.orEmpty()
            .map { it.toColumnAccessor() }
            .let { ColumnListImpl(it) }
    }

internal fun <C> ColumnsResolver<C>.extractJoinColumns(): List<ColumnMatch<C>> =
    when (this) {
        is ColumnsList -> columns.flatMap { it.extractJoinColumns() }
        is ColumnReference<C> -> listOf(ColumnMatch(this, path().toColumnAccessor() as ColumnReference<C>))
        is ColumnMatch -> listOf(this)
        else -> throw Exception()
    }

internal fun <A, B> DataFrame<A>.joinImpl(
    other: DataFrame<B>,
    joinType: JoinType = JoinType.Inner,
    addNewColumns: Boolean = true,
    selector: JoinColumnsSelector<A, B>?,
): DataFrame<A> {
    val joinColumns = JoinDsl.getColumns(this, other, selector ?: JoinDsl.defaultJoinColumns<A, B>(this, other))

    val leftJoinColumns = getColumnsWithPaths { joinColumns.map { it.left }.toColumnSet() }
    val rightJoinColumns = other.getColumnsWithPaths { joinColumns.map { it.right }.toColumnSet() }

    require(leftJoinColumns.size == rightJoinColumns.size)

    // replace all ColumnGroups in join with nested columns, matching by column path
    val allLeftJoinColumns = mutableListOf<ColumnWithPath<*>>()
    val allRightJoinColumns = mutableListOf<ColumnWithPath<*>>()

    leftJoinColumns.indices.forEach { i ->
        val leftCol = leftJoinColumns[i]
        val rightCol = rightJoinColumns[i]
        if (leftCol.isColumnGroup() && rightCol.isColumnGroup()) {
            val leftColumns = getColumnsWithPaths {
                leftCol.colsAtAnyDepth().filter { !it.isColumnGroup() }
            }
            val rightColumns = other.getColumnsWithPaths {
                rightCol.colsAtAnyDepth().filter { !it.isColumnGroup() }
            }

            val leftPrefixLength = leftCol.path.size
            val rightPrefixLength = rightCol.path.size
            val leftMap = leftColumns.associateBy { it.path.drop(leftPrefixLength) }.toMutableMap()

            rightColumns.forEach { right ->
                val relativePath = right.path.drop(rightPrefixLength)
                val left = leftMap[relativePath]
                if (left == null) {
                    require(selector == null) {
                        "Unable to perform join by column groups `${leftCol.name}` to `${rightCol.name}, because `$relativePath` was not found under `${leftCol.name}` in left DataFrame"
                    }
                } else {
                    allLeftJoinColumns.add(left)
                    allRightJoinColumns.add(right)
                    leftMap.remove(relativePath)
                }
            }
            require(leftMap.isEmpty() || selector == null) {
                "Unable to perform join by column groups `${leftCol.name}` to `${rightCol.name}, because `${leftMap.values.first()}` was not found under `${rightCol.name}` in right DataFrame"
            }
        } else {
            allLeftJoinColumns.add(leftCol)
            allRightJoinColumns.add(rightCol)
        }
    }

    // compute left to right column path mappings
    val pathMapping = allLeftJoinColumns
        .mapIndexed { colNumber, leftCol ->
            leftCol.path to allRightJoinColumns[colNumber].path
        }.toMap()

    // number the join keys of both sides, so rows are matched by comparing numbers,
    // without a list of the key values (and boxing primitive values) per row
    val keyCodes = keyCodes(
        keyColumns = listOf(allLeftJoinColumns.map { it.data }, allRightJoinColumns.map { it.data }),
        rowCounts = listOf(nrow, other.nrow),
    )
    val (leftCodes, rightCodes) = keyCodes.codes

    // the rows of the right dataframe of each key, in order: rightRows[rightRowsStart[key]..<rightRowsStart[key + 1]]
    val rightRowsStart = IntArray(keyCodes.count + 1)
    for (code in rightCodes) rightRowsStart[code + 1]++
    for (code in 0..<keyCodes.count) rightRowsStart[code + 1] += rightRowsStart[code]
    val rightRows = IntArray(other.nrow)
    val filled = rightRowsStart.copyOf(keyCodes.count)
    for (rightRow in rightCodes.indices) rightRows[filled[rightCodes[rightRow]]++] = rightRow

    fun matchCount(leftRow: Int): Int = leftCodes[leftRow].let { rightRowsStart[it + 1] - rightRowsStart[it] }

    // rows of the right dataframe whose key no row of the left dataframe has
    val keyInLeft = BooleanArray(keyCodes.count)
    for (code in leftCodes) keyInLeft[code] = true
    val unmatchedRightRows = if (joinType.allowLeftNulls) {
        rightCodes.indices.filter {
            !keyInLeft[rightCodes[it]]
        }
    } else {
        emptyList()
    }

    // the left and right row of each output row; -1 for none
    var outputRowsCount = unmatchedRightRows.size
    for (leftRow in leftCodes.indices) {
        val matches = matchCount(leftRow)
        outputRowsCount += when {
            matches == 0 -> if (joinType.allowRightNulls) 1 else 0
            joinType == JoinType.Exclude -> 0
            else -> matches
        }
    }
    val leftRowOfOutput = IntArray(outputRowsCount)
    val rightRowOfOutput = IntArray(outputRowsCount)
    var row = 0
    for (leftRow in leftCodes.indices) {
        val code = leftCodes[leftRow]
        val matches = matchCount(leftRow)
        if (matches == 0) {
            if (joinType.allowRightNulls) {
                leftRowOfOutput[row] = leftRow
                rightRowOfOutput[row++] = -1
            }
        } else if (joinType != JoinType.Exclude) {
            for (index in rightRowsStart[code]..<rightRowsStart[code + 1]) {
                leftRowOfOutput[row] = leftRow
                rightRowOfOutput[row++] = rightRows[index]
            }
        }
    }
    for (rightRow in unmatchedRightRows) {
        leftRowOfOutput[row] = -1
        rightRowOfOutput[row++] = rightRow
    }

    val leftColumns = getColumnsWithPaths { colsAtAnyDepth().filter { !it.isColumnGroup() } }

    val rightJoinColumnPaths = allRightJoinColumns.associate { it.path to it.data }

    val newRightColumns =
        if (addNewColumns) {
            other.getColumnsWithPaths {
                colsAtAnyDepth().filter {
                    !it.isColumnGroup() && !rightJoinColumnPaths.contains(it.path)
                }
            }
        } else {
            emptyList()
        }

    // the output columns of the left dataframe take the value of an unmatched right row from its matching join column
    val leftOutputColumns = leftColumns.map { leftColumn ->
        val rightJoinColumn = rightJoinColumnPaths[pathMapping[leftColumn.path()]]
        leftColumn to joinedColumn(leftColumn, leftColumn.data, leftRowOfOutput, rightJoinColumn, rightRowOfOutput)
    }
    val rightOutputColumns = newRightColumns.map { rightColumn ->
        rightColumn to joinedColumn(rightColumn, rightColumn.data, rightRowOfOutput, null, null)
    }

    return (leftOutputColumns + rightOutputColumns).map { (srcColumn, newColumn) -> srcColumn.path to newColumn }
        .toDataFrameFromPairs()
}

/**
 * The output column of [srcColumn] of a join: the value of [source] at each row of [rows], or, where that is -1,
 * of [otherSource] at [otherRows] (if any), else `null`.
 */
private fun joinedColumn(
    srcColumn: ColumnWithPath<*>,
    source: AnyCol,
    rows: IntArray,
    otherSource: AnyCol?,
    otherRows: IntArray?,
): AnyCol {
    val values = source.values()
    return when (srcColumn.kind) {
        ColumnKind.Value -> {
            // every output row has a row of this column: copy them straight into new storage, without boxing
            val storage = if (values is ColumnStorage<*> && rows.none { it < 0 }) {
                values.slice(rows)
            } else {
                buildColumnStorage<Any?>(rows.size) {
                    for (index in rows.indices) {
                        val row = rows[index]
                        add(if (row >= 0) source[row] else otherRows?.let { otherSource?.get(it[index]) })
                    }
                }
            }
            DataColumn.createValueColumn(
                name = srcColumn.name,
                values = storage,
                type = srcColumn.type.withNullability(storage.hasNulls()),
            )
        }

        ColumnKind.Frame -> {
            // rows without a match on the other side have no dataframe, so they get
            // an empty dataframe with the schema of the source column instead of null
            val frameSchema = srcColumn.asAnyFrameColumn().schema
            val emptyFrame by lazy { DataFrame.empty(frameSchema.value) }
            val groups = rows.indices.map { index ->
                val row = rows[index]
                val value = if (row >= 0) source[row] else otherRows?.let { otherSource?.get(it[index]) }
                (value as AnyFrame?) ?: emptyFrame
            }
            DataColumn.createFrameColumn(srcColumn.name, groups, frameSchema)
        }

        ColumnKind.Group -> error("Unexpected ColumnGroup at path ${srcColumn.path}")
    }
}
