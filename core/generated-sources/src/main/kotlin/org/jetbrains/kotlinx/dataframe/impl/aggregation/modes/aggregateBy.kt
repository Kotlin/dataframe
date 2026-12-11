package org.jetbrains.kotlinx.dataframe.impl.aggregation.modes

import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.DataRow
import org.jetbrains.kotlinx.dataframe.RowExpression
import org.jetbrains.kotlinx.dataframe.api.asSequence
import org.jetbrains.kotlinx.dataframe.api.getOrNull
import org.jetbrains.kotlinx.dataframe.columns.ColumnPath
import org.jetbrains.kotlinx.dataframe.columns.ColumnReference
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.Aggregator
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.indexOfAggregationResult
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnAccessorImpl
import kotlin.reflect.KType
import kotlin.reflect.typeOf

@PublishedApi
internal object NoElementAtIndex

/**
 * Selects the best matching value in the [<code>sequence</code>][values]
 * using the provided [<code>Aggregator</code>][Aggregator] `by` the provided [<code>selector</code>][selector].
 *
 * @param V is used to infer whether there are nulls in the values fed to the aggregator!
 */
@Suppress("UNCHECKED_CAST", "ktlint:standard:comment-wrapping")
@PublishedApi
internal inline fun <T, reified V : R, R : Any?> Aggregator<V & Any, R>.aggregateBy(
    values: Sequence<T>,
    crossinline selector: (T) -> V,
): Result<T> {
    val res /* : T | NoElementAtIndex */ = values.elementAtOrElse(
        indexOfAggregationResult(
            values = values.map { selector(it) },
            valueType = typeOf<V>(),
        ),
    ) { NoElementAtIndex }

    return when (res) {
        is NoElementAtIndex ->
            Result.failure(NoSuchElementException("No values to aggregate"))

        else -> Result.success(res as T)
    }
}

/**
 * Selects the best matching value in the [<code>iterable</code>][values]
 * using the provided [<code>Aggregator</code>][Aggregator] `by` the provided [<code>selector</code>][selector].
 *
 * Faster implementation than for sequences.
 *
 * @param V is used to infer whether there are nulls in the values fed to the aggregator!
 */
@Suppress("UNCHECKED_CAST", "ktlint:standard:comment-wrapping")
@PublishedApi
internal inline fun <T, reified V : R, R : Any?> Aggregator<V & Any, R>.aggregateBy(
    values: Iterable<T>,
    crossinline selector: (T) -> V,
): Result<T> {
    val res /* : T | NoElementAtIndex */ = values.elementAtOrElse(
        indexOfAggregationResult(
            values = values.asSequence().map { selector(it) },
            valueType = typeOf<V>(),
        ),
    ) { NoElementAtIndex }

    return when (res) {
        is NoElementAtIndex ->
            Result.failure(NoSuchElementException("No values to aggregate"))

        else -> Result.success(res as T)
    }
}

/**
 * Selects the best matching value in the [<code>column</code>][column] using the provided [<code>Aggregator</code>][Aggregator] `by` the provided [<code>selector</code>][selector].
 *
 * @param V is used to infer whether there are nulls in the values fed to the aggregator!
 */
@PublishedApi
internal inline fun <T, reified V : R, R : Any?> Aggregator<V & Any, R>.aggregateBy(
    column: DataColumn<T>,
    crossinline selector: (T) -> V,
): Result<T> = aggregateBy(column.values(), selector)

/**
 * Selects the best matching value in the [<code>dataframe</code>][data]
 * using the provided [<code>Aggregator</code>][Aggregator] `by` the provided [<code>rowExpression</code>][rowExpression].
 *
 * @param V is used to infer whether there are nulls in the values fed to the aggregator!
 */
@PublishedApi
internal inline fun <T, reified V : R, R : Any?> Aggregator<V & Any, R>.aggregateByOrNull(
    data: DataFrame<T>,
    crossinline rowExpression: RowExpression<T, V>,
): DataRow<T>? =
    data.getOrNull(
        indexOfAggregationResult(
            values = data.asSequence().map { rowExpression(it, it) },
            valueType = typeOf<V>(),
        ),
    )

/**
 * Selects the best matching value in the [<code>dataframe</code>][data]
 * using the provided [<code>Aggregator</code>][Aggregator] `by` the provided [<code>column</code>][column].
 *
 * @param V is used to infer whether there are nulls in the values fed to the aggregator!
 */
@PublishedApi
internal inline fun <T, reified V : R, R> Aggregator<V & Any, R>.aggregateByOrNull(
    data: DataFrame<T>,
    column: ColumnReference<V>,
): DataRow<T>? = data.getOrNull(indexOfAggregationResult(data, column, typeOf<V>()))

/**
 * Gives the index of the aggregation result in the values of [<code>column</code>][column] in [<code>data</code>][data], which are of type [<code>valueType</code>][valueType].
 *
 * A column accessor (like the one of a `column: String` overload) reads the values of the column at its path,
 * so then that column is aggregated, with its own type: [<code>valueType</code>][valueType] can be erased, like `Comparable<Any>?`,
 * which would not tell how to handle `NaN`.
 * This can use the [<code>indexOfResultFastPath</code>][Aggregator.indexOfResultFastPath] of the aggregator.
 */
@PublishedApi
internal fun <Value : Return & Any, Return> Aggregator<Value, Return>.indexOfAggregationResult(
    data: AnyFrame,
    column: ColumnReference<Value?>,
    valueType: KType,
): Int {
    val path = when (column) {
        is ColumnAccessorImpl<*>, is ColumnPath -> column.path()
        else -> null
    }

    @Suppress("UNCHECKED_CAST")
    val resolved = path?.let { data.getColumnOrNull(it) } as DataColumn<Value?>?
    return if (resolved != null) {
        indexOfAggregationResult(resolved)
    } else {
        indexOfAggregationResult(data.asSequence().map { column.getValue(it) }, valueType)
    }
}
