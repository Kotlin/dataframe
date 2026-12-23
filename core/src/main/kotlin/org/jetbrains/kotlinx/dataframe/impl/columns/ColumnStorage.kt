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
import com.danrusu.pods4k.immutableArrays.toMutableArray
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.documentation.ExcludeFromSources
import java.util.BitSet
import kotlin.reflect.KClass
import kotlin.reflect.KType

/**
 * Storage of the values of a [DataColumnImpl]: a read-only [List] view over an
 * [Immutable Array](https://github.com/daniel-rusu/pods4k/tree/main/immutable-arrays).
 *
 * The backing array cannot be modified, not even after a downcast to [MutableList], so columns can safely
 * share their storage (e.g. after `rename` or `changeType`), and [DataColumnImpl.values] doesn't need a defensive
 * copy or wrapper.
 *
 * Columns of primitive types ([Int], [Long], [Double], [Boolean], ...) are stored in primitive
 * arrays (e.g. [ImmutableIntArray]), which saves the object header and reference of every boxed cell value.
 * Nullable primitives too: the positions of their `null` values are kept in a [NullMask] (one bit per value),
 * which storage without `null` values doesn't have at all.
 * All other columns are stored in an [ImmutableArray] of references.
 *
 * Create it with [toColumnStorage] from an existing list, or with a [ColumnStorageBuilder] to collect values
 * without an intermediate list.
 */
public sealed class ColumnStorage<out T> :
    AbstractList<T>(),
    RandomAccess {

    /**
     * Copies the values at [indices] into new storage of the same kind.
     * Primitive values are copied without boxing.
     */
    public abstract fun slice(indices: IntArray): ColumnStorage<T>

    /** Copies the values in [range] into new storage of the same kind, see [slice]. */
    public abstract fun slice(range: IntRange): ColumnStorage<T>

    /** Copies the values at [indices] into new storage of the same kind, see [slice]. */
    public fun slice(indices: Collection<Int>): ColumnStorage<T> =
        slice(if (indices is RowIndices) indices.array else indices.toIntArray())

    /** Whether any value is `null`. Doesn't search: every storage knows it from when it was created. */
    public abstract fun hasNulls(): Boolean

    /** Whether the value at [index] is `null`; for primitive storage, without boxing the value. */
    public open fun isNull(index: Int): Boolean = get(index) == null
}

/**
 * Storage of references.
 *
 * @param hasNulls whether [array] contains `null`. As the array is immutable, this is determined once,
 *   by whoever fills the array: they visit every value anyway.
 * @param keptForPrimitiveTypes whether this storage, and the storage sliced from it, is kept as is for a column of a
 *   primitive type, instead of being copied into primitive storage (see [toColumnStorage]). Only for tests that
 *   compare the fast paths over primitive storage with the general path, over the same values in object storage.
 */
public class ObjectColumnStorage<T> internal constructor(
    private val array: ImmutableArray<T>,
    private val hasNulls: Boolean,
    internal val keptForPrimitiveTypes: Boolean,
) : ColumnStorage<T>() {

    public constructor(array: ImmutableArray<T>, hasNulls: Boolean) : this(array, hasNulls, false)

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
        return ObjectColumnStorage(builder.build(), hasNulls, keptForPrimitiveTypes)
    }

    override fun hasNulls(): Boolean = hasNulls
}

/**
 * Storage of primitive values ([Int], [Double], [Boolean], ...) in an array of that primitive type,
 * with the positions of `null` values in [nulls] (where the array holds a placeholder).
 *
 * Besides the boxed [get], each subclass reads its values unboxed (`getInt`, `getDouble`, ...), which throw for
 * `null` values. To read a column that may also have other storage, use the extensions like
 * [ColumnStorage.getInt][getInt] instead, which fall back to the boxed value.
 */
