package org.jetbrains.kotlinx.dataframe.impl.io

import io.deephaven.csv.parsers.DataType
import io.deephaven.csv.parsers.DataType.BOOLEAN_AS_BYTE
import io.deephaven.csv.parsers.DataType.BYTE
import io.deephaven.csv.parsers.DataType.CHAR
import io.deephaven.csv.parsers.DataType.DATETIME_AS_LONG
import io.deephaven.csv.parsers.DataType.DOUBLE
import io.deephaven.csv.parsers.DataType.FLOAT
import io.deephaven.csv.parsers.DataType.INT
import io.deephaven.csv.parsers.DataType.LONG
import io.deephaven.csv.parsers.DataType.SHORT
import io.deephaven.csv.parsers.DataType.STRING
import io.deephaven.csv.parsers.DataType.TIMESTAMP_AS_LONG
import io.deephaven.csv.sinks.Sink
import io.deephaven.csv.sinks.SinkFactory
import io.deephaven.csv.sinks.Source
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toKotlinLocalDateTime
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.NullMask
import org.jetbrains.kotlinx.dataframe.impl.columns.buildColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.byteColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.charColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.doubleColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.floatColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.intColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.longColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.objectColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.shortColumnStorage
import java.time.ZoneOffset
import java.util.BitSet
import kotlin.time.Duration.Companion.nanoseconds
import java.time.LocalDateTime as JavaLocalDateTime

internal interface SinkSource<T : Any> :
    Sink<T>,
    Source<T>

/**
 * Implementation of Deephaven's [<code>Sink</code>][Sink] and [<code>Source</code>][Source] that stores the values of a column unboxed,
 * in a growable array of the type Deephaven parses them into ([<code>IntArray</code>][IntArray] for [<code>INT</code>][INT], [<code>LongArray</code>][LongArray] for [<code>LONG</code>][LONG]
 * and the date-times, an [<code>Array</code>][Array] of [<code>String</code>][String] for [<code>STRING</code>][STRING], etc.), with a [<code>BitSet</code>][BitSet] marking the `null` values.
 * Deephaven's chunks have this same array type, so writing and reading them is a plain [<code>System.arraycopy</code>][System.arraycopy].
 *
 * [<code>toColumnStorage</code>][toColumnStorage] turns the values into the storage of a column with a single copy:
 * primitive storage, with the positions of the `null` values (if any) in a [<code>NullMask</code>][NullMask].
 *
 * The implementation is based on [Writing Your Own Data Sinks](https://github.com/deephaven/deephaven-csv/blob/main/ADVANCED.md).
 */
@Suppress("UNCHECKED_CAST")
internal class ColumnSink(val columnIndex: Int, val dataType: DataType) : SinkSource<Any> {

    @Suppress("ktlint:standard:comment-wrapping", "ktlint:standard:no-consecutive-comments")
    companion object {
        val SINK_FACTORY: SinkFactory = SinkFactory.of(
            // unused in Parsers.DEFAULT:
            /* byteSinkSupplier = */ { ColumnSink(it, BYTE) as SinkSource<ByteArray> },
            /* shortSinkSupplier = */ { ColumnSink(it, SHORT) as SinkSource<ShortArray> },
            /* intSinkSupplier = */ { ColumnSink(it, INT) as SinkSource<IntArray> },
            /* longSinkSupplier = */ { ColumnSink(it, LONG) as SinkSource<LongArray> },
            // unused in Parsers.COMPLETE and Parsers.DEFAULT:
            /* floatSinkSupplier = */ { ColumnSink(it, FLOAT) as SinkSource<FloatArray> },
            /* doubleSinkSupplier = */ { ColumnSink(it, DOUBLE) as SinkSource<DoubleArray> },
            /* booleanAsByteSinkSupplier = */ { ColumnSink(it, BOOLEAN_AS_BYTE) as SinkSource<ByteArray> },
            /* charSinkSupplier = */ { ColumnSink(it, CHAR) as SinkSource<CharArray> },
            /* stringSinkSupplier = */ { ColumnSink(it, STRING) as SinkSource<Array<String>> },
            /* dateTimeAsLongSinkSupplier = */ { ColumnSink(it, DATETIME_AS_LONG) as SinkSource<LongArray> },
            // unused in Parsers.COMPLETE and Parsers.DEFAULT:
            /* timestampAsLongSinkSupplier = */ { ColumnSink(it, TIMESTAMP_AS_LONG) as SinkSource<LongArray> },
        )

        private const val INITIAL_CAPACITY = 1000
    }

    /** The values, in an array of the type Deephaven uses for [<code>dataType</code>][dataType]; only the first [<code>size</code>][size] are used. */
    private var array: Any = newArray(INITIAL_CAPACITY)

    private var capacity: Int = INITIAL_CAPACITY

    /** The number of values written so far. */
    var size: Int = 0
        private set

