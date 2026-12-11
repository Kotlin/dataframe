package org.jetbrains.kotlinx.dataframe.impl.columns

import com.danrusu.pods4k.immutableArrays.ImmutableArray
import com.danrusu.pods4k.immutableArrays.ImmutableBooleanArray
import com.danrusu.pods4k.immutableArrays.ImmutableByteArray
import com.danrusu.pods4k.immutableArrays.ImmutableCharArray
import com.danrusu.pods4k.immutableArrays.ImmutableDoubleArray
import com.danrusu.pods4k.immutableArrays.ImmutableFloatArray
import com.danrusu.pods4k.immutableArrays.ImmutableIntArray
import com.danrusu.pods4k.immutableArrays.ImmutableLongArray
import com.danrusu.pods4k.immutableArrays.ImmutableShortArray
import com.danrusu.pods4k.immutableArrays.emptyImmutableArray
import com.danrusu.pods4k.immutableArrays.toImmutableArray
import com.danrusu.pods4k.immutableArrays.toMutableArray
import org.jetbrains.kotlinx.dataframe.DataColumn
import java.util.BitSet
import kotlin.reflect.KClass
import kotlin.reflect.KType

/**
 * Storage of the values of a [<code>DataColumnImpl</code>][DataColumnImpl]: a read-only [<code>List</code>][List] view over an
 * [Immutable Array](https://github.com/daniel-rusu/pods4k/tree/main/immutable-arrays).
 *
 * The backing array cannot be modified, not even after a downcast to [<code>MutableList</code>][MutableList], so columns can safely
 * share their storage (e.g. after `rename` or `changeType`), and [<code>DataColumnImpl.values</code>][DataColumnImpl.values] doesn't need a defensive
 * copy or wrapper.
 *
 * Columns of primitive types ([<code>Int</code>][Int], [<code>Long</code>][Long], [<code>Double</code>][Double], [<code>Boolean</code>][Boolean], ...) are stored in primitive
 * arrays (e.g. [<code>ImmutableIntArray</code>][ImmutableIntArray]), which saves the object header and reference of every boxed cell value.
 * Nullable primitives too: the positions of their `null` values are kept in a [<code>NullMask</code>][NullMask] (one bit per value),
 * which storage without `null` values doesn't have at all.
 * All other columns are stored in an [<code>ImmutableArray</code>][ImmutableArray] of references.
 *
 * Create it with [<code>toColumnStorage</code>][toColumnStorage] from an existing list, or with a [<code>ColumnStorageBuilder</code>][ColumnStorageBuilder] to collect values
 * without an intermediate list.
 */
public sealed class ColumnStorage<out T> :
    AbstractList<T>(),
    RandomAccess {

    /**
     * Copies the values at [<code>indices</code>][indices] into new storage of the same kind.
     * Primitive values are copied without boxing.
     */
    public abstract fun slice(indices: IntArray): ColumnStorage<T>

    /** Copies the values in [<code>range</code>][range] into new storage of the same kind, see [<code>slice</code>][slice]. */
    public abstract fun slice(range: IntRange): ColumnStorage<T>

    /** Copies the values at [<code>indices</code>][indices] into new storage of the same kind, see [<code>slice</code>][slice]. */
    public fun slice(indices: Collection<Int>): ColumnStorage<T> =
        slice(if (indices is RowIndices) indices.array else indices.toIntArray())

    /** Whether any value is `null`. Doesn't search: every storage knows it from when it was created. */
    public abstract fun hasNulls(): Boolean

    /** Whether the value at [<code>index</code>][index] is `null`; for primitive storage, without boxing the value. */
    public open fun isNull(index: Int): Boolean = get(index) == null
}

/**
 * Storage of references.
 *
 * @param hasNulls whether [<code>array</code>][array] contains `null`. As the array is immutable, this is determined once,
 *   by whoever fills the array: they visit every value anyway.
 */
