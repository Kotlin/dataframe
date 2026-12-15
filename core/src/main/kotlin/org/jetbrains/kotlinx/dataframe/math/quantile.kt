package org.jetbrains.kotlinx.dataframe.math

import org.jetbrains.kotlinx.dataframe.api.isNaN
import org.jetbrains.kotlinx.dataframe.impl.canBeNaN
import org.jetbrains.kotlinx.dataframe.impl.columns.NumberColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachDouble
import org.jetbrains.kotlinx.dataframe.impl.columns.forEachLong
import org.jetbrains.kotlinx.dataframe.impl.isIntraComparable
import org.jetbrains.kotlinx.dataframe.impl.isPrimitiveNumber
import org.jetbrains.kotlinx.dataframe.impl.nothingType
import org.jetbrains.kotlinx.dataframe.impl.renderType
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import kotlin.random.Random
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

/**
 * Returns the p-quantile: the k'th q-quantile, where p = k/q.
 *
 * When [method] is a [QuantileEstimationMethod.Selecting] method,
 * [this] can be a sequence with any self-comparable type.
 * The returned value will be selected from the sequence.
 *
 * Otherwise, when [method] is a [QuantileEstimationMethod.Interpolating] method,
 * [this] can only be a sequence with primitive number types.
 * The returned value will be [Double].
 *
 * Nulls are not allowed. If NaN is among the values, it will be returned.
 *
 * @see QuantileEstimationMethod
 */
internal fun <T : Comparable<T>> Sequence<Any>.quantileOrNull(
    p: Double,
    type: KType,
    skipNaN: Boolean,
    method: QuantileEstimationMethod<T, *>,
    name: String = "quantile",
): Any? {
    when {
        p !in 0.0..1.0 -> error("Quantile must be in range [0, 1]")

        type.isMarkedNullable ->
            error("Encountered nullable type ${renderType(type)} in $name function. This should not occur.")

        // this means the sequence is empty
        type == nothingType -> return null

        !type.isIntraComparable() ->
            error(
                "Unable to compute the $name for ${
                    renderType(type)
                }. Only primitive numbers or self-comparables are supported.",
            )
    }

    // propagate NaN to return if they are not to be skipped
    if (type.canBeNaN && !skipNaN && any { it.isNaN }) {
        // ensure that using a selecting quantile estimation method always returns the same type as the input
        if (type == typeOf<Float>() && method is QuantileEstimationMethod.Selecting) return Float.NaN

        return Double.NaN
    }

    val list = when {
        type.canBeNaN -> filter { !it.isNaN }
        else -> this
    }.toList()

    val size = list.size
    if (size == 0) return null

    if (size == 1) {
        val single = list.single()
        return if (type.isPrimitiveNumber()) (single as Number).toDouble() else single
    }

    return when (method) {
        is QuantileEstimationMethod.Selecting ->
            method.quantile<T>(p, list as List<T>)

        is QuantileEstimationMethod.Interpolating -> {
            require(type.isPrimitiveNumber()) {
                "Cannot calculate the $name for non-primitive numbers with estimation method $method."
            }
            @Suppress("UNCHECKED_CAST")
            val convertedList =
                if (type == typeOf<Double>()) {
                    list as List<Double>
                } else {
                    list.map { (it as Number).toDouble() }
                }

            method.quantile(p, convertedList)
        }
    }
}

/**
 * Returns the index `i` of the [p]-quantile: the k'th q-quantile, where p = k/q.
 *
 * The returned index `i` is either exactly or approaching the index of the quantile in the sequence [this]
 * (when it's sorted and NaN's removed).
 * Returns -1.0 if the sequence [this] is empty.
 * Returns [Double.NaN] if `!`[skipNaN] and a NaN is encountered.
 */
private fun <T : Comparable<T>> Sequence<Any?>.quantileIndexEstimation(
    p: Double,
    type: KType,
    skipNaN: Boolean,
    method: QuantileEstimationMethod<T, *>,
    name: String = "quantile",
): Double {
    val nonNullType = type.withNullability(false)

    when {
        p !in 0.0..1.0 -> error("Quantile must be in range [0, 1]")

        type.isMarkedNullable ->
            error("Encountered nullable type ${renderType(type)} in $name function. This should not occur.")

        // this means the sequence is empty
        type == nothingType -> return -1.0

        !nonNullType.isIntraComparable() ->
            error(
                "Unable to compute the $name for ${
                    renderType(type)
                }. Only primitive numbers or self-comparables are supported.",
            )

        method is QuantileEstimationMethod.Interpolating && !nonNullType.isPrimitiveNumber() ->
            error(
                "Cannot calculate the $name for type ${renderType(type)} with estimation method $method." +
                    "For piecewise linear methods, only primitive numbers are supported",
            )
    }

    // propagate NaN to return if they are not to be skipped
    if (nonNullType.canBeNaN && !skipNaN) {
        if (any { it.isNaN }) return Double.NaN
    }
    val list = when {
        nonNullType.canBeNaN -> this.filterNot { it.isNaN }
        else -> this
    }.toList()

    val size = list.size
    if (size == 0) return -1.0
    if (size == 1) return 0.0

    return method.indexOfQuantile(p, size).toDouble()
}

