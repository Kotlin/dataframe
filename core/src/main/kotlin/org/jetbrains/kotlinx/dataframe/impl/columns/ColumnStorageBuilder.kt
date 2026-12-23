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
import org.jetbrains.kotlinx.dataframe.impl.io.StringDeduplicator

/**
 * Collects the values of a column straight into [ColumnStorage], without an intermediate list.
 *
 * The values are kept in a primitive array as long as they all are of the same primitive type (or `null`),
 * decided by the first value that is not `null`; the positions of `null` values are kept in a [NullMask].
 * Readers that know the type of their values can add them without boxing,
 * using [addInt], [addLong], [addDouble], etc.
 * At the first value of another type, the values collected so far are boxed once
 * and the builder continues with references.
 * The result matches [toColumnStorage]: primitive values, nullable or not, get primitive storage,
 * anything else reference storage.
 *
 * Equal [String] values become the same instance, the first one added (see [StringDeduplicator]): readers create a new
 * [String] for every value they read, and the strings of a column often repeat. This takes less memory, and makes
 * hashing and comparing them faster.
 *
 * The values added so far can be read through [asList], for example to compute the next value from them.
 * Values can still be added after [build]; the storage that was already built is not affected.
 *
 * Not thread-safe.
 *
 * @param initialCapacity the expected number of values, to avoid growing the backing array.
 */
@Suppress("UNCHECKED_CAST")
public class ColumnStorageBuilder<T>(private val initialCapacity: Int = DEFAULT_CAPACITY) {

    // Without either, all values so far (if any) are `null`.
    private var primitive: PrimitiveBuffer? = null
    private var objects: ImmutableArray.Builder<Any?>? = null

    /** The positions of the `null` values, unless they are stored in [objects]. */
    private var nulls: NullMask.Builder? = null

    /** The number of values added so far. */
    public var size: Int = 0
        private set

    /** Whether a `null` value was added. */
    public var hasNulls: Boolean = false
        private set

    /**
     * The values added so far, boxed, once [asList] is used: the buffers above can't be read while collecting,
     * and they hand over their array without copying it when they're exactly full.
     */
    private var readable: ArrayList<Any?>? = null

    /** Created at the first [String] added, so builders of other values don't create its map. */
    private var stringDeduplicator: StringDeduplicator? = null

    public fun add(value: T) {
        readable?.add(value)
        val objects = objects
        if (objects != null) {
            addObject(objects, value)
            return
        }
        if (value == null) {
            appendNull()
            return
        }
        val primitive = primitive
        if (primitive != null) {
            if (primitive.tryAdd(value)) size++ else addObject(switchToObjects(primitive), value)
            return
        }
        // the first value that is not `null` decides whether the values can be primitive
        val buffer = primitiveBufferFor(value, maxOf(initialCapacity, size + 1))
        if (buffer != null) {
            // placeholders for the `null` values before it, which are already in `nulls`
            repeat(size) { buffer.addPlaceholder() }
            buffer.tryAdd(value)
            this.primitive = buffer
            size++
        } else {
            addObject(switchToObjects(null), value)
        }
    }

    public fun addNull() {
        readable?.add(null)
        appendNull()
    }

    /** Adds a `null` value, without adding it to [readable]. */
    private fun appendNull() {
        val objects = objects
        if (objects != null) {
            addObject(objects, null as T)
            return
        }
        hasNulls = true
        if (nulls == null) {
            nulls = NullMask.Builder(initialCapacity)
        }
        nulls!!.setNull(size)
        primitive?.addPlaceholder()
        size++
    }

    public fun addAll(values: Iterable<T>) {
        for (value in values) add(value)
    }

    // region unboxed adds, for readers that know the type of their values

