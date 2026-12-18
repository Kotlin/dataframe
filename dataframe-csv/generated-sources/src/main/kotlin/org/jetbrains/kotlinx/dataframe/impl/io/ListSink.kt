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
import kotlinx.datetime.toKotlinLocalDateTime
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.nanoseconds

internal interface SinkSource<T : Any> :
    Sink<T>,
    Source<T>

/**
 * Implementation of Deephaven's [<code>Sink</code>][Sink] and [<code>Source</code>][Source] that stores data in an [<code>ArrayList</code>][ArrayList].
 *
 * The implementation is based on [Writing Your Own Data Sinks](https://github.com/deephaven/deephaven-csv/blob/main/ADVANCED.md).
 *
 * If we ever store column data unboxed / primitively, this needs to be modified.
 */
@Suppress("UNCHECKED_CAST")
internal class ListSink(val columnIndex: Int, val dataType: DataType) : SinkSource<Any> {

    @Suppress("ktlint:standard:comment-wrapping", "ktlint:standard:no-consecutive-comments")
    companion object {
        val SINK_FACTORY: SinkFactory = SinkFactory.of(
            // unused in Parsers.DEFAULT:
            /* byteSinkSupplier = */ { ListSink(it, BYTE) as SinkSource<ByteArray> },
            /* shortSinkSupplier = */ { ListSink(it, SHORT) as SinkSource<ShortArray> },
            /* intSinkSupplier = */ { ListSink(it, INT) as SinkSource<IntArray> },
            /* longSinkSupplier = */ { ListSink(it, LONG) as SinkSource<LongArray> },
            // unused in Parsers.COMPLETE and Parsers.DEFAULT:
            /* floatSinkSupplier = */ { ListSink(it, FLOAT) as SinkSource<FloatArray> },
            /* doubleSinkSupplier = */ { ListSink(it, DOUBLE) as SinkSource<DoubleArray> },
            /* booleanAsByteSinkSupplier = */ { ListSink(it, BOOLEAN_AS_BYTE) as SinkSource<ByteArray> },
            /* charSinkSupplier = */ { ListSink(it, CHAR) as SinkSource<CharArray> },
            /* stringSinkSupplier = */ { ListSink(it, STRING) as SinkSource<Array<String>> },
            /* dateTimeAsLongSinkSupplier = */ { ListSink(it, DATETIME_AS_LONG) as SinkSource<LongArray> },
            // unused in Parsers.COMPLETE and Parsers.DEFAULT:
            /* timestampAsLongSinkSupplier = */ { ListSink(it, TIMESTAMP_AS_LONG) as SinkSource<LongArray> },
        )
    }

    val data: List<Any?>
        field = ArrayList(1000)

    /**
     * The number of `null` values currently in [<code>data</code>][data].
     *
     * This must be a count instead of a flag, as Deephaven may replace `null` values later on.
     * For instance, when widening a column from `Int` to `Double`, the rows after the first `Double` are
     * appended first (padding the rows before it with `null`), after which the padded rows are
     * overwritten with the converted `Int` values.
     */
    private var nullCount: Int = 0

    val hasNulls: Boolean
        get() = nullCount > 0

    private fun getValue(src: Any, srcIndex: Int, isNull: BooleanArray): Any? =
        if (isNull[srcIndex]) {
            null
        } else {
            when (dataType) {
                BOOLEAN_AS_BYTE -> (src as ByteArray)[srcIndex] == 1.toByte()

                // unused in Parsers.DEFAULT
                BYTE -> (src as ByteArray)[srcIndex]

                // unused in Parsers.DEFAULT
                SHORT -> (src as ShortArray)[srcIndex]

                INT -> (src as IntArray)[srcIndex]

                LONG -> (src as LongArray)[srcIndex]

                // unused in Parsers.COMPLETE and Parsers.DEFAULT
                FLOAT -> (src as FloatArray)[srcIndex]

                DOUBLE -> (src as DoubleArray)[srcIndex]

                CHAR -> (src as CharArray)[srcIndex]

                STRING -> (src as Array<String>)[srcIndex]

                DATETIME_AS_LONG -> (src as LongArray)[srcIndex].nanoseconds
                    .toComponents { seconds, nanoseconds ->
                        LocalDateTime.ofEpochSecond(seconds, nanoseconds, ZoneOffset.UTC)
                    }.toKotlinLocalDateTime()

                // unused in Parsers.COMPLETE and Parsers.DEFAULT
                TIMESTAMP_AS_LONG -> (src as LongArray)[srcIndex].nanoseconds
                    .toComponents { seconds, nanoseconds ->
                        LocalDateTime.ofEpochSecond(seconds, nanoseconds, ZoneOffset.UTC)
                    }.toKotlinLocalDateTime()

                else -> error("unsupported parser")
            }
        }