public sealed class PrimitiveColumnStorage<out T : Any>(
    /** The positions of the `null` values; `null` if there are none. */
    @PublishedApi internal val nulls: NullMask?,
) : ColumnStorage<T?>() {

    /** The class of the values, like [Int] for [IntColumnStorage]. */
    public abstract val valueClass: KClass<out T>

    // `get` is implemented by each kind of storage, reading its array directly (which also checks the bounds) and
    // boxing the value only once it's known not to be `null`: that's what lets the JIT remove the boxing
    // when the caller unboxes the value right away.
    abstract override fun get(index: Int): T?

    final override fun isNull(index: Int): Boolean = nulls != null && nulls[index]

    final override fun hasNulls(): Boolean = nulls != null

    /**
     * Compares the values at [index] and [otherIndex] like [compareTo] of the boxed values,
     * so floating point numbers by their total order (`-0.0 < 0.0`, `NaN` is the largest), without boxing them.
     * Doesn't check for `null`.
     */
    public abstract fun compareAt(index: Int, otherIndex: Int): Int

    final override fun slice(indices: IntArray): PrimitiveColumnStorage<T> =
        copy(indices.size, nulls?.slice(indices)) { indices[it] }

    final override fun slice(range: IntRange): PrimitiveColumnStorage<T> =
        copy(range.length, nulls?.slice(range)) { range.first + it }

    /** New storage of the same kind of [size] values: the values at [sourceIndex], with [nulls]. */
    internal abstract fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): PrimitiveColumnStorage<T>
}

/** Storage of primitive numbers: [Int], [Long], [Double], [Float], [Short], and [Byte]. */
public sealed class NumberColumnStorage<out T : Number>(nulls: NullMask?) : PrimitiveColumnStorage<T>(nulls)

/**
 * The values of this column if they are stored as [PrimitiveColumnStorage] of the type of the column, else `null`.
 * The type of the values isn't checked outside debug mode (#713), so only then does a fast path over the storage
 * give the same result as reading the values as a sequence of the column's type.
 */
internal fun DataColumn<*>.primitiveStorageOrNull(): PrimitiveColumnStorage<*>? =
    (values() as? PrimitiveColumnStorage<*>)?.takeIf { it.valueClass == type().classifier }

/** The values of this column if they are stored as [NumberColumnStorage] of the type of the column, else `null`. */
internal fun DataColumn<*>.numberStorageOrNull(): NumberColumnStorage<*>? =
    primitiveStorageOrNull() as? NumberColumnStorage<*>

/**
 * Row indices in an [IntArray], as a list, to select rows with, like in [DataColumn.get]:
 * [ColumnStorage.slice] reads them without boxing them.
 */
@PublishedApi
internal class RowIndices(
    @JvmField val array: IntArray,
) : AbstractList<Int>(),
    RandomAccess {
    override val size: Int get() = array.size

    override fun get(index: Int): Int = array[index]
}

/**
 * Tests the value at an index, without boxing the index.
 *
 * A `fun interface` rather than a function type: a function type is called through the generic
 * `Function1.invoke(Any?)`, which boxes the index, wherever the predicate is a value instead of a lambda
 * passed to an inline function.
 */
internal fun interface IndexPredicate {
    operator fun invoke(index: Int): Boolean
}

/** The indices of `0..<size` for which [predicate] holds, in order. */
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