/**
 * Returns the index of the [p]-quantile in the unsorted sequence [this], selected using [method].
 * - `-1` if empty or all `null` (or all NaN if [skipNaN])
 * - index of the first NaN if `!`[skipNaN] and [this] contains NaN
 * - index of the selected value else
 *
 * NaN values are detected at runtime when [type] could hold them,
 * including erased types like `Comparable<Any>`, used by the `column: String` overloads.
 */
internal fun <T : Comparable<T & Any>?> Sequence<T>.quantileIndex(
    p: Double,
    type: KType,
    skipNaN: Boolean,
    method: QuantileEstimationMethod.Selecting,
    name: String = "quantile",
): Int {
    // Whether to run the heavy check for NaNs
    // This needs to be done for Doubles, Floats, or erased types for the String API
    val couldContainNaN = type.withNullability(false).let {
        it.canBeNaN ||
            it == typeOf<Comparable<Any>>() ||
            it == typeOf<Any>()
    }

    // propagate NaN to return if they are not to be skipped
    if (couldContainNaN && !skipNaN) {
        val indexOfFirstNaN = indexOfFirst { it.isNaN }
        if (indexOfFirstNaN >= 0) return indexOfFirstNaN
    }

    // nulls are always skipped, NaNs only remain here if skipNaN
    val indexedSequence = this.mapIndexedNotNull { i, it ->
        if (it == null || (couldContainNaN && it.isNaN)) {
            null
        } else {
            IndexedComparable(i, it)
        }
    }

    // get the index where the quantile can be found in the sorted sequence
    val indexEstimation = indexedSequence.quantileIndexEstimation(
        p = p,
        type = typeOf<IndexedComparable<Nothing>>(),
        skipNaN = skipNaN,
        method = method,
        name = name,
    )
    if (indexEstimation < 0.0) return -1
    require(indexEstimation == round(indexEstimation)) {
        "$name expected a whole number index from quantileIndexEstimation but was $indexEstimation"
    }

    val result = indexedSequence.toList().quickSelect(k = indexEstimation.toInt())

    // return the original unsorted index of the found result
    return result.index
}

/**
 * Inspired by Hyndman and Fan (1996) Sample Quantiles in Statistical Packages. The American Statistician, 50, 361-365.
 * DOI:10.1080/00031305.1996.10473566
 *
 * and https://commons.apache.org/proper/commons-statistics/commons-statistics-descriptive/javadocs/api-1.1/org/apache/commons/statistics/descriptive/Quantile.EstimationMethod.html
 *
 * They are split in [Selecting] (where [oneBasedIndexOfQuantile] gives an exact index of the quantile in a sorted list of type [Int])
 * and [Interpolating] (where [oneBasedIndexOfQuantile] gives an approximation for that index of type [Double]).
 * For the [Selecting], the [Value] type can thus be any self-comparable type, but for [Interpolating],
 * [Value] can only be of type [Double], because it needs to perform calculations on the values.
 *
 * TODO https://github.com/Kotlin/dataframe/issues/1121
 *   - add R2, R4, R5, R6, R9
 *   - make public if configurable for percentile function
 */
internal sealed interface QuantileEstimationMethod<Value : Comparable<Value>, Index : Number> {

    /**
     * Gives the (1-based) index of the [p]-quantile for a distribution of size [count].
     * If the result `h` is a whole number, the `h`'th smallest of the [count] values is the quantile estimate.
     * If not, `h` is an estimation of the index of the p-quantile. Rounding or interpolation needs to occur to get
     * the actual quantile estimate.
     */
    fun oneBasedIndexOfQuantile(p: Double, count: Int): Index

    fun quantile(p: Double, values: List<Value>): Value

    sealed interface Selecting : QuantileEstimationMethod<Comparable<Any>, Int> {

        /** Inverse of the empirical distribution function. */
        data object R1 : Selecting {
            override fun oneBasedIndexOfQuantile(p: Double, count: Int): Int =
                ceil(p * count).toInt()
                    .coerceIn(1..count)