public class ObjectColumnStorage<T>(private val array: ImmutableArray<T>, private val hasNulls: Boolean) :
    ColumnStorage<T>() {
    override val size: Int get() = array.size

    override fun get(index: Int): T = array[index]

    override fun slice(indices: IntArray): ObjectColumnStorage<T> = copy(indices.size) { indices[it] }

    override fun slice(range: IntRange): ObjectColumnStorage<T> = copy(range.length) { range.first + it }

    private inline fun copy(size: Int, sourceIndex: (index: Int) -> Int): ObjectColumnStorage<T> {
        val builder = ImmutableArray.Builder<T>(size)
        var hasNulls = false
        for (i in 0..<size) {
            val value = array[sourceIndex(i)]
            if (value == null) hasNulls = true
            builder.add(value)
        }
        return ObjectColumnStorage(builder.build(), hasNulls)
    }

    override fun hasNulls(): Boolean = hasNulls
}

/**
 * Storage of primitive values ([<code>Int</code>][Int], [<code>Double</code>][Double], [<code>Boolean</code>][Boolean], ...) in an array of that primitive type,
 * with the positions of `null` values in [<code>nulls</code>][nulls] (where the array holds a placeholder).
 *
 * Besides the boxed [<code>get</code>][get], each subclass reads its values unboxed (`getInt`, `getDouble`, ...).
 */
public sealed class PrimitiveColumnStorage<out T : Any>(
    /** The positions of the `null` values; `null` if there are none. */
    @PublishedApi internal val nulls: NullMask?,
) : ColumnStorage<T?>() {

    /** The class of the values, like [<code>Int</code>][Int] for [<code>IntColumnStorage</code>][IntColumnStorage]. */
    public abstract val valueClass: KClass<out T>

    // `get` is implemented by each kind of storage, reading its array directly (which also checks the bounds) and
    // boxing the value only once it's known not to be `null`: that's what lets the JIT remove the boxing
    // when the caller unboxes the value right away.
    abstract override fun get(index: Int): T?

    final override fun isNull(index: Int): Boolean = nulls != null && nulls[index]

    final override fun hasNulls(): Boolean = nulls != null

    /**
     * Compares the values at [<code>index</code>][index] and [<code>otherIndex</code>][otherIndex] like [<code>compareTo</code>][compareTo] of the boxed values,
     * so floating point numbers by their total order (`-0.0 < 0.0`, `NaN` is the largest), without boxing them.
     * Doesn't check for `null`.
     */
    public abstract fun compareAt(index: Int, otherIndex: Int): Int

    final override fun slice(indices: IntArray): PrimitiveColumnStorage<T> =
        copy(indices.size, nulls?.slice(indices)) { indices[it] }

    final override fun slice(range: IntRange): PrimitiveColumnStorage<T> =
        copy(range.length, nulls?.slice(range)) { range.first + it }

    /** New storage of the same kind of [<code>size</code>][size] values: the values at [<code>sourceIndex</code>][sourceIndex], with [<code>nulls</code>][nulls]. */
    internal abstract fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): PrimitiveColumnStorage<T>
}

/** Storage of primitive numbers: [<code>Int</code>][Int], [<code>Long</code>][Long], [<code>Double</code>][Double], [<code>Float</code>][Float], [<code>Short</code>][Short], and [<code>Byte</code>][Byte]. */
public sealed class NumberColumnStorage<out T : Number>(nulls: NullMask?) : PrimitiveColumnStorage<T>(nulls)

/**
 * The values of this column if they are stored as [<code>NumberColumnStorage</code>][NumberColumnStorage] of the type of the column, else `null`.
 * The type of the values isn't checked outside debug mode (#713), so only then does a fast path over the storage
 * give the same result as reading the values as a sequence of the column's type.
 */
internal fun DataColumn<*>.numberStorageOrNull(): NumberColumnStorage<*>? =
    (values() as? NumberColumnStorage<*>)?.takeIf { it.valueClass == type().classifier }

