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
import kotlin.reflect.KType

/**
 * Storage of the values of a [<code>DataColumnImpl</code>][DataColumnImpl]: a read-only [<code>List</code>][List] view over an
 * [Immutable Array](https://github.com/daniel-rusu/pods4k/tree/main/immutable-arrays).
 *
 * The backing array cannot be modified, not even after a downcast to [<code>MutableList</code>][MutableList], so columns can safely
 * share their storage (e.g. after `rename` or `changeType`), and [<code>DataColumnImpl.values</code>][DataColumnImpl.values] doesn't need a defensive
 * copy or wrapper.
 *
 * Columns of non-nullable primitive types ([<code>Int</code>][Int], [<code>Long</code>][Long], [<code>Double</code>][Double], [<code>Boolean</code>][Boolean], ...) are stored in primitive
 * arrays (e.g. [<code>ImmutableIntArray</code>][ImmutableIntArray]), which saves the object header and reference of every boxed cell value.
 * All other columns, including nullable primitives, are stored in an [<code>ImmutableArray</code>][ImmutableArray] of references.
 *
 * Create it with [<code>toColumnStorage</code>][toColumnStorage].
 */
internal sealed class ColumnStorage<T> :
    AbstractList<T>(),
    RandomAccess {

    /**
     * Copies the values at [<code>indices</code>][indices] (which has [<code>size</code>][size] elements) into new storage of the same kind.
     * Primitive values are copied without boxing.
     */
    abstract fun slice(indices: Iterable<Int>, size: Int): ColumnStorage<T>

    fun slice(indices: Collection<Int>): ColumnStorage<T> = slice(indices, indices.size)

    fun slice(range: IntRange): ColumnStorage<T> =
        slice(range, if (range.isEmpty()) 0 else range.last - range.first + 1)

    /** Whether any value is `null`. Primitive storage never contains `null`. */
    open fun hasNulls(): Boolean = false
}

internal class ObjectColumnStorage<T>(private val array: ImmutableArray<T>) : ColumnStorage<T>() {
    override val size: Int get() = array.size

    override fun get(index: Int): T = array[index]

    override fun slice(indices: Iterable<Int>, size: Int): ObjectColumnStorage<T> {
        val builder = ImmutableArray.Builder<T>(size)
        for (i in indices) builder.add(array[i])
        return ObjectColumnStorage(builder.build())
    }

    override fun hasNulls(): Boolean = array.any { it == null }
}

internal class IntColumnStorage(private val array: ImmutableIntArray) : ColumnStorage<Int>() {
    override val size: Int get() = array.size

    override fun get(index: Int): Int = array[index]

    override fun slice(indices: Iterable<Int>, size: Int): IntColumnStorage {
        val builder = ImmutableIntArray.Builder(size)
        for (i in indices) builder.add(array[i])
        return IntColumnStorage(builder.build())
    }
}

internal class LongColumnStorage(private val array: ImmutableLongArray) : ColumnStorage<Long>() {
    override val size: Int get() = array.size

    override fun get(index: Int): Long = array[index]

    override fun slice(indices: Iterable<Int>, size: Int): LongColumnStorage {
        val builder = ImmutableLongArray.Builder(size)
        for (i in indices) builder.add(array[i])
        return LongColumnStorage(builder.build())
    }
}

internal class DoubleColumnStorage(private val array: ImmutableDoubleArray) : ColumnStorage<Double>() {
    override val size: Int get() = array.size

    override fun get(index: Int): Double = array[index]

    override fun slice(indices: Iterable<Int>, size: Int): DoubleColumnStorage {
        val builder = ImmutableDoubleArray.Builder(size)
        for (i in indices) builder.add(array[i])
        return DoubleColumnStorage(builder.build())
    }
}

internal class FloatColumnStorage(private val array: ImmutableFloatArray) : ColumnStorage<Float>() {
    override val size: Int get() = array.size

    override fun get(index: Int): Float = array[index]

    override fun slice(indices: Iterable<Int>, size: Int): FloatColumnStorage {
        val builder = ImmutableFloatArray.Builder(size)
        for (i in indices) builder.add(array[i])
        return FloatColumnStorage(builder.build())
    }
}

internal class ShortColumnStorage(private val array: ImmutableShortArray) : ColumnStorage<Short>() {
    override val size: Int get() = array.size

    override fun get(index: Int): Short = array[index]

    override fun slice(indices: Iterable<Int>, size: Int): ShortColumnStorage {
        val builder = ImmutableShortArray.Builder(size)
        for (i in indices) builder.add(array[i])
        return ShortColumnStorage(builder.build())
    }
}

internal class ByteColumnStorage(private val array: ImmutableByteArray) : ColumnStorage<Byte>() {
    override val size: Int get() = array.size