    public fun addInt(value: Int) {
        val primitive = primitive
        if (primitive is IntBuffer) {
            readable?.add(value)
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addLong(value: Long) {
        val primitive = primitive
        if (primitive is LongBuffer) {
            readable?.add(value)
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addDouble(value: Double) {
        val primitive = primitive
        if (primitive is DoubleBuffer) {
            readable?.add(value)
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addFloat(value: Float) {
        val primitive = primitive
        if (primitive is FloatBuffer) {
            readable?.add(value)
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addShort(value: Short) {
        val primitive = primitive
        if (primitive is ShortBuffer) {
            readable?.add(value)
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addByte(value: Byte) {
        val primitive = primitive
        if (primitive is ByteBuffer) {
            readable?.add(value)
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addChar(value: Char) {
        val primitive = primitive
        if (primitive is CharBuffer) {
            readable?.add(value)
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addBoolean(value: Boolean) {
        val primitive = primitive
        if (primitive is BooleanBuffer) {
            readable?.add(value)
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    // endregion

    /**
     * The values added so far, as a list that also shows the values added later, without building the storage:
     * for reading the values while they're being collected, like `newValue()` in `add` does.
     *
     * From the first call on, the builder also keeps the values boxed in a list (the values added before are copied
     * into it once), so call it before adding values that are read this way.
     */
    public fun asList(): List<T> {
        if (readable == null) {
            readable = ArrayList<Any?>(maxOf(initialCapacity, size))
                .apply { addAll(build()) }
        }
        return view
    }

    private val view = object : AbstractList<T>(), RandomAccess {
        override val size: Int get() = this@ColumnStorageBuilder.size

        override fun get(index: Int): T = readable!![index] as T
    }

    public fun build(): ColumnStorage<T> {
        objects?.let { return ObjectColumnStorage(it.build(), hasNulls) as ColumnStorage<T> }
        primitive?.let { return it.build(nulls?.build(size)) as ColumnStorage<T> }
        if (size == 0) return emptyColumnStorage()
        // only `null` values: there's no primitive type to store them as
        return ObjectColumnStorage(ImmutableArray<T>(size) { null as T }, hasNulls = true)
    }

    private fun addObject(objects: ImmutableArray.Builder<Any?>, value: T) {
        if (value == null) hasNulls = true
        objects.add(if (value is String) deduplicate(value) else value)
        size++
    }

    private fun deduplicate(string: String): String =
        (stringDeduplicator ?: StringDeduplicator().also { stringDeduplicator = it }).deduplicate(string)

    /**
     * Boxes the values collected so far (in [primitive], if any, else they're all `null`) into reference storage,
     * which is used from now on.
     */
    private fun switchToObjects(primitive: PrimitiveBuffer?): ImmutableArray.Builder<Any?> {
        val objects = ImmutableArray.Builder<Any?>(maxOf(initialCapacity, size * 2))
        if (primitive != null) {
            for (value in primitive.build(nulls?.build(size))) objects.add(value)
        } else {
            repeat(size) { objects.add(null) }
        }
        this.objects = objects
        this.primitive = null
        this.nulls = null
        return objects
    }

    private companion object {
        const val DEFAULT_CAPACITY = 16
    }
}

// region primitive buffers

private sealed class PrimitiveBuffer {
    /** Adds [value] if it's of this primitive type (so not `null`). */
    abstract fun tryAdd(value: Any?): Boolean

    /** Adds a value at the position of a `null` value. */
    abstract fun addPlaceholder()

    abstract fun build(nulls: NullMask?): ColumnStorage<*>
}

private fun primitiveBufferFor(value: Any, capacity: Int): PrimitiveBuffer? =
    when (value) {
        is Int -> IntBuffer(capacity)
        is Long -> LongBuffer(capacity)
        is Double -> DoubleBuffer(capacity)
        is Float -> FloatBuffer(capacity)
        is Short -> ShortBuffer(capacity)
        is Byte -> ByteBuffer(capacity)
        is Char -> CharBuffer(capacity)
        is Boolean -> BooleanBuffer(capacity)
        else -> null
    }

private class IntBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableIntArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Int) return false
        builder.add(value)
        return true
    }

    override fun addPlaceholder() {
        builder.add(0)
    }

    override fun build(nulls: NullMask?) = IntColumnStorage(builder.build(), nulls)
}

private class LongBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableLongArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Long) return false
        builder.add(value)
        return true
    }

    override fun addPlaceholder() {
        builder.add(0L)
    }

    override fun build(nulls: NullMask?) = LongColumnStorage(builder.build(), nulls)
}

private class DoubleBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableDoubleArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Double) return false
        builder.add(value)
        return true
    }

    override fun addPlaceholder() {
        builder.add(0.0)
    }

    override fun build(nulls: NullMask?) = DoubleColumnStorage(builder.build(), nulls)
}

private class FloatBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableFloatArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Float) return false
        builder.add(value)
        return true
    }

    override fun addPlaceholder() {
        builder.add(0f)
    }

    override fun build(nulls: NullMask?) = FloatColumnStorage(builder.build(), nulls)
}

private class ShortBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableShortArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Short) return false
        builder.add(value)
        return true
    }

    override fun addPlaceholder() {
        builder.add(0)
    }

    override fun build(nulls: NullMask?) = ShortColumnStorage(builder.build(), nulls)
}

private class ByteBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableByteArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Byte) return false
        builder.add(value)
        return true
    }

    override fun addPlaceholder() {
        builder.add(0)
    }

    override fun build(nulls: NullMask?) = ByteColumnStorage(builder.build(), nulls)
}

private class CharBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableCharArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Char) return false
        builder.add(value)
        return true
    }

    override fun addPlaceholder() {
        builder.add(Char(0))
    }

    override fun build(nulls: NullMask?) = CharColumnStorage(builder.build(), nulls)
}

private class BooleanBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableBooleanArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Boolean) return false
        builder.add(value)
        return true
    }

    override fun addPlaceholder() {
        builder.add(false)
    }

    override fun build(nulls: NullMask?) = BooleanColumnStorage(builder.build(), nulls)
}

// endregion

/** Collects the results of [transform] for each value straight into [ColumnStorage], see [ColumnStorageBuilder]. */
public inline fun <T, R> Iterable<T>.mapToColumnStorage(transform: (T) -> R): ColumnStorage<R> {
    val builder = if (this is Collection<*>) ColumnStorageBuilder<R>(size) else ColumnStorageBuilder()
    for (value in this) builder.add(transform(value))
    return builder.build()
}

/** Collects the values that [build] adds straight into [ColumnStorage], see [ColumnStorageBuilder]. */
public inline fun <T> buildColumnStorage(
    expectedSize: Int,
    build: ColumnStorageBuilder<T>.() -> Unit,
): ColumnStorage<T> = ColumnStorageBuilder<T>(expectedSize).apply(build).build()
