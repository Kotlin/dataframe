package org.jetbrains.kotlinx.dataframe.math

import org.jetbrains.kotlinx.dataframe.api.isNaN
import org.jetbrains.kotlinx.dataframe.impl.IsBetterThan
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.CalculateReturnType
import org.jetbrains.kotlinx.dataframe.impl.bestByOrNull
import org.jetbrains.kotlinx.dataframe.impl.bestNotNaByOrNull
import org.jetbrains.kotlinx.dataframe.impl.canBeNaN
import org.jetbrains.kotlinx.dataframe.impl.columns.NumberColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachDouble
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachLong
import org.jetbrains.kotlinx.dataframe.impl.columns.isFloatingPoint
import org.jetbrains.kotlinx.dataframe.impl.indexOfBestNotNaBy
import org.jetbrains.kotlinx.dataframe.impl.indexOfBestNotNullBy
import org.jetbrains.kotlinx.dataframe.impl.isIntraComparable
import org.jetbrains.kotlinx.dataframe.impl.renderType
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability

// region min

@PublishedApi
internal fun <T : Comparable<T>> Sequence<T>.minOrNull(type: KType, skipNaN: Boolean): T? =
    bestOrNull(type, skipNaN, "min") { this < it }

@Suppress("UNCHECKED_CAST")
internal fun <C : Comparable<C>> Sequence<C?>.indexOfMin(type: KType, skipNaN: Boolean): Int =
    indexOfBest(type, skipNaN) { this < it }

/** T: Comparable<T> -> T(?) */
internal val minTypeConversion: CalculateReturnType = { type, isEmpty ->
    val type = type.withNullability(false)
    when {
        type.isIntraComparable() -> type.withNullability(isEmpty)
        else -> error("min can not be calculated for type ${renderType(type)}")
    }
}

// endregion

// region max

@PublishedApi
internal fun <T : Comparable<T>> Sequence<T>.maxOrNull(type: KType, skipNaN: Boolean): T? =
    bestOrNull(type, skipNaN, "max") { this > it }

@Suppress("UNCHECKED_CAST")
internal fun <C : Comparable<C>> Sequence<C?>.indexOfMax(type: KType, skipNaN: Boolean): Int =
    indexOfBest(type, skipNaN) { this > it }

/** T: Comparable<T> -> T(?) */
internal val maxTypeConversion: CalculateReturnType = { type, isEmpty ->
    val type = type.withNullability(false)
    when {
        type.isIntraComparable() -> type.withNullability(isEmpty)
        else -> error("max can not be calculated for type ${renderType(type)}")
    }
}

// endregion

// region common

@Suppress("UNCHECKED_CAST")
private fun <T : Comparable<T>> Sequence<T>.bestOrNull(
    type: KType,
    skipNaN: Boolean,
    name: String,
    isBetterThan: IsBetterThan<T>,
): T? {
    if (type.isMarkedNullable) {
        error("Encountered nullable type ${renderType(type)} in $name function. This should not occur.")
    }
    if (!type.isIntraComparable()) {
        error(
            "Encountered non-comparable type ${
                renderType(type)
            } in $name function. Try converting the values to the same type `T : Comparable<T>`.",
        )
    }

    return when {
        // filter out NaNs if requested
        skipNaN && type.canBeNaN -> bestNotNaByOrNull(isBetterThan)

        // make sure that the first NaN is returned if it's in the sequence
        type.canBeNaN -> bestByOrNull { !it.isNaN && (this.isNaN || this.isBetterThan(it)) }

        else -> bestByOrNull(isBetterThan)
    }
}

@Suppress("UNCHECKED_CAST")
private fun <C : Comparable<C>> Sequence<C?>.indexOfBest(
    type: KType,
    skipNaN: Boolean,
    isBetterThan: IsBetterThan<C>,
): Int =
    when {
        // filter out NaNs if requested
        skipNaN && type.canBeNaN -> indexOfBestNotNaBy(isBetterThan)

        // make sure the index of the first NaN is returned if it's in the sequence
        type.canBeNaN -> indexOfBestNotNullBy { !it.isNaN && (this.isNaN || this.isBetterThan(it)) }

        else -> indexOfBestNotNullBy(isBetterThan)
    }

// endregion

// region fast paths

/** Fast path of [<code>Sequence.indexOfMin</code>][Sequence.indexOfMin] for the values of number storage. */
internal fun NumberColumnStorage<*>.indexOfMin(skipNaN: Boolean): Int =
    indexOfBest(skipNaN) { comparison -> comparison < 0 }

/** Fast path of [<code>Sequence.indexOfMax</code>][Sequence.indexOfMax] for the values of number storage. */
internal fun NumberColumnStorage<*>.indexOfMax(skipNaN: Boolean): Int =
    indexOfBest(skipNaN) { comparison -> comparison > 0 }

/**
 * The index of the best value, or -1 if there is none, like [<code>Sequence.indexOfMin</code>][Sequence.indexOfMin] selects it:
 * the first value that [<code>isBetter</code>][isBetter] than all values before it, given how it compares to the best value so far
 * (by the total order of [<code>compareTo</code>][compareTo], so `-0.0 < 0.0`).
 * The first `NaN` is the best value unless [<code>skipNaN</code>][skipNaN]; with [<code>skipNaN</code>][skipNaN], `NaN` values are ignored.
 */
private inline fun NumberColumnStorage<*>.indexOfBest(skipNaN: Boolean, isBetter: (comparison: Int) -> Boolean): Int {
    var bestIndex = -1
    if (isFloatingPoint) {
        // Floats compare the same after converting them to Doubles
        var best = 0.0
        forEachDouble { index, value ->
            val isBest = when {
                bestIndex == -1 -> !(skipNaN && value.isNaN())
                best.isNaN() -> false
                value.isNaN() -> !skipNaN
                else -> isBetter(value.compareTo(best))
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

// endregion
