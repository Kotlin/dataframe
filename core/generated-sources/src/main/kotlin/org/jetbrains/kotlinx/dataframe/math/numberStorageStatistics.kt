package org.jetbrains.kotlinx.dataframe.math

import com.danrusu.pods4k.immutableArrays.ImmutableDoubleArray
import com.danrusu.pods4k.immutableArrays.ImmutableFloatArray
import com.danrusu.pods4k.immutableArrays.ImmutableIntArray
import com.danrusu.pods4k.immutableArrays.ImmutableLongArray
import org.jetbrains.kotlinx.dataframe.impl.columns.DoubleColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.FloatColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.IntColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.LongColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.NullMask
import org.jetbrains.kotlinx.dataframe.impl.columns.NumberColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.PrimitiveColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachDouble
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachLong
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachNonNullIndex
import org.jetbrains.kotlinx.dataframe.impl.columns.isFloatingPoint
import java.util.BitSet

// Statistics of the values in number storage (skipping `null`), without boxing them: the fast paths of the
// statistics on sequences in this package, used when aggregating a column (see `Aggregator.columnFastPath`).
// Each gives exactly the same result as its sequence counterpart, for the type of the storage,
// so it does the same arithmetic in the same order: e.g. a sum of Floats is accumulated in a Float.

/** [<code>Sequence.sum</code>][Sequence.sum] of the values: an [<code>Int</code>][Int] for [<code>Int</code>][Int], [<code>Short</code>][Short], and [<code>Byte</code>][Byte] values, else of the type of the values. */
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

/** [<code>Sequence.mean</code>][Sequence.mean] of the values, as [<code>Double</code>][Double]s. */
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

/** [<code>Sequence.std</code>][Sequence.std] of the values, as [<code>Double</code>][Double]s. */
internal fun NumberColumnStorage<*>.std(skipNaN: Boolean, ddof: Int): Double =
    basicStatsOrNull(skipNaN)?.std(ddof) ?: Double.NaN

/** [<code>Sequence.calculateBasicStatsOrNull</code>][Sequence.calculateBasicStatsOrNull] of the values, as [<code>Double</code>][Double]s. */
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

/** [<code>Sequence.minOrNull</code>][Sequence.minOrNull] of the values, of the type of the values. */
internal fun NumberColumnStorage<*>.minOrNull(skipNaN: Boolean): Number? =
    indexOfBest(skipNaN) { comparison -> comparison < 0 }.let { if (it == -1) null else this[it] }

/** [<code>Sequence.maxOrNull</code>][Sequence.maxOrNull] of the values, of the type of the values. */
internal fun NumberColumnStorage<*>.maxOrNull(skipNaN: Boolean): Number? =
    indexOfBest(skipNaN) { comparison -> comparison > 0 }.let { if (it == -1) null else this[it] }

/**
 * The index of the best value, or -1 if there is none, like [<code>Sequence.minOrNull</code>][Sequence.minOrNull] selects it:
 * the first value that [<code>isBetter</code>][isBetter] than all values before it, given how it compares to the best value so far
 * (by the total order of [<code>compareTo</code>][compareTo], so `-0.0 < 0.0`).
 * `NaN` is the best value unless [<code>skipNaN</code>][skipNaN], so the last `NaN` is selected; with [<code>skipNaN</code>][skipNaN], `NaN` values are ignored.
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

/** [<code>Sequence.medianOrNull</code>][Sequence.medianOrNull] of the values: interpolated between [<code>Double</code>][Double]s, like for any primitive numbers. */
internal fun NumberColumnStorage<*>.medianOrNull(skipNaN: Boolean): Double? = quantileOrNull(0.5, skipNaN)

/** [<code>Sequence.percentileOrNull</code>][Sequence.percentileOrNull] of the values: interpolated between [<code>Double</code>][Double]s, like for any primitive numbers. */
internal fun NumberColumnStorage<*>.percentileOrNull(percentile: Double, skipNaN: Boolean): Double? {
    if (percentile !in 0.0..100.0) error("Percentile must be in range [0, 100]")
    // percentile of 25.0 means the 25th 100-quantile, so 25 / 100 = 0.25
    return quantileOrNull(percentile / 100.0, skipNaN)
}

/** [<code>Sequence.quantileOrNull</code>][Sequence.quantileOrNull] of the values, as [<code>Double</code>][Double]s, with the method used for primitive numbers. */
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

/**
 * The cumulative sums of the values: like the sum, of [<code>Int</code>][Int]s for [<code>Int</code>][Int], [<code>Short</code>][Short], and [<code>Byte</code>][Byte] values,
 * else of the type of the values.
 * NA values (`null` and `NaN`) give `NaN` for [<code>Double</code>][Double] and [<code>Float</code>][Float] values, and `null` for integers,
 * and so do all values after the first NA, unless [<code>skipNA</code>][skipNA].
 */
internal fun NumberColumnStorage<*>.cumSum(skipNA: Boolean): PrimitiveColumnStorage<*> =
    when (this) {
        is DoubleColumnStorage -> {
            // NaN where there is no sum
            val sums = DoubleArray(size) { Double.NaN }
            var sum = 0.0
            forEachFloatingPointToSum(skipNA) { index, value ->
                sum += value
                sums[index] = sum
            }
            DoubleColumnStorage(ImmutableDoubleArray.copyFrom(sums, 0, size))
        }

        is FloatColumnStorage -> {
            val sums = FloatArray(size) { Float.NaN }
            var sum = 0.0f
            forEachFloatingPointToSum(skipNA) { index, value ->
                // Floats convert back exactly
                sum += value.toFloat()
                sums[index] = sum
            }
            FloatColumnStorage(ImmutableFloatArray.copyFrom(sums, 0, size))
        }

        else -> {
            // all values from this index on are null
            val nullFrom = if (skipNA) size else nulls?.firstNull() ?: size
            val sums = LongArray(size)
            var sum = 0L
            forEachLong { index, value ->
                if (index < nullFrom) {
                    sum += value
                    sums[index] = sum
                }
            }
            val nulls = if (skipNA) nulls else NullMask.of(BitSet().apply { set(nullFrom, size) }, size)
            if (this is LongColumnStorage) {
                LongColumnStorage(ImmutableLongArray.copyFrom(sums, 0, size), nulls)
            } else {
                // overflows like a sum of Ints: the lowest 32 bits are the same
                IntColumnStorage(ImmutableIntArray(size) { sums[it].toInt() }, nulls)
            }
        }
    }

/**
 * Calls [<code>add</code>][add] with each value of floating point storage to add to its cumulative sum, and its index, in order:
 * the values that are not NA (`null` or `NaN`), and unless [<code>skipNA</code>][skipNA], only those before the first NA.
 */
private inline fun NumberColumnStorage<*>.forEachFloatingPointToSum(
    skipNA: Boolean,
    add: (index: Int, value: Double) -> Unit,
) {
    // all values from this index on are NA
    var naFrom = if (skipNA) size else nulls?.firstNull() ?: size
    forEachDouble { index, value ->
        when {
            index >= naFrom -> {}
            value.isNaN() -> if (!skipNA) naFrom = index
            else -> add(index, value)
        }
    }
}