/**
 * Row indices in an [<code>IntArray</code>][IntArray], as a list, to select rows with, like in [<code>DataColumn.get</code>][DataColumn.get]:
 * [<code>ColumnStorage.slice</code>][ColumnStorage.slice] reads them without boxing them.
 */
@PublishedApi
internal class RowIndices(
    @JvmField val array: IntArray,
) : AbstractList<Int>(),
    RandomAccess {
    override val size: Int get() = array.size

    override fun get(index: Int): Int = array[index]
}

/** Tests the value at an index, without boxing the index. */
internal fun interface IndexPredicate {
    fun test(index: Int): Boolean
}

/** The indices of `0..<size` for which [<code>predicate</code>][predicate] holds, in order. */
@PublishedApi
internal inline fun rowIndicesWhere(size: Int, predicate: (index: Int) -> Boolean): RowIndices {
    val indices = IntArray(size)
    var count = 0
    for (i in 0..<size) if (predicate(i)) indices[count++] = i
    return RowIndices(if (count == size) indices else indices.copyOf(count))
}

/** Maps an index in new storage to the index of its value in the storage it's copied from. */
internal fun interface SourceIndex {
    fun of(index: Int): Int
}

/** Storage of [<code>Int</code>][Int] values in an [<code>ImmutableIntArray</code>][ImmutableIntArray], see [<code>PrimitiveColumnStorage</code>][PrimitiveColumnStorage]. */
public class IntColumnStorage(private val array: ImmutableIntArray, nulls: NullMask? = null) :
    NumberColumnStorage<Int>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Int> get() = Int::class

    /** The value at [<code>index</code>][index], unboxed; a placeholder if it's `null` (see [<code>isNull</code>][isNull]). */
    public fun getInt(index: Int): Int = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [<code>isNull</code>][isNull]). */
    public fun toIntArray(): IntArray = array.toMutableArray()

    override fun get(index: Int): Int? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): IntColumnStorage {
        val builder = ImmutableIntArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return IntColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [<code>Long</code>][Long] values in an [<code>ImmutableLongArray</code>][ImmutableLongArray], see [<code>PrimitiveColumnStorage</code>][PrimitiveColumnStorage]. */
public class LongColumnStorage(private val array: ImmutableLongArray, nulls: NullMask? = null) :
    NumberColumnStorage<Long>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Long> get() = Long::class

    /** The value at [<code>index</code>][index], unboxed; a placeholder if it's `null` (see [<code>isNull</code>][isNull]). */
    public fun getLong(index: Int): Long = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [<code>isNull</code>][isNull]). */
    public fun toLongArray(): LongArray = array.toMutableArray()

    override fun get(index: Int): Long? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): LongColumnStorage {
        val builder = ImmutableLongArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return LongColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [<code>Double</code>][Double] values in an [<code>ImmutableDoubleArray</code>][ImmutableDoubleArray], see [<code>PrimitiveColumnStorage</code>][PrimitiveColumnStorage]. */
public class DoubleColumnStorage(private val array: ImmutableDoubleArray, nulls: NullMask? = null) :
    NumberColumnStorage<Double>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Double> get() = Double::class

    /** The value at [<code>index</code>][index], unboxed; a placeholder if it's `null` (see [<code>isNull</code>][isNull]). */
    public fun getDouble(index: Int): Double = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [<code>isNull</code>][isNull]). */
    public fun toDoubleArray(): DoubleArray = array.toMutableArray()

    override fun get(index: Int): Double? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): DoubleColumnStorage {
        val builder = ImmutableDoubleArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return DoubleColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [<code>Float</code>][Float] values in an [<code>ImmutableFloatArray</code>][ImmutableFloatArray], see [<code>PrimitiveColumnStorage</code>][PrimitiveColumnStorage]. */
public class FloatColumnStorage(private val array: ImmutableFloatArray, nulls: NullMask? = null) :
    NumberColumnStorage<Float>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Float> get() = Float::class

    /** The value at [<code>index</code>][index], unboxed; a placeholder if it's `null` (see [<code>isNull</code>][isNull]). */
    public fun getFloat(index: Int): Float = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [<code>isNull</code>][isNull]). */
    public fun toFloatArray(): FloatArray = array.toMutableArray()

    override fun get(index: Int): Float? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): FloatColumnStorage {
        val builder = ImmutableFloatArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return FloatColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [<code>Short</code>][Short] values in an [<code>ImmutableShortArray</code>][ImmutableShortArray], see [<code>PrimitiveColumnStorage</code>][PrimitiveColumnStorage]. */
public class ShortColumnStorage(private val array: ImmutableShortArray, nulls: NullMask? = null) :
    NumberColumnStorage<Short>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Short> get() = Short::class

    /** The value at [<code>index</code>][index], unboxed; a placeholder if it's `null` (see [<code>isNull</code>][isNull]). */
    public fun getShort(index: Int): Short = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [<code>isNull</code>][isNull]). */
    public fun toShortArray(): ShortArray = array.toMutableArray()

    override fun get(index: Int): Short? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): ShortColumnStorage {
        val builder = ImmutableShortArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return ShortColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [<code>Byte</code>][Byte] values in an [<code>ImmutableByteArray</code>][ImmutableByteArray], see [<code>PrimitiveColumnStorage</code>][PrimitiveColumnStorage]. */
public class ByteColumnStorage(private val array: ImmutableByteArray, nulls: NullMask? = null) :
    NumberColumnStorage<Byte>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Byte> get() = Byte::class

    /** The value at [<code>index</code>][index], unboxed; a placeholder if it's `null` (see [<code>isNull</code>][isNull]). */
    public fun getByte(index: Int): Byte = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [<code>isNull</code>][isNull]). */
    public fun toByteArray(): ByteArray = array.toMutableArray()

    override fun get(index: Int): Byte? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): ByteColumnStorage {
        val builder = ImmutableByteArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return ByteColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [<code>Char</code>][Char] values in an [<code>ImmutableCharArray</code>][ImmutableCharArray], see [<code>PrimitiveColumnStorage</code>][PrimitiveColumnStorage]. */
public class CharColumnStorage(private val array: ImmutableCharArray, nulls: NullMask? = null) :
    PrimitiveColumnStorage<Char>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Char> get() = Char::class

    /** The value at [<code>index</code>][index], unboxed; a placeholder if it's `null` (see [<code>isNull</code>][isNull]). */
    public fun getChar(index: Int): Char = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [<code>isNull</code>][isNull]). */
    public fun toCharArray(): CharArray = array.toMutableArray()

    override fun get(index: Int): Char? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): CharColumnStorage {
        val builder = ImmutableCharArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return CharColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [<code>Boolean</code>][Boolean] values in an [<code>ImmutableBooleanArray</code>][ImmutableBooleanArray], see [<code>PrimitiveColumnStorage</code>][PrimitiveColumnStorage]. */
public class BooleanColumnStorage(private val array: ImmutableBooleanArray, nulls: NullMask? = null) :
    PrimitiveColumnStorage<Boolean>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Boolean> get() = Boolean::class

    /** The value at [<code>index</code>][index], unboxed; a placeholder if it's `null` (see [<code>isNull</code>][isNull]). */
    public fun getBoolean(index: Int): Boolean = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [<code>isNull</code>][isNull]). */
    public fun toBooleanArray(): BooleanArray = array.toMutableArray()

    override fun get(index: Int): Boolean? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): BooleanColumnStorage {
        val builder = ImmutableBooleanArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return BooleanColumnStorage(builder.build(), nulls)
    }
}

