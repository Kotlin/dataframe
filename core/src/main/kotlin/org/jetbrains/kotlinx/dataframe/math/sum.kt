package org.jetbrains.kotlinx.dataframe.math

import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.CalculateReturnType
import org.jetbrains.kotlinx.dataframe.impl.columns.DoubleColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.FloatColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.LongColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.NumberColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachLong
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachNonNullIndex
import org.jetbrains.kotlinx.dataframe.impl.nothingType
import org.jetbrains.kotlinx.dataframe.impl.renderType
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

@Suppress("UNCHECKED_CAST")
@JvmName("sumNullableT")
@PublishedApi
internal fun Sequence<Number?>.sum(type: KType, skipNaN: Boolean): Number {
    if (type.isMarkedNullable) {
        error("Encountered nullable type ${renderType(type)} in sum function. This should not occur.")
    }
    return when (type) {
        typeOf<Double>() -> (this as Sequence<Double>).filterNot { skipNaN && it.isNaN() }.sum()

        typeOf<Float>() -> (this as Sequence<Float>).filterNot { skipNaN && it.isNaN() }.sum()

        typeOf<Int>() -> (this as Sequence<Int>).sum()

        // Note: returns Int
        typeOf<Short>() -> (this as Sequence<Short>).sum()

        // Note: returns Int
        typeOf<Byte>() -> (this as Sequence<Byte>).sum()

        typeOf<Long>() -> (this as Sequence<Long>).sum()

        typeOf<BigInteger>(), typeOf<BigDecimal>() ->
            throw IllegalArgumentException(
                "Cannot calculate the sum for big numbers in DataFrame. Only primitive numbers are supported.",
            )

        typeOf<Number>() ->
            error("Encountered non-specific Number type in sum function. This should not occur.")

        nothingType -> 0.0

        else -> throw IllegalArgumentException(
            "Unable to compute the sum for ${renderType(type)}, Only primitive numbers are supported.",
        )
    }
}

/**
 * T: Number -> T
 * Byte -> Int
 * Short -> Int
 * Nothing -> Double
 */
internal val sumTypeConversion: CalculateReturnType = { type, _ ->
    when (val type = type.withNullability(false)) {
        // type changes to Int
        typeOf<Short>(), typeOf<Byte>() -> typeOf<Int>()

        // type remains the same
        typeOf<Int>(), typeOf<Long>(), typeOf<Double>(), typeOf<Float>(), typeOf<Number>() -> type

        nothingType -> typeOf<Double>()

        else ->
            error("Unable to compute the sum for ${renderType(type)}, Only primitive numbers are supported.")
    }
}

/**
 * Fast path of [Sequence.sum] for the values of number storage: an [Int] for [Int], [Short], and [Byte] values, else of
 * the type of the values.
 */
internal fun NumberColumnStorage<*>.sum(skipNaN: Boolean): Number =
    // `array` is read in the loops, not hoisted into a local before them like elsewhere: in this function, that made
    // the sum of nullable `Int`s (the last branch) up to twice as slow in half of the JVMs (`sumNullableInt` benchmark)
    when (this) {
        is DoubleColumnStorage -> {
            var sum = 0.0
            forEachNonNullIndex {
                val value = array[it]
                if (!(skipNaN && value.isNaN())) sum += value
            }
            sum
        }

        is FloatColumnStorage -> {
            var sum = 0.0f
            forEachNonNullIndex {
                val value = array[it]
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