            @Suppress("UNCHECKED_CAST")
            override fun quantile(p: Double, values: List<Comparable<Any>>): Comparable<Any> {
                val h = indexOfQuantile(p, values.size).toInt()
                return values.quickSelect(h)
            }
        }

        /** The observation closest to `count * p` */
        data object R3 : Selecting {
            // following apache commons + paper instead of wikipedia
            override fun oneBasedIndexOfQuantile(p: Double, count: Int): Int =
                round(count * p).toInt()
                    .coerceIn(1..count)

            @Suppress("UNCHECKED_CAST")
            override fun quantile(p: Double, values: List<Comparable<Any>>): Comparable<Any> {
                val h = indexOfQuantile(p, values.size).toInt()
                return values.quickSelect(h)
            }
        }
    }

    // TODO add R2, R4, R5, R6, R9 https://github.com/Kotlin/dataframe/issues/1121
    sealed interface Interpolating : QuantileEstimationMethod<Double, Double> {

        /** Linear interpolation of the modes for the order statistics for the uniform distribution on [0, 1]. */
        data object R7 : Interpolating, PieceWiseLinear {
            override fun oneBasedIndexOfQuantile(p: Double, count: Int): Double =
                ((count - 1.0) * p + 1.0)
                    .coerceIn(1.0..count.toDouble())
        }

        /** Linear interpolation of the approximate medians for order statistics. Recommended by H & F. */
        data object R8 : Interpolating, PieceWiseLinear {
            override fun oneBasedIndexOfQuantile(p: Double, count: Int): Double =
                ((count + 1.0 / 3.0) * p + 1.0 / 3.0)
                    .coerceIn(1.0..count.toDouble())
        }

        private interface PieceWiseLinear : Interpolating {
            override fun quantile(p: Double, values: List<Double>): Double =
                quantile(p, values.size) { k -> values.quickSelect(k) }
        }
    }

    // shortcuts to the various estimation methods
    // TODO add R2, R4, R5, R6, R9 https://github.com/Kotlin/dataframe/issues/1121
    companion object {
        val R1 = Selecting.R1
        val R3 = Selecting.R3
        val R7 = Interpolating.R7
        val R8 = Interpolating.R8

        /**
         * The method of the median and percentiles of primitive numbers, like the values of number storage:
         * [R8], which interpolates between them.
         *
         * TODO make configurable https://github.com/Kotlin/dataframe/issues/1121
         */
        val defaultForPrimitiveNumbers: QuantileEstimationMethod<*, *> = R8

        /**
         * The method of the median and percentiles of values of [type]: [defaultForPrimitiveNumbers] for primitive
         * numbers, else [R3], which selects one of the values.
         */
        fun defaultFor(type: KType): QuantileEstimationMethod<*, *> =
            if (type.isPrimitiveNumber()) defaultForPrimitiveNumbers else R3
    }
}

/**
 * The [p]-quantile of [count] values, given the [k]th smallest of them (zero-based): interpolated linearly
 * between the two values around the index of the quantile. All [QuantileEstimationMethod.Interpolating] methods do so.
 */
internal inline fun QuantileEstimationMethod.Interpolating.quantile(
    p: Double,
    count: Int,
    kthSmallest: (k: Int) -> Double,
): Double {
    val h = oneBasedIndexOfQuantile(p, count)
    return kthSmallest(floor(h).toInt() - 1) + (h - floor(h)) * (
        kthSmallest(ceil(h).toInt() - 1) -
            kthSmallest(floor(h).toInt() - 1)
    )
}

// overload to get the right comparable type
@Suppress("UNCHECKED_CAST")
internal fun <T : Comparable<T>> QuantileEstimationMethod.Selecting.quantile(p: Double, values: List<T>): T =
    quantile(p, values as List<Comparable<Any>>) as T

@Suppress("UNCHECKED_CAST")
internal fun <T : Comparable<T>> QuantileEstimationMethod.Selecting.cast(): QuantileEstimationMethod<T, Int> =
    this as QuantileEstimationMethod<T, Int>

// corrects oneBasedIndexOfQuantile to zero-based index
@Suppress("UNCHECKED_CAST")
internal fun <IndexType : Number> QuantileEstimationMethod<*, IndexType>.indexOfQuantile(
    p: Double,
    count: Int,
): IndexType {
    val oneBased = oneBasedIndexOfQuantile(p = p, count = count)
    return when (this) {
        is QuantileEstimationMethod.Interpolating -> oneBased as Double - 1.0
        is QuantileEstimationMethod.Selecting -> oneBased as Int - 1
    } as IndexType
}

