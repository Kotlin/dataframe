package org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.multipleColumnsHandlers

import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.asSequence
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.Aggregator
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.AggregatorMultipleColumnsHandler
import org.jetbrains.kotlinx.dataframe.impl.columns.numberStorageOrNull
import org.jetbrains.kotlinx.dataframe.impl.isPrimitiveNumber
import kotlin.reflect.KType

/**
 * Implementation of [<code>AggregatorMultipleColumnsHandler</code>][AggregatorMultipleColumnsHandler] that simply flattens all input columns.
 * This is useful for aggregators that depend on the distribution of values across multiple columns.
 *
 * @see [TwoStepMultipleColumnsHandler]
 */
internal class FlatteningMultipleColumnsHandler<in Value : Any, out Return : Any?> :
    AggregatorMultipleColumnsHandler<Value, Return> {

    /**
     * Aggregates the data in the multiple given columns and computes a single resulting value.
     * The columns are flattened into a single list of values;
     * then the aggregation function is called with the common type of the columns.
     * Calls the [<code>columnsFastPath</code>][Aggregator.columnsFastPath] instead if it can.
     */
    override fun aggregateMultipleColumns(columns: Sequence<DataColumn<Value?>>): Return {
        val commonType = aggregator!!.calculateValueType(columns.map { it.type() }.toSet())
        val fastPath = aggregator!!.columnsFastPath
        // the fast path reads the values as they are, which gives the same values (as Doubles)
        // as converting them to their common primitive number type, as that conversion never loses precision
        if (fastPath != null && commonType.kType.isPrimitiveNumber()) {
            val values = columns.map { it.numberStorageOrNull() }.toList()
            if (values.all { it != null }) return fastPath(values.requireNoNulls())
        }
        val allValues = columns.flatMap { it.asSequence() }
        return aggregator!!.aggregateSequence(allValues, commonType)
    }

    /**
     * Function that can give the return type of [<code>aggregateMultipleColumns</code>][aggregateMultipleColumns], given types of the columns.
     * This allows aggregators to avoid runtime type calculations.
     *
     * @param colTypes The types of the input columns.
     * @param colsEmpty If `true`, all the input columns are considered empty. This often affects the return type.
     */
    override fun calculateReturnTypeMultipleColumns(colTypes: Set<KType>, colsEmpty: Boolean): KType =
        aggregator!!.calculateReturnType(
            valueType = aggregator!!.calculateValueType(colTypes).kType,
            emptyInput = colsEmpty,
        )

    override var aggregator: Aggregator<@UnsafeVariance Value, @UnsafeVariance Return>? = null
}
