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
import java.util.BitSet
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
     * Copies the values at [indices] (which has [size] elements) into new storage of the same kind.
     * Primitive values are copied without boxing.
     */
    public abstract fun slice(indices: Iterable<Int>, size: Int): ColumnStorage<T>

    public fun slice(indices: Collection<Int>): ColumnStorage<T> = slice(indices, indices.size)

    public fun slice(range: IntRange): ColumnStorage<T> =
        slice(range, if (range.isEmpty()) 0 else range.last - range.first + 1)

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
 */
public class ObjectColumnStorage<T>(private val array: ImmutableArray<T>, private val hasNulls: Boolean) :
    ColumnStorage<T>() {
    override val size: Int get() = array.size

    override fun get(index: Int): T = array[index]

    override fun slice(indices: Iterable<Int>, size: Int): ObjectColumnStorage<T> {
        val builder = ImmutableArray.Builder<T>(size)
        var hasNulls = false
        for (i in indices) {
            val value = array[i]
            if (value == null) hasNulls = true
            builder.add(value)
        }
        return ObjectColumnStorage(builder.build(), hasNulls)
    }

    override fun hasNulls(): Boolean = hasNulls
}

/**
 * Storage of [Int] values in an [ImmutableIntArray], with the positions of `null` values in [nulls]
 * (where the array holds a placeholder).
 */
public class IntColumnStorage(private val array: ImmutableIntArray, private val nulls: NullMask? = null) :
    ColumnStorage<Int?>() {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override fun get(index: Int): Int? {
        val value = array[index]
        return if (nulls != null && nulls[index]) null else value
    }

    override fun isNull(index: Int): Boolean = nulls != null && nulls[index]

    override fun slice(indices: Iterable<Int>, size: Int): IntColumnStorage {
        val builder = ImmutableIntArray.Builder(size)
        val nulls = nulls.slice(indices, size) { builder.add(array[it]) }
        return IntColumnStorage(builder.build(), nulls)
    }

    override fun hasNulls(): Boolean = nulls != null
}

/**
 * Storage of [Long] values in an [ImmutableLongArray], with the positions of `null` values in [nulls]
 * (where the array holds a placeholder).
 */
public class LongColumnStorage(private val array: ImmutableLongArray, private val nulls: NullMask? = null) :
    ColumnStorage<Long?>() {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override fun get(index: Int): Long? {
        val value = array[index]
        return if (nulls != null && nulls[index]) null else value
    }

    override fun isNull(index: Int): Boolean = nulls != null && nulls[index]

    override fun slice(indices: Iterable<Int>, size: Int): LongColumnStorage {
        val builder = ImmutableLongArray.Builder(size)
        val nulls = nulls.slice(indices, size) { builder.add(array[it]) }
        return LongColumnStorage(builder.build(), nulls)
    }

    override fun hasNulls(): Boolean = nulls != null
}

/**
 * Storage of [Double] values in an [ImmutableDoubleArray], with the positions of `null` values in [nulls]
 * (where the array holds a placeholder).
 */
public class DoubleColumnStorage(private val array: ImmutableDoubleArray, private val nulls: NullMask? = null) :
    ColumnStorage<Double?>() {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override fun get(index: Int): Double? {
        val value = array[index]
        return if (nulls != null && nulls[index]) null else value
    }

    override fun isNull(index: Int): Boolean = nulls != null && nulls[index]

    override fun slice(indices: Iterable<Int>, size: Int): DoubleColumnStorage {
        val builder = ImmutableDoubleArray.Builder(size)
        val nulls = nulls.slice(indices, size) { builder.add(array[it]) }
        return DoubleColumnStorage(builder.build(), nulls)
    }

    override fun hasNulls(): Boolean = nulls != null
}

/**
 * Storage of [Float] values in an [ImmutableFloatArray], with the positions of `null` values in [nulls]
 * (where the array holds a placeholder).
 */
public class FloatColumnStorage(private val array: ImmutableFloatArray, private val nulls: NullMask? = null) :
    ColumnStorage<Float?>() {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override fun get(index: Int): Float? {
        val value = array[index]
        return if (nulls != null && nulls[index]) null else value
    }

    override fun isNull(index: Int): Boolean = nulls != null && nulls[index]

    override fun slice(indices: Iterable<Int>, size: Int): FloatColumnStorage {
        val builder = ImmutableFloatArray.Builder(size)
        val nulls = nulls.slice(indices, size) { builder.add(array[it]) }
        return FloatColumnStorage(builder.build(), nulls)
    }

    override fun hasNulls(): Boolean = nulls != null
}