/** The number of indices in this range, which has step 1. */
internal val IntRange.length: Int get() = if (isEmpty()) 0 else last - first + 1

private fun requireMatchingSize(nulls: NullMask?, size: Int) {
    require(nulls == null || nulls.size == size) { "Null mask of size ${nulls!!.size} for $size values" }
}

private val emptyStorage: ColumnStorage<Nothing> = ObjectColumnStorage(emptyImmutableArray(), hasNulls = false)

public fun <T> emptyColumnStorage(): ColumnStorage<T> = emptyStorage

/**
 * Returns these values as [<code>ColumnStorage</code>][ColumnStorage] for a column of [<code>type</code>][type].
 *
 * Existing [<code>ColumnStorage</code>][ColumnStorage] is returned as is (it's immutable, so it can be shared); any other list is copied.
 *
 * A primitive array is used when [<code>type</code>][type] is a primitive type, nullable or not, and all values actually are of that
 * type (or `null`).
 * The values are checked because the column type is not validated outside debug mode
 * (see [Issue #713](https://github.com/Kotlin/dataframe/issues/713)): in case of a mismatch, the values are
 * stored as references, like before.
 */
@Suppress("UNCHECKED_CAST")
public fun <T> List<T>.toColumnStorage(type: KType): ColumnStorage<T> {
    if (this is ColumnStorage<T>) return this
    if (isEmpty()) return emptyColumnStorage()

    val primitiveStorage = when (type.classifier) {
        Int::class -> toIntStorageOrNull()
        Long::class -> toLongStorageOrNull()
        Double::class -> toDoubleStorageOrNull()
        Float::class -> toFloatStorageOrNull()
        Short::class -> toShortStorageOrNull()
        Byte::class -> toByteStorageOrNull()
        Char::class -> toCharStorageOrNull()
        Boolean::class -> toBooleanStorageOrNull()
        else -> null
    }
    return primitiveStorage as ColumnStorage<T>? ?: toObjectStorage()
}

