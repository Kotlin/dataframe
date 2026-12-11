package org.jetbrains.kotlinx.dataframe.impl.api

import org.jetbrains.kotlinx.dataframe.ColumnsSelector
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.api.Corr
import org.jetbrains.kotlinx.dataframe.api.asSequence
import org.jetbrains.kotlinx.dataframe.api.cast
import org.jetbrains.kotlinx.dataframe.api.castToNotNullable
import org.jetbrains.kotlinx.dataframe.api.castUnchecked
import org.jetbrains.kotlinx.dataframe.api.convertToDouble
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.getColumnsWithPaths
import org.jetbrains.kotlinx.dataframe.api.isColumnGroup
import org.jetbrains.kotlinx.dataframe.api.isSuitableForCorr
import org.jetbrains.kotlinx.dataframe.api.skipNaNDefault
import org.jetbrains.kotlinx.dataframe.api.toValueColumn
import org.jetbrains.kotlinx.dataframe.columns.ColumnPath
import org.jetbrains.kotlinx.dataframe.columns.ColumnWithPath
import org.jetbrains.kotlinx.dataframe.impl.columns.DoubleColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.numberStorageOrNull
import org.jetbrains.kotlinx.dataframe.indices
import org.jetbrains.kotlinx.dataframe.math.calculateBasicStatsOrNull
import kotlin.math.sqrt

internal fun <T, C, R> Corr<T, C>.corrImpl(otherColumns: ColumnsSelector<T, R>): DataFrame<T> {
    fun <P> List<ColumnWithPath<P>>.unpackColumnGroups() =
        flatMap {
            // extract nested number columns from ColumnGroups
            if (it.isColumnGroup()) {
                val groupPath = it.path
                df.getColumnsWithPaths {
                    groupPath.colsAtAnyDepth().filter { it.isSuitableForCorr() }
                }.map { it.cast() }
            } else {
                listOf(it)
            }
        }

    var cols1 = df.getColumnsWithPaths(columns)
        .filter { it.isColumnGroup() || it.isSuitableForCorr() }

    val cols2 = df.getColumnsWithPaths(otherColumns)
        .filter { it.isColumnGroup() || it.isSuitableForCorr() }
        .unpackColumnGroups()

    val indexColumnName = if (cols1.size == 1 && cols1[0].isColumnGroup()) cols1[0].name else "column"
    cols1 = cols1.unpackColumnGroups()

    val index = cols1.map { it.name }.toValueColumn(indexColumnName)

    val cols = cols1.associateTo(mutableMapOf()) { it.path to it.data.convertToDouble().castToNotNullable() }
    cols2.forEach {
        if (!cols.containsKey(it.path)) {
            cols[it.path] = it.data.convertToDouble().castToNotNullable()
        }
    }

    val stdMeans = cols.mapValues { (_, column) ->
        column.numberStorageOrNull()?.let { listOf(it).calculateBasicStatsOrNull(skipNaNDefault) }
            ?: column.asSequence().calculateBasicStatsOrNull()
    }

    val cache = mutableMapOf<Pair<ColumnPath, ColumnPath>, Double>()

    val newColumns = cols2.map { c2 ->
        val values = cols1.map { c1 ->
            val cachedValue = cache[c2.path to c1.path]
            if (cachedValue != null) {
                cachedValue
            } else {
                val s1 = stdMeans[c1.path]!!
                val s2 = stdMeans[c2.path]!!
                val v1 = cols[c1.path]!!
                val v2 = cols[c2.path]!!
                val res = productOfDeviationsSum(v1, v2, s1.mean, s2.mean) / sqrt(s1.variance * s2.variance)
                cache[c1.path to c2.path] = res
                res
            }
        }
        values.toValueColumn(c2.name)
    }

    return dataFrameOf(listOf(index) + newColumns).castUnchecked()
}

/**
 * The sum of the products of the deviations of the values of [<code>column1</code>][column1] and [<code>column2</code>][column2] from [<code>mean1</code>][mean1] and [<code>mean2</code>][mean2],
 * reading the values unboxed if they're stored in [<code>DoubleColumnStorage</code>][DoubleColumnStorage], in the same order either way.
 */
private fun productOfDeviationsSum(
    column1: DataColumn<Double>,
    column2: DataColumn<Double>,
    mean1: Double,
    mean2: Double,
): Double {
    val values1 = column1.values() as? DoubleColumnStorage
    val values2 = column2.values() as? DoubleColumnStorage
    if (values1 == null || values2 == null || values1.hasNulls() || values2.hasNulls()) {
        return column1.indices.sumOf { (column1[it] - mean1) * (column2[it] - mean2) }
    }
    var sum = 0.0
    for (i in column1.indices) sum += (values1.getDouble(i) - mean1) * (values2.getDouble(i) - mean2)
    return sum
}