    private fun writeAppending(
        src: Any,
        destBegin: Int,
        destEnd: Int,
        isNull: BooleanArray,
    ) {
        while (data.size < destBegin) {
            data += null
            nullCount++
        }
        for ((val srcIndex = index) in (destBegin..<destEnd).withIndex()) {
            val value = getValue(src, srcIndex, isNull)
            if (value == null) nullCount++
            data += value
        }
    }

    private fun writeReplacing(
        src: Any,
        destBegin: Int,
        destEnd: Int,
        isNull: BooleanArray,
    ) {
        for ((val srcIndex = index, val destIndex = value) in (destBegin..<destEnd).withIndex()) {
            val value = getValue(src, srcIndex, isNull)
            val oldValue = data.set(destIndex, value)
            if (oldValue == null) nullCount--
            if (value == null) nullCount++
        }
    }

    override fun write(
        src: Any,
        isNull: BooleanArray,
        destBegin: Long,
        destEnd: Long,
        appending: Boolean,
    ) {
        if (destBegin == destEnd) return
        val destBeginAsInt = destBegin.toInt()
        val destEndAsInt = destEnd.toInt()
        if (appending) {
            writeAppending(src = src, destBegin = destBeginAsInt, destEnd = destEndAsInt, isNull = isNull)
        } else {
            writeReplacing(src = src, destBegin = destBeginAsInt, destEnd = destEndAsInt, isNull = isNull)
        }
    }

    override fun read(
        dest: Any,
        isNull: BooleanArray,
        srcBegin: Long,
        srcEnd: Long,
    ) {
        if (srcBegin == srcEnd) return
        val srcBeginAsInt = srcBegin.toInt()
        val srcEndAsInt = srcEnd.toInt()

        when (dataType) {
            BYTE -> {
                dest as ByteArray
                for ((val destIndex = index, val srcIndex = value) in (srcBeginAsInt..<srcEndAsInt).withIndex()) {
                    val value = data[srcIndex] as Byte?
                    if (value != null) dest[destIndex] = value
                    isNull[destIndex] = value == null
                }
            }

            SHORT -> {
                dest as ShortArray
                for ((val destIndex = index, val srcIndex = value) in (srcBeginAsInt..<srcEndAsInt).withIndex()) {
                    val value = data[srcIndex] as Short?
                    if (value != null) dest[destIndex] = value
                    isNull[destIndex] = value == null
                }
            }

            INT -> {
                dest as IntArray
                for ((val destIndex = index, val srcIndex = value) in (srcBeginAsInt..<srcEndAsInt).withIndex()) {
                    val value = data[srcIndex] as Int?
                    if (value != null) dest[destIndex] = value
                    isNull[destIndex] = value == null
                }
            }

            LONG -> {
                dest as LongArray
                for ((val destIndex = index, val srcIndex = value) in (srcBeginAsInt..<srcEndAsInt).withIndex()) {
                    val value = data[srcIndex] as Long?
                    if (value != null) dest[destIndex] = value
                    isNull[destIndex] = value == null
                }
            }

            // Deephaven's fast path for numeric type inference supports only byte, short, int, and long
            // so this should never be reached
            else -> error("unsupported sink state")
        }
    }

    override fun getUnderlying(): ListSink = this
}