    override fun get(index: Int): Byte = array[index]

    override fun slice(indices: Iterable<Int>, size: Int): ByteColumnStorage {
        val builder = ImmutableByteArray.Builder(size)
        for (i in indices) builder.add(array[i])
        return ByteColumnStorage(builder.build())
    }
}

internal class CharColumnStorage(private val array: ImmutableCharArray) : ColumnStorage<Char>() {
    override val size: Int get() = array.size

    override fun get(index: Int): Char = array[index]

    override fun slice(indices: Iterable<Int>, size: Int): CharColumnStorage {
        val builder = ImmutableCharArray.Builder(size)
        for (i in indices) builder.add(array[i])
        return CharColumnStorage(builder.build())
    }
}

internal class BooleanColumnStorage(private val array: ImmutableBooleanArray) : ColumnStorage<Boolean>() {
    override val size: Int get() = array.size

    override fun get(index: Int): Boolean = array[index]

    override fun slice(indices: Iterable<Int>, size: Int): BooleanColumnStorage {
        val builder = ImmutableBooleanArray.Builder(size)
        for (i in indices) builder.add(array[i])
        return BooleanColumnStorage(builder.build())
    }
}

private val emptyStorage: ColumnStorage<Nothing> = ObjectColumnStorage(emptyImmutableArray())

/**
 * Returns these values as [<code>ColumnStorage</code>][ColumnStorage] for a column of [<code>type</code>][type].
 *
 * Existing [<code>ColumnStorage</code>][ColumnStorage] is returned as is (it's immutable, so it can be shared); any other list is copied.
 *
 * A primitive array is used when [<code>type</code>][type] is a non-nullable primitive type and all values actually are of that type.
 * The values are checked because the column type is not validated outside debug mode
 * (see [Issue #713](https://github.com/Kotlin/dataframe/issues/713)): in case of a mismatch, the values are
 * stored as references, like before.
 */
@Suppress("UNCHECKED_CAST")
internal fun <T> List<T>.toColumnStorage(type: KType): ColumnStorage<T> {
    if (this is ColumnStorage<T>) return this
    if (isEmpty()) return emptyStorage as ColumnStorage<T>

    val primitiveStorage = if (type.isMarkedNullable) {
        null
    } else {
        when (type.classifier) {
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
    }
    return primitiveStorage as ColumnStorage<T>? ?: toObjectStorage()
}

private fun <T> List<T>.toObjectStorage(): ColumnStorage<T> {
    // the builder hands over its array without copying when it's exactly full
    val builder = ImmutableArray.Builder<T>(size)
    for (value in this) builder.add(value)
    return ObjectColumnStorage(builder.build())
}

// region primitive storage
// Each returns `null` if a value is not of the primitive type, so the caller can fall back to object storage.

private fun List<*>.toIntStorageOrNull(): IntColumnStorage? {
    val builder = ImmutableIntArray.Builder(size)
    for (value in this) builder.add(value as? Int ?: return null)
    return IntColumnStorage(builder.build())
}

private fun List<*>.toLongStorageOrNull(): LongColumnStorage? {
    val builder = ImmutableLongArray.Builder(size)
    for (value in this) builder.add(value as? Long ?: return null)
    return LongColumnStorage(builder.build())
}

private fun List<*>.toDoubleStorageOrNull(): DoubleColumnStorage? {
    val builder = ImmutableDoubleArray.Builder(size)
    for (value in this) builder.add(value as? Double ?: return null)
    return DoubleColumnStorage(builder.build())
}

private fun List<*>.toFloatStorageOrNull(): FloatColumnStorage? {
    val builder = ImmutableFloatArray.Builder(size)
    for (value in this) builder.add(value as? Float ?: return null)
    return FloatColumnStorage(builder.build())
}

private fun List<*>.toShortStorageOrNull(): ShortColumnStorage? {
    val builder = ImmutableShortArray.Builder(size)
    for (value in this) builder.add(value as? Short ?: return null)
    return ShortColumnStorage(builder.build())
}

private fun List<*>.toByteStorageOrNull(): ByteColumnStorage? {
    val builder = ImmutableByteArray.Builder(size)
    for (value in this) builder.add(value as? Byte ?: return null)
    return ByteColumnStorage(builder.build())
}

private fun List<*>.toCharStorageOrNull(): CharColumnStorage? {
    val builder = ImmutableCharArray.Builder(size)
    for (value in this) builder.add(value as? Char ?: return null)
    return CharColumnStorage(builder.build())
}

private fun List<*>.toBooleanStorageOrNull(): BooleanColumnStorage? {
    val builder = ImmutableBooleanArray.Builder(size)
    for (value in this) builder.add(value as? Boolean ?: return null)
    return BooleanColumnStorage(builder.build())
}

// endregion