/**
 * Select the k'th "smallest" element from list [this]
 */
@PublishedApi
internal fun <T : Comparable<T>> List<T>.quickSelect(k: Int): T {
    if (k < 0 || k >= size) throw IndexOutOfBoundsException("k = $k, size = $size")

    var list = this
    var temp = mutableListOf<T>()
    var less = mutableListOf<T>()
    var k = k
    var greater = mutableListOf<T>()
    while (list.size > 1) {
        var equal = 0
        val x = list.random()
        greater.clear()
        less.clear()
        for (v in list) {
            val comp = v.compareTo(x)
            when {
                comp < 0 -> less.add(v)
                comp > 0 -> greater.add(v)
                else -> equal++
            }
        }
        when {
            k < less.size -> {
                list = less
                less = temp
                temp = list
            }

            k < less.size + equal -> {
                return x
            }

            else -> {
                list = greater
                greater = temp
                temp = list
                k -= less.size + equal
            }
        }
    }
    return list[0]
}

/**
 * The [k]th smallest (zero-based) of the first [size] values, by the total order of [Double.compareTo]
 * (so `-0.0 < 0.0`), like [List.quickSelect] for boxed values. Reorders the values.
 */
internal fun DoubleArray.quickSelect(k: Int, size: Int = this.size): Double =
    this[
        indexOfKthSmallest(k, size, { i, j -> this[i].compareTo(this[j]) }) { i, j ->
            val value = this[i]
            this[i] = this[j]
            this[j] = value
        },
    ]

/** The [k]th smallest (zero-based) of the first [size] values, like [List.quickSelect] for boxed values. Reorders the values. */
internal fun LongArray.quickSelect(k: Int, size: Int = this.size): Long =
    this[
        indexOfKthSmallest(k, size, { i, j -> this[i].compareTo(this[j]) }) { i, j ->
            val value = this[i]
            this[i] = this[j]
            this[j] = value
        },
    ]

/**
 * Reorders the values at the indices `0..<`[size] of an array so that the [k]th smallest (zero-based) is at the
 * returned index, comparing and swapping the values at two indices with [compare] and [swap].
 */
private inline fun indexOfKthSmallest(
    k: Int,
    size: Int,
    compare: (i: Int, j: Int) -> Int,
    swap: (i: Int, j: Int) -> Unit,
): Int {
    if (k < 0 || k >= size) throw IndexOutOfBoundsException("k = $k, size = $size")
    var from = 0
    var to = size - 1
    while (from < to) {
        // move a random pivot to the end, then partition the values before it:
        // values < pivot, then values == pivot, then values > pivot
        swap(Random.nextInt(from, to + 1), to)
        var lessEnd = from
        var greaterStart = to
        var i = from
        while (i < greaterStart) {
            val comparison = compare(i, to)
            when {
                comparison < 0 -> swap(i++, lessEnd++)
                comparison > 0 -> swap(i, --greaterStart)
                else -> i++
            }
        }
        // the pivot joins the values equal to it
        swap(greaterStart++, to)
        when {
            k < lessEnd -> to = lessEnd - 1
            k < greaterStart -> return k
            else -> from = greaterStart
        }
    }
    return from
}

internal data class IndexedComparable<T : Comparable<T>>(val index: Int, val value: T) :
    Comparable<IndexedComparable<T>> {
    override fun compareTo(other: IndexedComparable<T>): Int = value.compareTo(other.value)
}

/**
 * Fast path of [Sequence.quantileOrNull] for the values of number storages, with [method]:
 * the storages of one or more columns, as if their values were flattened.
 * An [Interpolating][QuantileEstimationMethod.Interpolating] method interpolates between the values as [Double]s.
 * A [Selecting][QuantileEstimationMethod.Selecting] method selects one of the values, so the storages must hold
 * values of the same type, which is the type of the result, like for the values of a column.
 */
internal fun List<NumberColumnStorage<*>>.quantileOrNull(
    p: Double,
    skipNaN: Boolean,
    method: QuantileEstimationMethod<*, *>,
): Number? {
    check(p in 0.0..1.0) { "Quantile must be in range [0, 1]" }
    return when (method) {
        is QuantileEstimationMethod.Interpolating -> interpolatedQuantileOrNull(p, skipNaN, method)
        is QuantileEstimationMethod.Selecting -> selectedQuantileOrNull(p, skipNaN, method)
    }
}

