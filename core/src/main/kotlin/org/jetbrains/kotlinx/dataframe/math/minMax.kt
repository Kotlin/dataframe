package org.jetbrains.kotlinx.dataframe.math

import org.jetbrains.kotlinx.dataframe.api.isNaN
import org.jetbrains.kotlinx.dataframe.impl.IsBetterThan
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.CalculateReturnType
import org.jetbrains.kotlinx.dataframe.impl.bestByOrNull
import org.jetbrains.kotlinx.dataframe.impl.bestNotNaByOrNull
import org.jetbrains.kotlinx.dataframe.impl.canBeNaN
import org.jetbrains.kotlinx.dataframe.impl.columns.BooleanColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.CharColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.NumberColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.PrimitiveColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachDouble
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachLong
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachNonNullIndex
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

/** Fast path of [Sequence.indexOfMin] for the values of primitive storage. */
internal fun PrimitiveColumnStorage<*>.indexOfMin(skipNaN: Boolean): Int =
    indexOfBest(skipNaN) { comparison -> comparison < 0 }

/** Fast path of [Sequence.indexOfMax] for the values of primitive storage. */
internal fun PrimitiveColumnStorage<*>.indexOfMax(skipNaN: Boolean): Int =
    indexOfBest(skipNaN) { comparison -> comparison > 0 }

/**
 * The index of the best value, or -1 if there is none, like [Sequence.indexOfMin] selects it:
 * the first value that [isBetter] than all values before it, given how it compares to the best value so far
 * (by the total order of [compareTo], so `-0.0 < 0.0`).
 * The first `NaN` is the best value unless [skipNaN]; with [skipNaN], `NaN` values are ignored.
 */
private inline fun PrimitiveColumnStorage<*>.indexOfBest(
    skipNaN: Boolean,
    isBetter: (comparison: Int) -> Boolean,
): Int =
    when (this) {
        is CharColumnStorage -> {
            var best = Char(0)
            indexOfBestByValue(
                isBetter,
                compareToBest = { getCharOrPlaceholder(it).compareTo(best) },
                setBest = { best = getCharOrPlaceholder(it) },
            )
        }

        is BooleanColumnStorage -> {
            var best = false
            indexOfBestByValue(
                isBetter,
                compareToBest = { getBooleanOrPlaceholder(it).compareTo(best) },
                setBest = { best = getBooleanOrPlaceholder(it) },
            )
        }

        is NumberColumnStorage<*> -> indexOfBestNumber(skipNaN, isBetter)
    }

/**
 * [indexOfBest] for values that can't be `NaN`: [compareToBest] compares the value at an index to the best value so far,
 * which [setBest] sets to the value at an index. The caller keeps the best value, unboxed.
 */
private inline fun PrimitiveColumnStorage<*>.indexOfBestByValue(
    isBetter: (comparison: Int) -> Boolean,
    compareToBest: (index: Int) -> Int,
    setBest: (index: Int) -> Unit,
): Int {
    var bestIndex = -1
    forEachNonNullIndex { index ->
        if (bestIndex == -1 || isBetter(compareToBest(index))) {
            bestIndex = index
            setBest(index)
        }
    }
    return bestIndex
}

/** [indexOfBest] for numbers: as Doubles if they can be `NaN`, else as Longs. */
private inline fun NumberColumnStorage<*>.indexOfBestNumber(
    skipNaN: Boolean,
    isBetter: (comparison: Int) -> Boolean,
): Int {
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