private fun <T> List<T>.toObjectStorage(): ColumnStorage<T> {
    // the builder hands over its array without copying when it's exactly full
    val builder = ImmutableArray.Builder<T>(size)
    var hasNulls = false
    for (value in this) {
        if (value == null) hasNulls = true
        builder.add(value)
    }
    return ObjectColumnStorage(builder.build(), hasNulls)
}

// region primitive storage
// Each returns `null` if a value is neither `null` nor of the primitive type,
// so the caller can fall back to object storage.

/**
 * Calls [<code>addValue</code>][addValue] for each value that is not `null` and [<code>addNull</code>][addNull] for each `null` value,
 * and returns the mask of the `null` values.
 */
private inline fun List<*>.collectNulls(addNull: () -> Unit, addValue: (Any) -> Unit): NullMask? {
    var nulls: NullMask.Builder? = null
    var index = 0
    for (value in this) {
        if (value == null) {
            (nulls ?: NullMask.Builder(size).also { nulls = it }).setNull(index)
            addNull()
        } else {
            addValue(value)
        }
        index++
    }
    return nulls?.build(size)
}

public fun List<*>.toIntStorageOrNull(): IntColumnStorage? {
    val builder = ImmutableIntArray.Builder(size)
    val nulls = collectNulls({ builder.add(0) }) { value ->
        builder.add(value as? Int ?: return null)
    }
    return IntColumnStorage(builder.build(), nulls)
}

public fun List<*>.toLongStorageOrNull(): LongColumnStorage? {
    val builder = ImmutableLongArray.Builder(size)
    val nulls = collectNulls({ builder.add(0L) }) { value ->
        builder.add(value as? Long ?: return null)
    }
    return LongColumnStorage(builder.build(), nulls)
}

public fun List<*>.toDoubleStorageOrNull(): DoubleColumnStorage? {
    val builder = ImmutableDoubleArray.Builder(size)
    val nulls = collectNulls({ builder.add(0.0) }) { value ->
        builder.add(value as? Double ?: return null)
    }
    return DoubleColumnStorage(builder.build(), nulls)
}

public fun List<*>.toFloatStorageOrNull(): FloatColumnStorage? {
    val builder = ImmutableFloatArray.Builder(size)
    val nulls = collectNulls({ builder.add(0f) }) { value ->
        builder.add(value as? Float ?: return null)
    }
    return FloatColumnStorage(builder.build(), nulls)
}