/** Storage of [Int] values in an [ImmutableIntArray], see [PrimitiveColumnStorage]. */
public class IntColumnStorage(private val array: ImmutableIntArray, nulls: NullMask? = null) :
    NumberColumnStorage<Int>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Int> get() = Int::class

    /**
     * The value at [index], unboxed.
     *
     * @throws NullPointerException if the value is `null` (see [isNull]).
     */
    public fun getInt(index: Int): Int {
        if (isNull(index)) throwNullAt(index)
        return array[index]
    }

    /**
     * The value at [index], unboxed like [getInt], but without checking for `null`: a placeholder if it's `null`.
     * For loops that check [isNull] themselves.
     */
    internal fun getUnboxed(index: Int): Int = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [isNull]). */
    public fun toIntArray(): IntArray = array.toMutableArray()

    override fun get(index: Int): Int? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): IntColumnStorage {
        val builder = ImmutableIntArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return IntColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [Long] values in an [ImmutableLongArray], see [PrimitiveColumnStorage]. */
public class LongColumnStorage(private val array: ImmutableLongArray, nulls: NullMask? = null) :
    NumberColumnStorage<Long>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Long> get() = Long::class

    /**
     * The value at [index], unboxed.
     *
     * @throws NullPointerException if the value is `null` (see [isNull]).
     */
    public fun getLong(index: Int): Long {
        if (isNull(index)) throwNullAt(index)
        return array[index]
    }

    /**
     * The value at [index], unboxed like [getLong], but without checking for `null`: a placeholder if it's `null`.
     * For loops that check [isNull] themselves.
     */
    internal fun getUnboxed(index: Int): Long = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [isNull]). */
    public fun toLongArray(): LongArray = array.toMutableArray()

    override fun get(index: Int): Long? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): LongColumnStorage {
        val builder = ImmutableLongArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return LongColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [Double] values in an [ImmutableDoubleArray], see [PrimitiveColumnStorage]. */
public class DoubleColumnStorage(private val array: ImmutableDoubleArray, nulls: NullMask? = null) :
    NumberColumnStorage<Double>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Double> get() = Double::class

    /**
     * The value at [index], unboxed.
     *
     * @throws NullPointerException if the value is `null` (see [isNull]).
     */
    public fun getDouble(index: Int): Double {
        if (isNull(index)) throwNullAt(index)
        return array[index]
    }

    /**
     * The value at [index], unboxed like [getDouble], but without checking for `null`: a placeholder if it's `null`.
     * For loops that check [isNull] themselves.
     */
    internal fun getUnboxed(index: Int): Double = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [isNull]). */
    public fun toDoubleArray(): DoubleArray = array.toMutableArray()

    override fun get(index: Int): Double? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): DoubleColumnStorage {
        val builder = ImmutableDoubleArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return DoubleColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [Float] values in an [ImmutableFloatArray], see [PrimitiveColumnStorage]. */
public class FloatColumnStorage(private val array: ImmutableFloatArray, nulls: NullMask? = null) :
    NumberColumnStorage<Float>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Float> get() = Float::class

    /**
     * The value at [index], unboxed.
     *
     * @throws NullPointerException if the value is `null` (see [isNull]).
     */
    public fun getFloat(index: Int): Float {
        if (isNull(index)) throwNullAt(index)
        return array[index]
    }

    /**
     * The value at [index], unboxed like [getFloat], but without checking for `null`: a placeholder if it's `null`.
     * For loops that check [isNull] themselves.
     */
    internal fun getUnboxed(index: Int): Float = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [isNull]). */
    public fun toFloatArray(): FloatArray = array.toMutableArray()

    override fun get(index: Int): Float? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): FloatColumnStorage {
        val builder = ImmutableFloatArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return FloatColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [Short] values in an [ImmutableShortArray], see [PrimitiveColumnStorage]. */
public class ShortColumnStorage(private val array: ImmutableShortArray, nulls: NullMask? = null) :
    NumberColumnStorage<Short>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Short> get() = Short::class

    /**
     * The value at [index], unboxed.
     *
     * @throws NullPointerException if the value is `null` (see [isNull]).
     */
    public fun getShort(index: Int): Short {
        if (isNull(index)) throwNullAt(index)
        return array[index]
    }

    /**
     * The value at [index], unboxed like [getShort], but without checking for `null`: a placeholder if it's `null`.
     * For loops that check [isNull] themselves.
     */
    internal fun getUnboxed(index: Int): Short = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [isNull]). */
    public fun toShortArray(): ShortArray = array.toMutableArray()

    override fun get(index: Int): Short? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): ShortColumnStorage {
        val builder = ImmutableShortArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return ShortColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [Byte] values in an [ImmutableByteArray], see [PrimitiveColumnStorage]. */
public class ByteColumnStorage(private val array: ImmutableByteArray, nulls: NullMask? = null) :
    NumberColumnStorage<Byte>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Byte> get() = Byte::class

    /**
     * The value at [index], unboxed.
     *
     * @throws NullPointerException if the value is `null` (see [isNull]).
     */
    public fun getByte(index: Int): Byte {
        if (isNull(index)) throwNullAt(index)
        return array[index]
    }

    /**
     * The value at [index], unboxed like [getByte], but without checking for `null`: a placeholder if it's `null`.
     * For loops that check [isNull] themselves.
     */
    internal fun getUnboxed(index: Int): Byte = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [isNull]). */
    public fun toByteArray(): ByteArray = array.toMutableArray()

    override fun get(index: Int): Byte? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): ByteColumnStorage {
        val builder = ImmutableByteArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return ByteColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [Char] values in an [ImmutableCharArray], see [PrimitiveColumnStorage]. */
public class CharColumnStorage(private val array: ImmutableCharArray, nulls: NullMask? = null) :
    PrimitiveColumnStorage<Char>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Char> get() = Char::class

    /**
     * The value at [index], unboxed.
     *
     * @throws NullPointerException if the value is `null` (see [isNull]).
     */
    public fun getChar(index: Int): Char {
        if (isNull(index)) throwNullAt(index)
        return array[index]
    }

    /**
     * The value at [index], unboxed like [getChar], but without checking for `null`: a placeholder if it's `null`.
     * For loops that check [isNull] themselves.
     */
    internal fun getUnboxed(index: Int): Char = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [isNull]). */
    public fun toCharArray(): CharArray = array.toMutableArray()

    override fun get(index: Int): Char? = array[index].let { if (isNull(index)) null else it }

    override fun compareAt(index: Int, otherIndex: Int): Int = array[index].compareTo(array[otherIndex])

    override fun copy(size: Int, nulls: NullMask?, sourceIndex: SourceIndex): CharColumnStorage {
        val builder = ImmutableCharArray.Builder(size)
        for (i in 0..<size) builder.add(array[sourceIndex.of(i)])
        return CharColumnStorage(builder.build(), nulls)
    }
}

