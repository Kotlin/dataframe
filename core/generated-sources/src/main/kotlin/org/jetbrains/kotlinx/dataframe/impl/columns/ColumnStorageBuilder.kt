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

/**
 * Collects the values of a column straight into [<code>ColumnStorage</code>][ColumnStorage], without an intermediate list.
 *
 * The values are kept in a primitive array as long as they are all non-null values of the same primitive type,
 * decided by the first value. Readers that know the type of their values can add them without boxing,
 * using [<code>addInt</code>][addInt], [<code>addLong</code>][addLong], [<code>addDouble</code>][addDouble], etc.
 * At the first `null` or value of another type, the values collected so far are boxed once
 * and the builder continues with references.
 * The result matches [<code>toColumnStorage</code>][toColumnStorage]: non-nullable primitive values get primitive storage,
 * anything else reference storage.
 *
 * Values can still be added after [<code>build</code>][build]; the storage that was already built is not affected.
 *
 * Not thread-safe.
 *
 * @param initialCapacity the expected number of values, to avoid growing the backing array.
 */
@Suppress("UNCHECKED_CAST")
public class ColumnStorageBuilder<T>(private val initialCapacity: Int = DEFAULT_CAPACITY) {

    private var primitive: PrimitiveBuffer? = null
    private var objects: ImmutableArray.Builder<Any?>? = null

    /** The number of values added so far. */
    public var size: Int = 0
        private set

    /** Whether a `null` value was added. */
    public var hasNulls: Boolean = false
        private set

    public fun add(value: T) {
        val objects = objects
        if (objects != null) {
            addObject(objects, value)
            return
        }
        val primitive = primitive
        if (primitive != null) {
            if (primitive.tryAdd(value)) size++ else addObject(switchToObjects(primitive), value)
            return
        }
        // the first value decides whether the values can be primitive
        val buffer = value?.let { primitiveBufferFor(it, initialCapacity) }
        if (buffer != null && buffer.tryAdd(value)) {
            this.primitive = buffer
            size++
        } else {
            addObject(switchToObjects(null), value)
        }
    }

    public fun addNull(): Unit = add(null as T)

    public fun addAll(values: Iterable<T>) {
        for (value in values) add(value)
    }

    // region unboxed adds, for readers that know the type of their values

    public fun addInt(value: Int) {
        val primitive = primitive
        if (primitive is IntBuffer) {
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addLong(value: Long) {
        val primitive = primitive
        if (primitive is LongBuffer) {
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addDouble(value: Double) {
        val primitive = primitive
        if (primitive is DoubleBuffer) {
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addFloat(value: Float) {
        val primitive = primitive
        if (primitive is FloatBuffer) {
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addShort(value: Short) {
        val primitive = primitive
        if (primitive is ShortBuffer) {
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addByte(value: Byte) {
        val primitive = primitive
        if (primitive is ByteBuffer) {
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addChar(value: Char) {
        val primitive = primitive
        if (primitive is CharBuffer) {
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    public fun addBoolean(value: Boolean) {
        val primitive = primitive
        if (primitive is BooleanBuffer) {
            primitive.builder.add(value)
            size++
        } else {
            add(value as T)
        }
    }

    // endregion

    public fun build(): ColumnStorage<T> {
        objects?.let { return ObjectColumnStorage(it.build(), hasNulls) as ColumnStorage<T> }
        primitive?.let { return it.build() as ColumnStorage<T> }
        return emptyColumnStorage()
    }

    private fun addObject(objects: ImmutableArray.Builder<Any?>, value: T) {
        if (value == null) hasNulls = true
        objects.add(value)
        size++
    }

    /** Boxes the values collected in [<code>primitive</code>][primitive] (if any) into reference storage, which is used from now on. */
    private fun switchToObjects(primitive: PrimitiveBuffer?): ImmutableArray.Builder<Any?> {
        val objects = ImmutableArray.Builder<Any?>(maxOf(initialCapacity, size * 2))
        if (primitive != null) {
            for (value in primitive.build()) objects.add(value)
        }
        this.objects = objects
        this.primitive = null
        return objects
    }

    private companion object {
        const val DEFAULT_CAPACITY = 16
    }
}

// region primitive buffers

private sealed class PrimitiveBuffer {
    /** Adds [<code>value</code>][value] if it's of this primitive type (so not `null`). */
    abstract fun tryAdd(value: Any?): Boolean

    abstract fun build(): ColumnStorage<*>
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

    override fun build() = IntColumnStorage(builder.build())
}

private class LongBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableLongArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Long) return false
        builder.add(value)
        return true
    }

    override fun build() = LongColumnStorage(builder.build())
}

private class DoubleBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableDoubleArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Double) return false
        builder.add(value)
        return true
    }

    override fun build() = DoubleColumnStorage(builder.build())
}

private class FloatBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableFloatArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Float) return false
        builder.add(value)
        return true
    }

    override fun build() = FloatColumnStorage(builder.build())
}

private class ShortBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableShortArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Short) return false
        builder.add(value)
        return true
    }

    override fun build() = ShortColumnStorage(builder.build())
}

private class ByteBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableByteArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Byte) return false
        builder.add(value)
        return true
    }

    override fun build() = ByteColumnStorage(builder.build())
}

private class CharBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableCharArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Char) return false
        builder.add(value)
        return true
    }

    override fun build() = CharColumnStorage(builder.build())
}

private class BooleanBuffer(capacity: Int) : PrimitiveBuffer() {
    val builder = ImmutableBooleanArray.Builder(capacity)

    override fun tryAdd(value: Any?): Boolean {
        if (value !is Boolean) return false
        builder.add(value)
        return true
    }

    override fun build() = BooleanColumnStorage(builder.build())
}

// endregion

/** Collects the results of [<code>transform</code>][transform] for each value straight into [<code>ColumnStorage</code>][ColumnStorage], see [<code>ColumnStorageBuilder</code>][ColumnStorageBuilder]. */
public inline fun <T, R> Iterable<T>.mapToColumnStorage(transform: (T) -> R): ColumnStorage<R> {
    val builder = if (this is Collection<*>) ColumnStorageBuilder<R>(size) else ColumnStorageBuilder()
    for (value in this) builder.add(transform(value))
    return builder.build()
}

/** Collects the values that [<code>build</code>][build] adds straight into [<code>ColumnStorage</code>][ColumnStorage], see [<code>ColumnStorageBuilder</code>][ColumnStorageBuilder]. */
public inline fun <T> buildColumnStorage(
    expectedSize: Int,
    build: ColumnStorageBuilder<T>.() -> Unit,
): ColumnStorage<T> = ColumnStorageBuilder<T>(expectedSize).apply(build).build()