public fun List<*>.toShortStorageOrNull(): ShortColumnStorage? {
    val builder = ImmutableShortArray.Builder(size)
    val nulls = collectNulls({ builder.add(0) }) { value ->
        builder.add(value as? Short ?: return null)
    }
    return ShortColumnStorage(builder.build(), nulls)
}

public fun List<*>.toByteStorageOrNull(): ByteColumnStorage? {
    val builder = ImmutableByteArray.Builder(size)
    val nulls = collectNulls({ builder.add(0) }) { value ->
        builder.add(value as? Byte ?: return null)
    }
    return ByteColumnStorage(builder.build(), nulls)
}

public fun List<*>.toCharStorageOrNull(): CharColumnStorage? {
    val builder = ImmutableCharArray.Builder(size)
    val nulls = collectNulls({ builder.add(Char(0)) }) { value ->
        builder.add(value as? Char ?: return null)
    }
    return CharColumnStorage(builder.build(), nulls)
}

public fun List<*>.toBooleanStorageOrNull(): BooleanColumnStorage? {
    val builder = ImmutableBooleanArray.Builder(size)
    val nulls = collectNulls({ builder.add(false) }) { value ->
        builder.add(value as? Boolean ?: return null)
    }
    return BooleanColumnStorage(builder.build(), nulls)
}

// endregion

// region storage from arrays
// For readers that collect values in (growable) arrays themselves, like the CSV reader.
// The first `size` values are copied once, and the `null` values marked in `nulls` go into a NullMask.
// The values at those indices don't matter.

private fun BitSet?.hasNullsBelow(size: Int): Boolean = this != null && nextSetBit(0) in 0..<size

public fun intColumnStorage(values: IntArray, size: Int, nulls: BitSet?): ColumnStorage<Int?> =
    IntColumnStorage(ImmutableIntArray.copyFrom(values, 0, size), NullMask.of(nulls, size))

public fun longColumnStorage(values: LongArray, size: Int, nulls: BitSet?): ColumnStorage<Long?> =
    LongColumnStorage(ImmutableLongArray.copyFrom(values, 0, size), NullMask.of(nulls, size))

public fun doubleColumnStorage(values: DoubleArray, size: Int, nulls: BitSet?): ColumnStorage<Double?> =
    DoubleColumnStorage(ImmutableDoubleArray.copyFrom(values, 0, size), NullMask.of(nulls, size))

public fun floatColumnStorage(values: FloatArray, size: Int, nulls: BitSet?): ColumnStorage<Float?> =
    FloatColumnStorage(ImmutableFloatArray.copyFrom(values, 0, size), NullMask.of(nulls, size))

public fun shortColumnStorage(values: ShortArray, size: Int, nulls: BitSet?): ColumnStorage<Short?> =
    ShortColumnStorage(ImmutableShortArray.copyFrom(values, 0, size), NullMask.of(nulls, size))

public fun byteColumnStorage(values: ByteArray, size: Int, nulls: BitSet?): ColumnStorage<Byte?> =
    ByteColumnStorage(ImmutableByteArray.copyFrom(values, 0, size), NullMask.of(nulls, size))

public fun charColumnStorage(values: CharArray, size: Int, nulls: BitSet?): ColumnStorage<Char?> =
    CharColumnStorage(ImmutableCharArray.copyFrom(values, 0, size), NullMask.of(nulls, size))

/** The values at the indices set in [<code>nulls</code>][nulls] are `null`; the other values must not be `null`. */
public fun <T> objectColumnStorage(values: Array<out T>, size: Int, nulls: BitSet?): ColumnStorage<T?> =
    ObjectColumnStorage(
        ImmutableArray(size) { if (nulls != null && nulls[it]) null else values[it] },
        hasNulls = nulls.hasNullsBelow(size),
    )

// endregion