/** [quantileOrNull] with an interpolating [method]: interpolated between the values as [Double]s. */
private fun List<NumberColumnStorage<*>>.interpolatedQuantileOrNull(
    p: Double,
    skipNaN: Boolean,
    method: QuantileEstimationMethod.Interpolating,
): Number? =
    quantileOfDoublesOrNull(skipNaN, nan = Double.NaN) { values ->
        method.quantile(p, values.size) { k -> values.quickSelect(k) }
    }

/**
 * [quantileOrNull] with a selecting [method]: one of the values, as a number of their type,
 * so they must all be of the same type.
 */
private fun List<NumberColumnStorage<*>>.selectedQuantileOrNull(
    p: Double,
    skipNaN: Boolean,
    method: QuantileEstimationMethod.Selecting,
): Number? {
    val valueClasses = map { it.valueClass }.distinct()
    require(valueClasses.size <= 1) {
        "Cannot select the quantile of values of different types with estimation method $method."
    }
    return when (val valueClass = valueClasses.singleOrNull()) {
        // no storages
        null -> null

        // Floats convert to Doubles and back exactly, and compare the same
        Double::class, Float::class ->
            quantileOfDoublesOrNull(skipNaN, nan = Double.NaN.toNumberOf(valueClass)) { values ->
                values.quickSelect(method.indexOfQuantile(p, values.size)).toNumberOf(valueClass)
            }

        // integers are selected as Longs, as Doubles can't represent all Longs
        else -> {
            val values = nonNullLongs()
            quantileByValueCount(values.size, singleValue = { values.single().toDouble() }) {
                values.quickSelect(method.indexOfQuantile(p, values.size)).toNumberOf(valueClass)
            }
        }
    }
}

/**
 * The quantile of the values as [Double]s, like [Sequence.quantileOrNull] gives it for floating point numbers:
 * [nan] if a value is `NaN`, unless [skipNaN], which leaves out `NaN` values.
 * The quantile of the other values is given by [quantileByValueCount] and [quantileOfMultipleValues].
 */
private inline fun List<NumberColumnStorage<*>>.quantileOfDoublesOrNull(
    skipNaN: Boolean,
    nan: Number,
    quantileOfMultipleValues: (values: DoubleArray) -> Number,
): Number? {
    val values = nonNullDoubles()
    return when {
        !skipNaN && values.any { it.isNaN() } -> nan

        else -> {
            val valuesWithoutNaN = values.withoutNaN()
            quantileByValueCount(valuesWithoutNaN.size, singleValue = { valuesWithoutNaN.single() }) {
                quantileOfMultipleValues(valuesWithoutNaN)
            }
        }
    }
}

/**
 * The quantile of [valueCount] values, like [Sequence.quantileOrNull] gives it: `null` without values,
 * the [singleValue] as a [Double], else the quantile of the [multipleValues].
 */
private inline fun quantileByValueCount(
    valueCount: Int,
    singleValue: () -> Double,
    multipleValues: () -> Number,
): Number? =
    when (valueCount) {
        0 -> null
        1 -> singleValue()
        else -> multipleValues()
    }

/** The number of values that are not `null`. */
private val List<NumberColumnStorage<*>>.nonNullCount: Int
    get() = sumOf { it.size - (it.nulls?.nullCount ?: 0) }

/** The values that are not `null`, converted to [Double], in a new array. */
private fun List<NumberColumnStorage<*>>.nonNullDoubles(): DoubleArray {
    val values = DoubleArray(nonNullCount)
    var next = 0
    forEachDouble { values[next++] = it }
    return values
}

/** The values that are not `null`, converted to [Long], in a new array. Only for integers. */
private fun List<NumberColumnStorage<*>>.nonNullLongs(): LongArray {
    val values = LongArray(nonNullCount)
    var next = 0
    for (storage in this) storage.forEachLong { _, value -> values[next++] = value }
    return values
}

/** These values without the `NaN` values: the same array if there are none. */
private fun DoubleArray.withoutNaN(): DoubleArray =
    when (val nonNaNCount = count { !it.isNaN() }) {
        size -> this

        else -> DoubleArray(nonNaNCount).also { nonNaNValues ->
            var next = 0
            for (value in this) if (!value.isNaN()) nonNaNValues[next++] = value
        }
    }

/** This value as a number of [valueClass]: a [Float] or a [Double], which can represent it exactly. */
private fun Double.toNumberOf(valueClass: KClass<*>): Number = if (valueClass == Float::class) toFloat() else this

/** This value as a number of [valueClass]: an integer type which can represent it exactly. */
private fun Long.toNumberOf(valueClass: KClass<*>): Number =
    when (valueClass) {
        Int::class -> toInt()
        Short::class -> toShort()
        Byte::class -> toByte()
        else -> this
    }
