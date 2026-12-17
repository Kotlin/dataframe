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
 * Implementation of Deephaven's [Sink] and [Source] that stores the values of a column unboxed,
 * in a growable array of the type Deephaven parses them into ([IntArray] for [INT], [LongArray] for [LONG]
 * and the date-times, an [Array] of [String] for [STRING], etc.), with a [BitSet] marking the `null` values.
 * Deephaven's chunks have this same array type, so writing and reading them is a plain [System.arraycopy].
 *
 * [toColumnStorage] turns the values into the storage of a column with a single copy:
 * primitive storage, with the positions of the `null` values (if any) in a [NullMask].
 *
 * Deephaven creates a new [String] for every cell, so [STRING] values are deduplicated as they are written:
 * equal strings become the same instance, see [deduplicateStrings].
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

        /**
         * The number of distinct strings in a column above which [deduplicateStrings] stops.
         * The more distinct strings, the slower looking them up in the map gets: reading 1M short strings took
         * about as long as without deduplicating with 10,000 distinct values, but 13 % longer with 16,384 and
         * 34 % longer with 50,000 (see `ReadStringsBenchmark`).
         */
        const val MAX_DISTINCT_STRINGS_TO_DEDUPLICATE = 10_000
    }

    /** The values, in an array of the type Deephaven uses for [dataType]; only the first [size] are used. */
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

    /**
     * The first instance written of each distinct string, while [deduplicateStrings] still deduplicates;
     * `null` for other types and once there are more than [MAX_DISTINCT_STRINGS_TO_DEDUPLICATE] distinct strings.
     */
    private var distinctStrings: HashMap<String, String>? = if (dataType == STRING) HashMap() else null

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
        deduplicateStrings(begin, end)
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

    /**
     * Replaces each string in [begin]`..<`[end] by the first equal string written, so a column with few distinct values
     * (like the categories, names, or codes that a CSV often repeats) keeps one [String] per distinct value instead of
     * one per cell. This takes less memory, and makes hashing and comparing the values faster: a [String] caches its
     * hash code, and [String.equals] of the same instance returns right away.
     *
     * Stops when there are more than [MAX_DISTINCT_STRINGS_TO_DEDUPLICATE] distinct strings,
     * so a column of (nearly) unique values, like IDs, doesn't get a map with an entry for each value.
     * The strings deduplicated so far stay so.
     */
    private fun deduplicateStrings(begin: Int, end: Int) {
        val distinctStrings = distinctStrings ?: return
        val strings = array as Array<String?>
        for (index in begin..<end) {
            val string = strings[index] ?: continue
            strings[index] = distinctStrings.getOrPut(string) { string }
            if (distinctStrings.size > MAX_DISTINCT_STRINGS_TO_DEDUPLICATE) {
                this.distinctStrings = null
                return
            }
        }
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

    /** The values written so far, as the storage of a column (see [ColumnSink]). */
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
