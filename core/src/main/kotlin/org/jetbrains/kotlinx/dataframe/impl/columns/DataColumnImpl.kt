package org.jetbrains.kotlinx.dataframe.impl.columns

import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.annotations.RequiredByIntellijPlugin
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.core.BuildConfig
import org.jetbrains.kotlinx.dataframe.impl.isArray
import org.jetbrains.kotlinx.dataframe.impl.isPrimitiveArray
import org.jetbrains.kotlinx.dataframe.io.renderToString
import org.jetbrains.kotlinx.dataframe.kind
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.isSubclassOf
import kotlin.reflect.full.isSubtypeOf
import kotlin.reflect.typeOf

/**
 * @param values the values of this column. Taking [ColumnStorage] instead of any [List] makes internal code
 *   build storage directly (e.g. with [ColumnStorageBuilder] or [ColumnStorage.slice]) instead of a list that would
 *   need to be copied. Lists from the outside are converted with [toColumnStorage] by the public factories,
 *   like [DataColumn.createValueColumn].
 *   `null` if the values are computed by [computeValues] instead.
 *   Values of a primitive [type] in object storage are copied into primitive storage (see [toColumnStorage]),
 *   so that `values()` of an `Int` or `Int?` column is always [IntColumnStorage] (as long as the values are `Int`s),
 *   whether the storage was built for this column, shared by another column (like by `changeType`), or computed.
 * @param computeValues computes the values the first time they are needed, if [values] is `null`:
 *   a lazy column, like the columns of the groups of [groupBy][org.jetbrains.kotlinx.dataframe.api.groupBy],
 *   which are only copied out of the grouped [DataFrame][org.jetbrains.kotlinx.dataframe.DataFrame] when used.
 *   It must give the same values every time, of the given [size].
 * @param size the number of values, known without computing them.
 */
internal abstract class DataColumnImpl<T>(
    values: ColumnStorage<T>?,
    val name: String,
    val type: KType,
    distinct: Lazy<Set<T>>? = null,
    /** Computes the values of a lazy column; `null` once they are computed, so it doesn't keep its inputs alive. */
    private var computeValues: (() -> ColumnStorage<T>)? = null,
    private val size: Int = requireNotNull(values) { "A column needs values or a way to compute them" }.size,
) : DataColumn<T>,
    DataColumnInternal<T> {

    /**
     * The values, once known. Volatile, so a column shared between threads, whose values one thread computes,
     * is seen by the others with its values; a volatile read costs no more than a plain one on x86.
     */
    @Volatile
    private var storage: ColumnStorage<T>? = values?.toColumnStorage(type)

    /** The values of this column, computed the first time if this column is lazy (see [computeValues]). */
    protected val values: ColumnStorage<T>
        get() = storage ?: computeStorage()

    /** Whether the values are known, so whether a lazy column has computed them (for tests). */
    internal val hasValues: Boolean get() = storage != null

    @Synchronized
    private fun computeStorage(): ColumnStorage<T> =
        storage ?: requireNotNull(computeValues)().toColumnStorage(type).also { values ->
            check(values.size == size) { "Column '$name' computed ${values.size} values instead of $size" }
            if (BuildConfig.DEBUG) checkValueTypes(values)
            storage = values
            computeValues = null
        }

    private infix fun <T> T?.matches(type: KType) =
        when {
            this == null -> type.isMarkedNullable

            // special case since functions are often stored as a $$Lambda$... class, the subClassOf check would fail
            this is Function<*> && type.isSubtypeOf(typeOf<Function<*>?>()) -> true

            this.isPrimitiveArray ->
                type.isPrimitiveArray &&
                    this::class.qualifiedName == type.classifier?.let { (it as KClass<*>).qualifiedName }

            this.isArray -> type.isArray

            // cannot check the precise type of array
            else -> this::class.isSubclassOf(type.classifier as KClass<*>)
        }

    init {
        require((values == null) != (computeValues == null)) { "A column needs either values or a way to compute them" }
        // This only runs with `kotlin.dataframe.debug=true` in gradle.properties. A lazy column is checked when its
        // values are computed.
        if (BuildConfig.DEBUG && values != null) checkValueTypes(values)
    }

    // Check for [Issue #713](https://github.com/Kotlin/dataframe/issues/713).
    private fun checkValueTypes(values: ColumnStorage<T>) {
        require(values.all { it matches type }) {
            val types = values.map { if (it == null) "Nothing?" else it::class.simpleName }.distinct()
            "Values of $kind '$name' have types '$types' which are not compatible given with column type '$type'"
        }
    }

    protected val distinct = distinct ?: lazy { this.values.toSet() }

    @RequiredByIntellijPlugin
    override fun name() = name

    @RequiredByIntellijPlugin
    // ColumnStorage is immutable: a downcast to MutableList cannot mutate it, so no read-only wrapper is needed
    override fun values(): List<T> = values

    @RequiredByIntellijPlugin
    override fun type() = type

    override fun toSet() = distinct.value

    override fun contains(value: T): Boolean =
        if (distinct.isInitialized()) distinct.value.contains(value) else values.contains(value)

    override fun toString() = dataFrameOf(this).renderToString(columnTypes = true)

    override fun countDistinct() = toSet().size

    override fun get(index: Int) = values[index]

    override fun size() = size

    override fun equals(other: Any?) = checkEquals(other)

    private val hashCode by lazy { getHashCode() }

    override fun hashCode() = hashCode

    override operator fun get(range: IntRange): DataColumn<T> {
        if (!range.isEmpty() && (range.first < 0 || range.last >= values.size)) {
            throw IndexOutOfBoundsException("Range $range is out of bounds for column '$name' of size ${values.size}")
        }
        return createWithValues(values.slice(range))
    }

    protected abstract fun createWithValues(values: ColumnStorage<T>): DataColumn<T>
}
