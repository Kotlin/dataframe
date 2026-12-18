package org.jetbrains.kotlinx.dataframe.impl.columns

import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.AnyRow
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.cast
import org.jetbrains.kotlinx.dataframe.columns.ColumnGroup
import org.jetbrains.kotlinx.dataframe.columns.ColumnResolutionContext
import org.jetbrains.kotlinx.dataframe.columns.ValueColumn
import org.jetbrains.kotlinx.dataframe.core.BuildConfig
import org.jetbrains.kotlinx.dataframe.impl.isSubtypeOfFrame
import org.jetbrains.kotlinx.dataframe.impl.nothingType
import kotlin.reflect.KType
import kotlin.reflect.full.isSubtypeOf
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

@JvmInline
internal value class StatisticResult(val value: Any?)

internal interface ValueColumnInternal<T> : ValueColumn<T> {
    fun putStatisticCache(statName: String, arguments: Map<String, Any>, value: StatisticResult)

    fun getStatisticCacheOrNull(statName: String, arguments: Map<String, Any>): StatisticResult?

    /**
     * Tiny wrapper for [ValueColumn]s that are not [ValueColumnImpl],
     * which can occur in case a user implements the [ValueColumn] interface.
     */
    class Wrapper<T>(val source: ValueColumn<T>) :
        ValueColumn<T> by source,
        ValueColumnInternal<T> {
        val statisticsCache: MutableMap<String, MutableMap<Map<String, Any>, StatisticResult>> = mutableMapOf()

        override fun putStatisticCache(statName: String, arguments: Map<String, Any>, value: StatisticResult) {
            statisticsCache.getOrPut(statName) { mutableMapOf() }[arguments] = value
        }

        override fun getStatisticCacheOrNull(statName: String, arguments: Map<String, Any>): StatisticResult? =
            statisticsCache[statName]?.get(arguments)
    }
}

internal fun <T> ValueColumn<T>.internalValueColumn() =
    this as? ValueColumnInternal<T> ?: ValueColumnInternal.Wrapper(this)

/**
 * @param computeValues computes the values the first time they are needed, if [values] is `null`,
 *   see [DataColumnImpl]. Then the [size] must be given.
 */
internal open class ValueColumnImpl<T>(
    values: ColumnStorage<T>?,
    name: String,
    type: KType,
    val defaultValue: T? = null,
    distinct: Lazy<Set<T>>? = null,
    private val statisticsCache: MutableMap<String, MutableMap<Map<String, Any>, StatisticResult>> = mutableMapOf(),
    computeValues: (() -> ColumnStorage<T>)? = null,
    size: Int = requireNotNull(values) { "A column needs values or a way to compute them" }.size,
) : DataColumnImpl<T>(values, name, type, distinct, computeValues, size),
    ValueColumn<T>,
    ValueColumnInternal<T> {

    init {
        // This only runs with `kotlin.dataframe.debug=true` in gradle.properties.
        if (BuildConfig.DEBUG && values != null) {
            // check if not all values are non-nullable AnyFrame; a FrameColumn should be created in that case
            if (values.isNotEmpty() && values.all { it is AnyFrame }) {
                throw IllegalArgumentException(
                    "ValueColumnImpl cannot just contain AnyFrame values. A FrameColumn should be created instead.",
                )
            }
        }
        // check if the type is not non-nullable AnyFrame; a FrameColumn should be created in that case
        if (type.isSubtypeOfFrame() && type != nothingType) {
            throw IllegalArgumentException("ValueColumnImpl cannot contain AnyFrame values. Use FrameColumn instead.")
        }
    }

    override fun distinct() =
        ValueColumnImpl(toSet().toList().toColumnStorage(type), name, type, defaultValue, distinct)

    override fun rename(newName: String) =
        ValueColumnImpl(values, newName, type, defaultValue, distinct, statisticsCache)

    override fun changeType(type: KType) = ValueColumnImpl(values, name, type, defaultValue, distinct, statisticsCache)

    override fun addParent(parent: ColumnGroup<*>): DataColumn<T> = ValueColumnWithParent(parent, this)

    override fun createWithValues(values: ColumnStorage<T>): DataColumn<T> {
        val nulls = values.hasNulls()

        // If this value column was of type `AnyFrame?` and all nulls are filtered out, return a frame column instead
        if (!nulls && type.isSubtypeOfFrame(orNullable = true)) {
            return DataColumn.createFrameColumn(name, values as List<AnyFrame>).cast()
        }
        return DataColumn.createValueColumn(name, values, type.withNullability(nulls))
    }

    override fun get(indices: Iterable<Int>): DataColumn<T> {
        // copy the selected values straight into new storage, without an intermediate list or boxing primitives
        return createWithValues(values.slice(indices as? Collection<Int> ?: indices.toList()))
    }

    override fun get(columnName: String) =
        throw UnsupportedOperationException("Can not get nested column '$columnName' from ValueColumn '$name'")

    override operator fun get(range: IntRange): DataColumn<T> = super<DataColumnImpl>.get(range) as DataColumn<T>

    override fun defaultValue() = defaultValue

    override fun forceResolve() = ResolvingValueColumn(this)

    override fun putStatisticCache(statName: String, arguments: Map<String, Any>, value: StatisticResult) {
        statisticsCache.getOrPut(statName) { mutableMapOf() }[arguments] = value
    }

    override fun getStatisticCacheOrNull(statName: String, arguments: Map<String, Any>): StatisticResult? =
        statisticsCache[statName]?.get(arguments)
}

internal class ResolvingValueColumn<T>(override val source: ValueColumn<T>) :
    ValueColumnInternal<T> by source.internalValueColumn(),
    ForceResolvedColumn<T> {

    override fun resolve(context: ColumnResolutionContext) = super<ValueColumnInternal>.resolve(context)

    override fun resolveSingle(context: ColumnResolutionContext) =
        context.df.getColumn<T>(source.name(), context.unresolvedColumnsPolicy)?.addPath()

    override fun getValue(row: AnyRow) = super<ValueColumnInternal>.getValue(row)

    override fun getValueOrNull(row: AnyRow) = super<ValueColumnInternal>.getValueOrNull(row)

    override fun rename(newName: String) = ResolvingValueColumn(source.rename(newName))

    override fun toString(): String = source.toString()

    override fun equals(other: Any?) = source.checkEquals(other)

    override fun hashCode(): Int = source.hashCode()
}