    /** The indices of the `null` values, created at the first `null`. */
    private var nulls: BitSet? = null

    val hasNulls: Boolean
        get() = nulls?.let { !it.isEmpty } ?: false

    private fun newArray(capacity: Int): Any =
        when (dataType) {
            BOOLEAN_AS_BYTE, BYTE -> ByteArray(capacity)
            SHORT -> ShortArray(capacity)
            INT -> IntArray(capacity)
            LONG, DATETIME_AS_LONG, TIMESTAMP_AS_LONG -> LongArray(capacity)
            FLOAT -> FloatArray(capacity)
            DOUBLE -> DoubleArray(capacity)
            CHAR -> CharArray(capacity)
            STRING -> arrayOfNulls<String>(capacity)
            else -> error("unsupported parser")
        }

    private fun ensureCapacity(minCapacity: Int) {
        if (minCapacity <= capacity) return
        val newCapacity = maxOf(minCapacity, capacity * 2)
        val newArray = newArray(newCapacity)
        System.arraycopy(array, 0, newArray, 0, size)
        array = newArray
        capacity = newCapacity
    }

    private fun setNull(index: Int) {
        (nulls ?: BitSet().also { nulls = it }).set(index)
    }

    override fun write(
        src: Any,
        isNull: BooleanArray,
        destBegin: Long,
        destEnd: Long,
        appending: Boolean,
    ) {
        if (destBegin == destEnd) return
        val begin = destBegin.toInt()
        val end = destEnd.toInt()
        ensureCapacity(end)

        // values skipped when appending are missing, so null
        if (appending) {
            for (index in size..<begin) setNull(index)
        }
        System.arraycopy(src, 0, array, begin, end - begin)
        for (srcIndex in 0..<end - begin) {
            if (isNull[srcIndex]) {
                setNull(begin + srcIndex)
            } else if (!appending) {
                // a replaced value may have been null before
                nulls?.clear(begin + srcIndex)
            }
        }
        size = maxOf(size, end)
    }

    override fun read(
        dest: Any,
        isNull: BooleanArray,
        srcBegin: Long,
        srcEnd: Long,
    ) {
        if (srcBegin == srcEnd) return
        // Deephaven's fast path for numeric type inference supports only byte, short, int, and long
        // so other types should never be read
        check(dataType == BYTE || dataType == SHORT || dataType == INT || dataType == LONG) {
            "unsupported sink state"
        }
        val begin = srcBegin.toInt()
        val end = srcEnd.toInt()
        System.arraycopy(array, begin, dest, 0, end - begin)
        val nulls = nulls
        for (destIndex in 0..<end - begin) {
            isNull[destIndex] = nulls != null && nulls[begin + destIndex]
        }
    }

    /** The values written so far, as the storage of a column (see [<code>ColumnSink</code>][ColumnSink]). */
    fun toColumnStorage(): ColumnStorage<Any?> =
        when (dataType) {
            BOOLEAN_AS_BYTE -> {
                val bytes = array as ByteArray
                val size = size // not the size of the builder
                buildColumnStorage(size) {
                    for (index in 0..<size) {
                        if (isNullAt(index)) addNull() else addBoolean(bytes[index] == 1.toByte())
                    }
                }
            }

            // unused in Parsers.DEFAULT
            BYTE -> byteColumnStorage(array as ByteArray, size, nulls)

            // unused in Parsers.DEFAULT
            SHORT -> shortColumnStorage(array as ShortArray, size, nulls)

            INT -> intColumnStorage(array as IntArray, size, nulls)

            LONG -> longColumnStorage(array as LongArray, size, nulls)

            // unused in Parsers.COMPLETE and Parsers.DEFAULT
            FLOAT -> floatColumnStorage(array as FloatArray, size, nulls)

            DOUBLE -> doubleColumnStorage(array as DoubleArray, size, nulls)

            CHAR -> charColumnStorage(array as CharArray, size, nulls)

            STRING -> objectColumnStorage(array as Array<String?>, size, nulls)

            // TIMESTAMP_AS_LONG is unused in Parsers.COMPLETE and Parsers.DEFAULT
            DATETIME_AS_LONG, TIMESTAMP_AS_LONG -> {
                val epochNanos = array as LongArray
                val size = size // not the size of the builder
                buildColumnStorage<LocalDateTime?>(size) {
                    for (index in 0..<size) {
                        if (isNullAt(index)) addNull() else add(epochNanos[index].epochNanosToLocalDateTime())
                    }
                }
            }

            else -> error("unsupported parser")
        }

    private fun isNullAt(index: Int): Boolean = nulls?.get(index) ?: false

    private fun Long.epochNanosToLocalDateTime(): LocalDateTime =
        nanoseconds.toComponents { seconds, nanoseconds ->
            JavaLocalDateTime.ofEpochSecond(seconds, nanoseconds, ZoneOffset.UTC)
        }.toKotlinLocalDateTime()

    override fun getUnderlying(): ColumnSink = this
}
