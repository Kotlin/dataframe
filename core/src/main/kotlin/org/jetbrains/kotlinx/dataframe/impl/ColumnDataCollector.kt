package org.jetbrains.kotlinx.dataframe.impl

import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.AnyRow
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.asDataColumn
import org.jetbrains.kotlinx.dataframe.api.cast
import org.jetbrains.kotlinx.dataframe.api.concat
import org.jetbrains.kotlinx.dataframe.api.toDataFrame
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorageBuilder
import org.jetbrains.kotlinx.dataframe.impl.columns.createColumnGuessingType
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.isSubclassOf
import kotlin.reflect.full.isSubtypeOf
import kotlin.reflect.full.withNullability
import kotlin.reflect.jvm.jvmErasure
import kotlin.reflect.typeOf

public interface DataCollector<T> {

    public val data: List<T?>
    public val hasNulls: Boolean

    public fun add(value: T)

    public fun toColumn(name: String): DataColumn<T>
}

/**
 * Collects the values straight into [ColumnStorage] (see [ColumnStorageBuilder]), so the column created by
 * [toColumn] doesn't need to copy them.
 * [data] is meant to be read after collecting: it's built when read and rebuilt only after more values are added.
 * [values] can be read while collecting, without copying the values.
 * With [deduplicateStrings], equal strings become the same instance (see [ColumnStorageBuilder.deduplicateStrings]).
 */
internal abstract class DataCollectorBase<T>(initCapacity: Int, deduplicateStrings: Boolean = false) :
    DataCollector<T> {

    private val builder = ColumnStorageBuilder<T?>(initCapacity)
        .also { if (deduplicateStrings) it.deduplicateStrings() }
    private var built: ColumnStorage<T?>? = null

    override val hasNulls: Boolean get() = builder.hasNulls

    override val data: List<T?>
        get() = built ?: builder.build().also { built = it }

    /** The values collected so far, also showing the values added later. */
    val values: List<T?> = builder.asList()

    override fun add(value: T) {
        builder.add(value)
        built = null
    }

    @Suppress("UNCHECKED_CAST")
    protected fun createColumn(name: String, type: KType): DataColumn<T> =
        when {
            type == nothingType -> {
                require(values.isEmpty()) { "Cannot create non-empty DataColumn of type Nothing" }
                DataColumn.empty(name)
            }

            type == nullableNothingType -> {
                require(values.all { it == null }) { "Cannot create DataColumn of type Nothing? with non-null values" }
                DataColumn.createValueColumn(name, data, nullableNothingType)
            }

            type.isSubtypeOfDataFrame(orNullable = true) && !hasNulls ->
                DataColumn.createFrameColumn(name, data as List<AnyFrame>)

            type.isSubtypeOf(typeOf<AnyRow?>()) && !hasNulls -> {
                val mergedDf = (data as List<AnyRow>).map { it.toDataFrame() }.concat()
                DataColumn.createColumnGroup(name, mergedDf).asDataColumn()
            }

            else -> DataColumn.createValueColumn(name, data, type.withNullability(hasNulls))
        }.cast()
}

internal open class ColumnDataCollector(
    initCapacity: Int = 0,
    val typeOf: (KClass<*>) -> KType,
    deduplicateStrings: Boolean = false,
) : DataCollectorBase<Any?>(initCapacity, deduplicateStrings) {

    override fun toColumn(name: String) = createColumnGuessingType(name, data)
}

internal class TypedColumnDataCollector<T>(
    initCapacity: Int = 0,
    val type: KType,
    val checkTypes: Boolean = true,
    deduplicateStrings: Boolean = false,
) : DataCollectorBase<T?>(initCapacity, deduplicateStrings) {

    internal val kclass = type.jvmErasure

    override fun add(value: T?) {
        if (checkTypes && value != null && !value.javaClass.kotlin.isSubclassOf(kclass)) {
            throw IllegalArgumentException(
                "Cannot add a value of class ${value.javaClass.kotlin.qualifiedName} to a column of type $type. Value: '$value'.",
            )
        }
        super.add(value)
    }

    override fun toColumn(name: String) = createColumn(name, type)
}

internal fun createDataCollector(initCapacity: Int = 0, deduplicateStrings: Boolean = false) =
    ColumnDataCollector(initCapacity, { it.createStarProjectedType(false) }, deduplicateStrings)

internal fun createDataCollector(initCapacity: Int = 0, typeOf: (KClass<*>) -> KType) =
    ColumnDataCollector(initCapacity, typeOf)

internal fun <T> createDataCollector(initCapacity: Int = 0, type: KType, deduplicateStrings: Boolean = false) =
    TypedColumnDataCollector<T>(initCapacity, type, deduplicateStrings = deduplicateStrings)
