package org.jetbrains.kotlinx.dataframe.math

import com.danrusu.pods4k.immutableArrays.ImmutableDoubleArray
import com.danrusu.pods4k.immutableArrays.ImmutableFloatArray
import com.danrusu.pods4k.immutableArrays.ImmutableIntArray
import com.danrusu.pods4k.immutableArrays.ImmutableLongArray
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.asIterable
import org.jetbrains.kotlinx.dataframe.api.cast
import org.jetbrains.kotlinx.dataframe.api.toColumn
import org.jetbrains.kotlinx.dataframe.api.toList
import org.jetbrains.kotlinx.dataframe.impl.UnifiedNumberTypeOptions
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.CalculateReturnType
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.DoubleColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.FloatColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.IntColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.LongColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.NullMask
import org.jetbrains.kotlinx.dataframe.impl.columns.NumberColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.PrimitiveColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachDouble
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachLong
import org.jetbrains.kotlinx.dataframe.impl.columns.toColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.convertToUnifiedNumberType
import org.jetbrains.kotlinx.dataframe.impl.nothingType
import org.jetbrains.kotlinx.dataframe.impl.nullableNothingType
import org.jetbrains.kotlinx.dataframe.impl.renderType
import org.jetbrains.kotlinx.dataframe.impl.types
import org.jetbrains.kotlinx.dataframe.impl.unifiedNumberTypeOrNull
import java.math.BigDecimal
import java.math.BigInteger
import java.util.BitSet
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

/**
 * @param skipNA when true, ignores NA values (null or NaN)
 *   When false, all values after first NA will be NaN (for Double and Float columns)
 *   or null (for integer columns).
 */
internal fun DataColumn<Number?>.cumSumImpl(type: KType, skipNA: Boolean): DataColumn<Number?> =
    when (type) {
        typeOf<Double>(), typeOf<Double?>(), typeOf<Float>(), typeOf<Float?>(),
        typeOf<Int>(), typeOf<Int?>(), typeOf<Long>(), typeOf<Long?>(),
        // Note: return Int
        typeOf<Short>(), typeOf<Short?>(), typeOf<Byte>(), typeOf<Byte?>(),
        -> primitiveCumSum(type, skipNA)

        typeOf<BigInteger>(), typeOf<BigInteger?>(), typeOf<BigDecimal>(), typeOf<BigDecimal?>() ->
            throw IllegalArgumentException(
                "Cannot calculate the cumSum for big numbers in DataFrame. Only primitive numbers are supported.",
            )

        // accepts mixed primitive numbers by unifying them
        typeOf<Number?>(), typeOf<Number>() -> {
            val types = this.asIterable().types().toSet()
            val unifiedType = types.unifiedNumberTypeOrNull(UnifiedNumberTypeOptions.PRIMITIVES_ONLY)
                ?: error(
                    "Couldn't unify the number types ${
                        types.joinToString { renderType(it) }
                    } of column ${name()} in cumSum. Please manually convert the numbers in column ${name()} to the same primitive number type before using cumSum.",
                )

            this.asIterable()
                .convertToUnifiedNumberType(UnifiedNumberTypeOptions.PRIMITIVES_ONLY, unifiedType)
                .toColumn(this.name())
                .cumSumImpl(unifiedType, skipNA)
        }

        // CumSum for empty column or column with just null is itself
        nothingType, nullableNothingType -> this

        else -> error("CumSum for type ${type()} is not supported")
    }

/** [<code>cumSumImpl</code>][cumSumImpl] of a column of a primitive number [<code>type</code>][type]. */
private fun DataColumn<Number?>.primitiveCumSum(type: KType, skipNA: Boolean): DataColumn<Number?> {
    val returnType = cumSumTypeConversion(type, false).withNullability(false)
    // storage of a column of another type, like the `Number` column of unified numbers, holds references
    val values = (values() as? ColumnStorage<Number?>)?.takeIf { it.isStorageOf(type) }
        ?: toList().toColumnStorage(type)
    val sums = when {
        values.isStorageOf(type) -> (values as NumberColumnStorage<*>).cumSum(skipNA)

        // empty columns share empty reference storage
        values.isEmpty() -> values

        else -> throw IllegalArgumentException(
            "Column ${name()} has values that are not of its type ${renderType(type)}",
        )
    }
    return DataColumn.createValueColumn(name(), sums, returnType.withNullability(sums.hasNulls())).cast()
}

private fun ColumnStorage<*>.isStorageOf(type: KType): Boolean =
    this is NumberColumnStorage<*> && valueClass == type.classifier

/**
 * Double(?) -> Double
 * Float(?) -> Float
 * Short(?), Byte(?) -> Int(?)
 * T : Number(?) -> T(?)
 */
public val cumSumTypeConversion: CalculateReturnType = { type, _ ->
    when (type.withNullability(false)) {
        // type changes to Int, carrying nullability
        typeOf<Short>(), typeOf<Byte>() -> typeOf<Int>().withNullability(type.isMarkedNullable)

        // type remains the same, carrying nullability
        typeOf<Int>(), typeOf<Long>(), typeOf<Number>() -> type

        // type remains the same, but nulls are turned into NaN, so no more nullability
        typeOf<Double>(), typeOf<Float>() -> type.withNullability(false)

        // CumSum for empty column or column with just nulls remains unchanged
        nothingType -> type

        else ->
            error("Unable to compute the cumSum for ${renderType(type)}, Only primitive numbers are supported.")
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