/** Storage of [Boolean] values in an [ImmutableBooleanArray], see [PrimitiveColumnStorage]. */
public class BooleanColumnStorage(private val array: ImmutableBooleanArray, nulls: NullMask? = null) :
    PrimitiveColumnStorage<Boolean>(nulls) {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override val valueClass: KClass<Boolean> get() = Boolean::class

    /**
     * The value at [index], unboxed.
     *
     * @throws NullPointerException if the value is `null` (see [isNull]).
     */
    public fun getBoolean(index: Int): Boolean {
        if (isNull(index)) throwNullAt(index)
        return array[index]
    }

    /**
     * The value at [index], unboxed like [getBoolean], but without checking for `null`: a placeholder if it's `null`.
     * For loops that check [isNull] themselves.
     */
    internal fun getUnboxed(index: Int): Boolean = array[index]

    /** The values copied into a new array, with placeholders where they're `null` (see [isNull]). */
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
 * Returns these values as [ColumnStorage] for a column of [type].
 *
 * A primitive array is used when [type] is a primitive type, nullable or not, and all values actually are of that
 * type (or `null`), so also when there are no values at all, or only `null` values.
 * The values are checked because the column type is not validated outside debug mode
 * (see [Issue #713](https://github.com/Kotlin/dataframe/issues/713)): in case of a mismatch, the values are
 * stored as references, like before.
 *
 * Existing [ColumnStorage] is returned as is (it's immutable, so it can be shared), unless it stores values of a
 * primitive [type] as references: then they're copied into a primitive array, so that a column of a primitive type
 * always has primitive storage, whichever way it was created.
 * Any other list is copied.
 */
@Suppress("UNCHECKED_CAST")
public fun <T> List<T>.toColumnStorage(type: KType): ColumnStorage<T> {
    if (this is PrimitiveColumnStorage<*> || (this is ObjectColumnStorage<*> && keptForPrimitiveTypes)) {
        return this as ColumnStorage<T>
    }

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
    return when {
        primitiveStorage != null -> primitiveStorage as ColumnStorage<T>
        this is ColumnStorage<T> -> this
        isEmpty() -> emptyColumnStorage()
        else -> toObjectStorage()
    }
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

// region unboxed getters

/**
 * The value at [index\], cast to [{@get [UnboxedGetterDocs.TYPE]}], without boxing it if it's stored in
 * [{@get [UnboxedGetterDocs.TYPE]}ColumnStorage].
 *
 * A column of type `{@get [UnboxedGetterDocs.TYPE]}` or `{@get [UnboxedGetterDocs.TYPE]}?` always has that storage,
 * as long as its values really are `{@get [UnboxedGetterDocs.TYPE]}`s (see [toColumnStorage]).
 * Any other storage, like that of a column that was only [cast][org.jetbrains.kotlinx.dataframe.api.cast]
 * to `{@get [UnboxedGetterDocs.TYPE]}`, gets the boxed value and casts it: so this gives the same value as
 * `get(index) as {@get [UnboxedGetterDocs.TYPE]}` in every storage, and only skips the boxing where it can.
 *
 * @throws NullPointerException if the value is `null`.
 * @throws ClassCastException if the value is not of type [{@get [UnboxedGetterDocs.TYPE]}].
 */
@ExcludeFromSources
internal interface UnboxedGetterDocs {

    // The primitive type, like `Int`
    @ExcludeFromSources
    typealias TYPE = Nothing
}

internal fun throwNullAt(index: Int): Nothing = throw NullPointerException("The value at index $index is null")

/** @include [UnboxedGetterDocs] {@set [UnboxedGetterDocs.TYPE] Int} */
public fun ColumnStorage<Int?>.getInt(index: Int): Int =
    if (this is IntColumnStorage) getInt(index) else (get(index) ?: throwNullAt(index)) as Int

/** @include [UnboxedGetterDocs] {@set [UnboxedGetterDocs.TYPE] Long} */
public fun ColumnStorage<Long?>.getLong(index: Int): Long =
    if (this is LongColumnStorage) getLong(index) else (get(index) ?: throwNullAt(index)) as Long

/** @include [UnboxedGetterDocs] {@set [UnboxedGetterDocs.TYPE] Double} */
public fun ColumnStorage<Double?>.getDouble(index: Int): Double =
    if (this is DoubleColumnStorage) getDouble(index) else (get(index) ?: throwNullAt(index)) as Double

/** @include [UnboxedGetterDocs] {@set [UnboxedGetterDocs.TYPE] Float} */
public fun ColumnStorage<Float?>.getFloat(index: Int): Float =
    if (this is FloatColumnStorage) getFloat(index) else (get(index) ?: throwNullAt(index)) as Float

/** @include [UnboxedGetterDocs] {@set [UnboxedGetterDocs.TYPE] Short} */
public fun ColumnStorage<Short?>.getShort(index: Int): Short =
    if (this is ShortColumnStorage) getShort(index) else (get(index) ?: throwNullAt(index)) as Short

/** @include [UnboxedGetterDocs] {@set [UnboxedGetterDocs.TYPE] Byte} */
public fun ColumnStorage<Byte?>.getByte(index: Int): Byte =
    if (this is ByteColumnStorage) getByte(index) else (get(index) ?: throwNullAt(index)) as Byte

/** @include [UnboxedGetterDocs] {@set [UnboxedGetterDocs.TYPE] Char} */
public fun ColumnStorage<Char?>.getChar(index: Int): Char =
    if (this is CharColumnStorage) getChar(index) else (get(index) ?: throwNullAt(index)) as Char

/** @include [UnboxedGetterDocs] {@set [UnboxedGetterDocs.TYPE] Boolean} */
public fun ColumnStorage<Boolean?>.getBoolean(index: Int): Boolean =
    if (this is BooleanColumnStorage) getBoolean(index) else (get(index) ?: throwNullAt(index)) as Boolean

// endregion

// region primitive storage
// Each returns `null` if a value is neither `null` nor of the primitive type,
// so the caller can fall back to object storage.

/**
 * Calls [addValue] for each value that is not `null` and [addNull] for each `null` value,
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

/** The values at the indices set in [nulls] are `null`; the other values must not be `null`. */
public fun <T> objectColumnStorage(values: Array<out T>, size: Int, nulls: BitSet?): ColumnStorage<T?> =
    ObjectColumnStorage(
        ImmutableArray(size) { if (nulls != null && nulls[it]) null else values[it] },
        hasNulls = nulls.hasNullsBelow(size),
    )

// endregion
