package org.jetbrains.kotlinx.dataframe.math

import org.jetbrains.kotlinx.dataframe.impl.columns.DoubleColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.FloatColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.LongColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.NumberColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachDouble
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachLong
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachNonNullIndex
import org.jetbrains.kotlinx.dataframe.impl.columns.isFloatingPoint

// Statistics of the values in number storage (skipping `null`), without boxing them: the fast paths of the
// statistics on sequences in this package, used when aggregating a column (see `Aggregator.columnFastPath`).
// Each gives exactly the same result as its sequence counterpart, for the type of the storage,
// so it does the same arithmetic in the same order: e.g. a sum of Floats is accumulated in a Float.

/** [Sequence.sum] of the values: an [Int] for [Int], [Short], and [Byte] values, else of the type of the values. */
internal fun NumberColumnStorage<*>.sum(skipNaN: Boolean): Number =
    when (this) {
        is DoubleColumnStorage -> {
            var sum = 0.0
            forEachNonNullIndex {
                val value = getDouble(it)
                if (!(skipNaN && value.isNaN())) sum += value
            }
            sum
        }

        is FloatColumnStorage -> {
            var sum = 0.0f
            forEachNonNullIndex {
                val value = getFloat(it)
                if (!(skipNaN && value.isNaN())) sum += value
            }
            sum
        }

        else -> {
            // overflows like a sum of Ints: the lowest 32 bits are the same
            var sum = 0L
            forEachLong { _, value -> sum += value }
            if (this is LongColumnStorage) sum else sum.toInt()
        }
    }

/** [Sequence.mean] of the values, as [Double]s. */
internal fun NumberColumnStorage<*>.mean(skipNaN: Boolean): Double {
    var count = 0
    var sum = 0.0
    forEachDouble { _, value ->
        if (value.isNaN()) {
            if (skipNaN) return@forEachDouble else return Double.NaN
        }
        sum += value
        count++
    }
    return if (count > 0) sum / count else Double.NaN
}

/** [Sequence.std] of the values, as [Double]s. */
internal fun NumberColumnStorage<*>.std(skipNaN: Boolean, ddof: Int): Double =
    basicStatsOrNull(skipNaN)?.std(ddof) ?: Double.NaN

/** [Sequence.calculateBasicStatsOrNull] of the values, as [Double]s. */
internal fun NumberColumnStorage<*>.basicStatsOrNull(skipNaN: Boolean): BasicStats? {
    var count = 0
    var sum = .0
    forEachDouble { _, value ->
        if (value.isNaN()) {
            if (skipNaN) return@forEachDouble else return null
        }
        sum += value
        count++
    }
    val mean = sum / count
    var variance = .0
    forEachDouble { _, value ->
        if (value.isNaN()) return@forEachDouble
        val diff = value - mean
        variance += diff * diff
    }
    return BasicStats(count = count, mean = mean, variance = variance)
}

/** [Sequence.minOrNull] of the values, of the type of the values. */
internal fun NumberColumnStorage<*>.minOrNull(skipNaN: Boolean): Number? =
    indexOfBest(skipNaN) { comparison -> comparison < 0 }.let { if (it == -1) null else this[it] }

/** [Sequence.maxOrNull] of the values, of the type of the values. */
internal fun NumberColumnStorage<*>.maxOrNull(skipNaN: Boolean): Number? =
    indexOfBest(skipNaN) { comparison -> comparison > 0 }.let { if (it == -1) null else this[it] }

/**
 * The index of the best value, or -1 if there is none, like [Sequence.minOrNull] selects it:
 * the first value that [isBetter] than all values before it, given how it compares to the best value so far
 * (by the total order of [compareTo], so `-0.0 < 0.0`).
 * `NaN` is the best value unless [skipNaN], so the last `NaN` is selected; with [skipNaN], `NaN` values are ignored.
 */
private inline fun NumberColumnStorage<*>.indexOfBest(skipNaN: Boolean, isBetter: (comparison: Int) -> Boolean): Int {
    var bestIndex = -1
    if (isFloatingPoint) {
        // Floats compare the same after converting them to Doubles
        var best = 0.0
        forEachDouble { index, value ->
            val isBest = when {
                bestIndex == -1 -> !(skipNaN && value.isNaN())
                value.isNaN() -> !skipNaN
                else -> !best.isNaN() && isBetter(value.compareTo(best))
            }
            if (isBest) {
                bestIndex = index
                best = value
            }
        }
    } else {
        var best = 0L
        forEachLong { index, value ->
            if (bestIndex == -1 || isBetter(value.compareTo(best))) {
                bestIndex = index
                best = value
            }
        }
    }
    return bestIndex
}

/** [Sequence.medianOrNull] of the values: interpolated between [Double]s, like for any primitive numbers. */
internal fun NumberColumnStorage<*>.medianOrNull(skipNaN: Boolean): Double? = quantileOrNull(0.5, skipNaN)

/** [Sequence.percentileOrNull] of the values: interpolated between [Double]s, like for any primitive numbers. */
internal fun NumberColumnStorage<*>.percentileOrNull(percentile: Double, skipNaN: Boolean): Double? {
    if (percentile !in 0.0..100.0) error("Percentile must be in range [0, 100]")
    // percentile of 25.0 means the 25th 100-quantile, so 25 / 100 = 0.25
    return quantileOrNull(percentile / 100.0, skipNaN)
}

/** [Sequence.quantileOrNull] of the values, as [Double]s, with the method used for primitive numbers. */
private fun NumberColumnStorage<*>.quantileOrNull(p: Double, skipNaN: Boolean): Double? {
    if (p !in 0.0..1.0) error("Quantile must be in range [0, 1]")
    val values = DoubleArray(size - (nulls?.nullCount ?: 0))
    var count = 0
    forEachDouble { _, value ->
        when {
            !value.isNaN() -> values[count++] = value

            // propagate NaN if they are not to be skipped
            !skipNaN -> return Double.NaN
        }
    }
    return when (count) {
        0 -> null
        1 -> values[0]
        else -> QuantileEstimationMethod.R8.quantile(p, count) { k -> values.quickSelect(k, count) }
    }
}

