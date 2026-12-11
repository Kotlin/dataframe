package org.jetbrains.kotlinx.dataframe.math

import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.asIterable
import org.jetbrains.kotlinx.dataframe.api.cast
import org.jetbrains.kotlinx.dataframe.api.toColumn
import org.jetbrains.kotlinx.dataframe.api.toList
import org.jetbrains.kotlinx.dataframe.impl.UnifiedNumberTypeOptions
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.CalculateReturnType
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.NumberColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.toColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.convertToUnifiedNumberType
import org.jetbrains.kotlinx.dataframe.impl.nothingType
import org.jetbrains.kotlinx.dataframe.impl.nullableNothingType
import org.jetbrains.kotlinx.dataframe.impl.renderType
import org.jetbrains.kotlinx.dataframe.impl.types
import org.jetbrains.kotlinx.dataframe.impl.unifiedNumberTypeOrNull
import java.math.BigDecimal
import java.math.BigInteger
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
