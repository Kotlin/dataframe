@file:Suppress("DuplicatedCode")

package org.jetbrains.kotlinx.dataframe.math

import org.jetbrains.kotlinx.dataframe.api.skipNaNDefault
import org.jetbrains.kotlinx.dataframe.impl.columns.NumberColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachDouble

internal data class BasicStats(val count: Int, val mean: Double, val variance: Double)

/**
 * Creates [<code>BasicStats</code>][BasicStats] instance for [<code>this</code>][this] sequence.
 *
 * This contains the [<code>count</code>][BasicStats.count], [<code>mean</code>][BasicStats.mean], and [<code>variance</code>][BasicStats.variance] and
 * can be used to efficiently calculate the [<code>standard deviation</code>][std].
 */
internal fun Sequence<Double>.calculateBasicStatsOrNull(skipNaN: Boolean = skipNaNDefault): BasicStats? {
    var count = 0
    var sum = .0
    for (element in this) {
        if (element.isNaN()) {
            if (skipNaN) {
                continue
            } else {
                return null
            }
        }
        sum += element
        count++
    }
    val mean = sum / count
    var variance = .0
    for (element in this) {
        if (element.isNaN()) continue
        val diff = element - mean
        variance += diff * diff
    }
    return BasicStats(count = count, mean = mean, variance = variance)
}

/**
 * Fast path of [<code>Sequence.calculateBasicStatsOrNull</code>][Sequence.calculateBasicStatsOrNull] for the values of number storages, as [<code>Double</code>][Double]s:
 * the storages of one or more columns, as if their values were flattened.
 */
internal fun List<NumberColumnStorage<*>>.calculateBasicStatsOrNull(skipNaN: Boolean): BasicStats? {
    var count = 0
    var sum = .0
    forEachDouble { value ->
        if (value.isNaN()) {
            if (skipNaN) return@forEachDouble else return null
        }
        sum += value
        count++
    }
    val mean = sum / count
    var variance = .0
    forEachDouble { value ->
        if (value.isNaN()) return@forEachDouble
        val diff = value - mean
        variance += diff * diff
    }
    return BasicStats(count = count, mean = mean, variance = variance)
}