/**
 * Storage of [Short] values in an [ImmutableShortArray], with the positions of `null` values in [nulls]
 * (where the array holds a placeholder).
 */
public class ShortColumnStorage(private val array: ImmutableShortArray, private val nulls: NullMask? = null) :
    ColumnStorage<Short?>() {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override fun get(index: Int): Short? {
        val value = array[index]
        return if (nulls != null && nulls[index]) null else value
    }

    override fun isNull(index: Int): Boolean = nulls != null && nulls[index]

    override fun slice(indices: Iterable<Int>, size: Int): ShortColumnStorage {
        val builder = ImmutableShortArray.Builder(size)
        val nulls = nulls.slice(indices, size) { builder.add(array[it]) }
        return ShortColumnStorage(builder.build(), nulls)
    }

    override fun hasNulls(): Boolean = nulls != null
}

/**
 * Storage of [Byte] values in an [ImmutableByteArray], with the positions of `null` values in [nulls]
 * (where the array holds a placeholder).
 */
public class ByteColumnStorage(private val array: ImmutableByteArray, private val nulls: NullMask? = null) :
    ColumnStorage<Byte?>() {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override fun get(index: Int): Byte? {
        val value = array[index]
        return if (nulls != null && nulls[index]) null else value
    }

    override fun isNull(index: Int): Boolean = nulls != null && nulls[index]

    override fun slice(indices: Iterable<Int>, size: Int): ByteColumnStorage {
        val builder = ImmutableByteArray.Builder(size)
        val nulls = nulls.slice(indices, size) { builder.add(array[it]) }
        return ByteColumnStorage(builder.build(), nulls)
    }

    override fun hasNulls(): Boolean = nulls != null
}

/**
 * Storage of [Char] values in an [ImmutableCharArray], with the positions of `null` values in [nulls]
 * (where the array holds a placeholder).
 */
public class CharColumnStorage(private val array: ImmutableCharArray, private val nulls: NullMask? = null) :
    ColumnStorage<Char?>() {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override fun get(index: Int): Char? {
        val value = array[index]
        return if (nulls != null && nulls[index]) null else value
    }

    override fun isNull(index: Int): Boolean = nulls != null && nulls[index]

    override fun slice(indices: Iterable<Int>, size: Int): CharColumnStorage {
        val builder = ImmutableCharArray.Builder(size)
        val nulls = nulls.slice(indices, size) { builder.add(array[it]) }
        return CharColumnStorage(builder.build(), nulls)
    }

    override fun hasNulls(): Boolean = nulls != null
}

/**
 * Storage of [Boolean] values in an [ImmutableBooleanArray], with the positions of `null` values in [nulls]
 * (where the array holds a placeholder).
 */
public class BooleanColumnStorage(private val array: ImmutableBooleanArray, private val nulls: NullMask? = null) :
    ColumnStorage<Boolean?>() {
    init {
        requireMatchingSize(nulls, array.size)
    }

    override val size: Int get() = array.size

    override fun get(index: Int): Boolean? {
        val value = array[index]
        return if (nulls != null && nulls[index]) null else value
    }

    override fun isNull(index: Int): Boolean = nulls != null && nulls[index]

    override fun slice(indices: Iterable<Int>, size: Int): BooleanColumnStorage {
        val builder = ImmutableBooleanArray.Builder(size)
        val nulls = nulls.slice(indices, size) { builder.add(array[it]) }
        return BooleanColumnStorage(builder.build(), nulls)
    }

    override fun hasNulls(): Boolean = nulls != null
}

private fun requireMatchingSize(nulls: NullMask?, size: Int) {
    require(nulls == null || nulls.size == size) { "Null mask of size ${nulls!!.size} for $size values" }
}

private val emptyStorage: ColumnStorage<Nothing> = ObjectColumnStorage(emptyImmutableArray(), hasNulls = false)

public fun <T> emptyColumnStorage(): ColumnStorage<T> = emptyStorage

/**
 * Returns these values as [ColumnStorage] for a column of [type].
 *
 * Existing [ColumnStorage] is returned as is (it's immutable, so it can be shared); any other list is copied.
 *
 * A primitive array is used when [type] is a primitive type, nullable or not, and all values actually are of that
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
