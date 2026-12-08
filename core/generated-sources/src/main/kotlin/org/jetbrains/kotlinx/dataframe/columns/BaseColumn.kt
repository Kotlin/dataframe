package org.jetbrains.kotlinx.dataframe.columns

import org.jetbrains.kotlinx.dataframe.AnyBaseCol
import org.jetbrains.kotlinx.dataframe.AnyRow
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.annotations.RequiredByIntellijPlugin
import org.jetbrains.kotlinx.dataframe.api.ColumnsSelectionDsl
import org.jetbrains.kotlinx.dataframe.impl.columnName
import org.jetbrains.kotlinx.dataframe.impl.columns.DataColumnInternal
import org.jetbrains.kotlinx.dataframe.impl.headPlusIterable
import kotlin.reflect.KProperty
import kotlin.reflect.KType

/**
 * Column with [<code>type</code>][type], [<code>name</code>][name]/[<code>path</code>][path] and [<code>values</code>][values]
 * Base interface for all three kinds of columns: [<code>ValueColumn</code>][ValueColumn], [<code>ColumnGroup</code>][ColumnGroup] and [<code>FrameColumn</code>][FrameColumn].
 * Column operations that don't clash by signature with [<code>DataFrame</code>][DataFrame] operations can be defined for [<code>BaseColumn</code>][BaseColumn]
 *
 * @param T type of values contained in column.
 * @see [org.jetbrains.kotlinx.dataframe.api.columnOf]
 * @see [org.jetbrains.kotlinx.dataframe.DataColumn.createByType]
 */
public interface BaseColumn<out T> : ColumnReference<T> {

    // region info

    public fun size(): Int

    public fun kind(): ColumnKind

    public fun type(): KType

    // TODO: remove
    public fun defaultValue(): T?

    // endregion

    // region get

    /**
     * Gets the row at given [<code>index</code>][index].
     *
     * NOTE: This doesn't work in the [<code>ColumnsSelectionDsl</code>][ColumnsSelectionDsl], use [<code>ColumnsSelectionDsl.col</code>][ColumnsSelectionDsl.col] to select a column by index.
     */
    public operator fun get(index: Int): T

    /**
     * Gets the rows at given indices.
     *
     * NOTE: This doesn't work in the [<code>ColumnsSelectionDsl</code>][ColumnsSelectionDsl], use [<code>ColumnsSelectionDsl.cols</code>][ColumnsSelectionDsl.cols] to select columns by index.
     */
    public operator fun get(firstIndex: Int, vararg otherIndices: Int): BaseColumn<T> =
        get(
            headPlusIterable(
                firstIndex,
                otherIndices.asIterable(),
            ),
        )

    public operator fun get(row: AnyRow): T = get(row.index())

    /**
     * Gets the rows at given range of indices.
     *
     * NOTE: This doesn't work in the [<code>ColumnsSelectionDsl</code>][ColumnsSelectionDsl], use [<code>ColumnsSelectionDsl.cols</code>][ColumnsSelectionDsl.cols] to select columns by range.
     */
    public operator fun get(range: IntRange): BaseColumn<T>

    /**
     * Gets the rows at given indices.
     *
     * NOTE: This doesn't work in the [<code>ColumnsSelectionDsl</code>][ColumnsSelectionDsl], use [<code>ColumnsSelectionDsl.cols</code>][ColumnsSelectionDsl.cols] to select columns by index.
     */
    public operator fun get(indices: Iterable<Int>): BaseColumn<T>

    public operator fun get(columnName: String): DataColumn<*>

    // endregion

    // region values

    /**
     * Returns this column's values as a read-only view — changing it is not supported and doesn't affect this column.
     *
     * The built-in columns store their values in an immutable list, which cannot be cast to [<code>MutableList</code>][MutableList].
     * Use [<code>toList</code>][toList] to get a mutable copy.
     */
    public fun values(): Iterable<T>

    /**
     * Returns this column's values copied into a new [<code>List</code>][List] — changing it doesn't affect this column.
     */
    @RequiredByIntellijPlugin
    public fun toList(): List<T> = values().toMutableList()

    public fun toSet(): Set<T>

    public fun distinct(): BaseColumn<T>

    public fun countDistinct(): Int

    public operator fun contains(value: @UnsafeVariance T): Boolean

    // endregion

    override fun rename(newName: String): BaseColumn<T>

    public override operator fun getValue(thisRef: Any?, property: KProperty<*>): BaseColumn<T> =
        (this as DataColumnInternal<*>).rename(property.columnName).forceResolve() as BaseColumn<T>
}

@PublishedApi
internal val <T> BaseColumn<T>.values: Iterable<T> get() = values()

internal val AnyBaseCol.size: Int get() = size()

internal val AnyBaseCol.isEmpty: Boolean get() = size() == 0
