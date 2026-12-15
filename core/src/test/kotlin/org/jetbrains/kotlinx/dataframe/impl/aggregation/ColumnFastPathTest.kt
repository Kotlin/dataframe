package org.jetbrains.kotlinx.dataframe.impl.aggregation

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.asSequence
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.Aggregator
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.Aggregators
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.indexOfAggregationResult
import org.jetbrains.kotlinx.dataframe.impl.aggregation.aggregators.toValueType
import org.jetbrains.kotlinx.dataframe.impl.columns.NumberColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.PrimitiveColumnStorage
import org.jetbrains.kotlinx.dataframe.math.QuantileEstimationMethod
import org.jetbrains.kotlinx.dataframe.math.quantileOrNull
import org.junit.Test
import kotlin.random.Random
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

/**
 * The fast paths of the aggregators (see [Aggregator.columnFastPath]) must give exactly the same results as
 * aggregating the values of the column as a sequence: the same value, compared with [equals]
 * (so `-0.0` is not `0.0`), and of the same class.
 */
class ColumnFastPathTest {

    private class NumberType<T : Number>(val type: KType, val convert: (Double) -> T, val extremes: List<T>)

    private val numberTypes = listOf(
        NumberType(typeOf<Double>(), { it }, listOf(Double.MAX_VALUE, Double.MIN_VALUE)),
        NumberType(typeOf<Float>(), { it.toFloat() }, listOf(Float.MAX_VALUE, Float.MIN_VALUE)),
        NumberType(typeOf<Int>(), { it.toInt() }, listOf(Int.MAX_VALUE, Int.MAX_VALUE, Int.MIN_VALUE)),
        NumberType(typeOf<Long>(), { it.toLong() }, listOf(Long.MAX_VALUE, Long.MAX_VALUE, Long.MIN_VALUE)),
        NumberType(typeOf<Short>(), { it.toInt().toShort() }, listOf(Short.MAX_VALUE, Short.MIN_VALUE)),
        NumberType(typeOf<Byte>(), { it.toInt().toByte() }, listOf(Byte.MAX_VALUE, Byte.MAX_VALUE)),
    )

    private val sample = listOf(3.5, -1.25, 0.0, -0.0, 2.0, 1e10, -7.0, 2.0, 0.1, 0.2, 0.3)
    private val special = listOf(Double.NaN, 1.0, Double.POSITIVE_INFINITY, -0.0, Double.NaN, Double.NEGATIVE_INFINITY)
    private val random = Random(42).let { random -> List(1000) { random.nextDouble(-1e6, 1e6) } }

    /** Columns of [numberType] with all kinds of values: with and without `null`, `NaN`, empty, etc. */
    private fun <T : Number> columns(numberType: NumberType<T>): Map<String, List<T?>> {
        val convert = numberType.convert
        return mapOf(
            "sample" to sample.map(convert),
            "with special values" to (sample + special).map(convert),
            "starting with NaN" to (special + sample).map(convert),
            "only NaN" to listOf(Double.NaN, Double.NaN).map(convert),
            "extremes" to numberType.extremes,
            "with nulls" to (sample + special).mapIndexed { i, value -> if (i % 3 == 0) null else convert(value) },
            "nulls around" to listOf(null, null) + sample.map(convert) + listOf(null),
            "only nulls" to listOf(null, null, null),
            "empty" to emptyList(),
            "single" to listOf(convert(5.0)),
            "single null" to listOf(null),
            "random" to random.mapIndexed { i, value -> if (i % 7 == 0) null else convert(value) },
        )
    }

    private val aggregators: List<Pair<String, (KType) -> Aggregator<*, *>>> = buildList {
        for (skipNaN in listOf(true, false)) {
            add("sum(skipNaN=$skipNaN)" to { type -> Aggregators.sum(skipNaN, type) })
            add("mean(skipNaN=$skipNaN)" to { _ -> Aggregators.mean(skipNaN) })
            add("min(skipNaN=$skipNaN)" to { _ -> Aggregators.min<Comparable<Any>>(skipNaN) })
            add("max(skipNaN=$skipNaN)" to { _ -> Aggregators.max<Comparable<Any>>(skipNaN) })
            add("median(skipNaN=$skipNaN)" to { _ -> Aggregators.medianCommon<Comparable<Any>>(skipNaN) })
            for (percentile in listOf(0.0, 12.5, 25.0, 50.0, 99.0, 100.0)) {
                add(
                    "percentile($percentile, skipNaN=$skipNaN)" to
                        { _ -> Aggregators.percentileCommon<Comparable<Any>>(percentile, skipNaN) },
                )
            }
            for (ddof in 0..2) {
                add("std(skipNaN=$skipNaN, ddof=$ddof)" to { _ -> Aggregators.std(skipNaN, ddof) })
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun `fast paths give the same results as aggregating sequences`() {
        for (numberType in numberTypes) {
            for ((case, values) in columns(numberType)) {
                val type = numberType.type.withNullability(values.any { it == null })
                for ((name, getAggregator) in aggregators) {
                    val aggregator = getAggregator(numberType.type) as Aggregator<Number, Any?>
                    // a new column for every aggregation, as columns cache their statistics
                    val column = DataColumn.createValueColumn("column", values, type) as DataColumn<Number?>
                    // (empty columns share empty reference storage)
                    if (values.isNotEmpty()) column.values().shouldBeInstanceOf<NumberColumnStorage<*>>()

                    val expected = aggregator.aggregateSequence(column.asSequence(), type.toValueType())
                    val actual = aggregator.aggregateSingleColumn(column)

                    withClue("$name of $case of type $type: $values, expected $expected but was $actual") {
                        shouldBeExactly(actual, expected)
                    }
                }
            }
        }
    }

    /** Boxed `equals`: `NaN` equals `NaN`, `-0.0` doesn't equal `0.0`; and of the same class. */
    private fun shouldBeExactly(actual: Any?, expected: Any?) {
        (actual == expected) shouldBe true
        actual?.javaClass shouldBe expected?.javaClass
    }

    private fun column(numberType: NumberType<*>, values: List<Number?>): DataColumn<Number?> =
        DataColumn.createValueColumn(
            name = "column",
            values = values,
            type = numberType.type.withNullability(values.any { it == null }),
        ) as DataColumn<Number?>

    /** The aggregators that flatten multiple columns, which have a fast path for them. */
    private val flatteningAggregators = aggregators.filter { (name, _) ->
        listOf("median", "percentile", "std").any { name.startsWith(it) }
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun `fast paths of multiple columns give the same results as aggregating their flattened values`() {
        for (numberType1 in numberTypes) {
            for (numberType2 in numberTypes) {
                val cases1 = columns(numberType1).entries.toList()
                val cases2 = columns(numberType2).entries.toList().reversed()
                for ((case1, case2) in cases1.zip(cases2)) {
                    val columns = listOf(
                        column(numberType1, case1.value),
                        column(numberType2, case2.value),
                        column(
                            numberType1,
                            case2.value.map {
                                it?.let { value ->
                                    numberType1.convert(value.toDouble())
                                }
                            },
                        ),
                    )
                    for ((name, getAggregator) in flatteningAggregators) {
                        val aggregator = getAggregator(numberType1.type) as Aggregator<Number, Any?>
                        // like FlatteningMultipleColumnsHandler without the fast path
                        val expected = runCatching {
                            aggregator.aggregateSequence(
                                values = columns.asSequence().flatMap { it.asSequence() },
                                valueType = aggregator.calculateValueType(columns.map { it.type() }.toSet()),
                            )
                        }
                        val actual = runCatching { aggregator.aggregateMultipleColumns(columns.asSequence()) }

                        withClue("$name of ${case1.key}, ${case2.key}: ${columns.map { it.type() }}") {
                            // e.g. the median of Ints and Doubles fails either way
                            actual.exceptionOrNull()?.javaClass shouldBe expected.exceptionOrNull()?.javaClass
                            shouldBeExactly(actual.getOrNull(), expected.getOrNull())
                        }
                    }
                }
            }
        }
    }

    private val selectingAggregators: List<Pair<String, Aggregator<Comparable<Any>, Comparable<Any>?>>> =
        listOf(true, false).flatMap { skipNaN ->
            listOf(
                "min(skipNaN=$skipNaN)" to Aggregators.min<Comparable<Any>>(skipNaN),
                "max(skipNaN=$skipNaN)" to Aggregators.max<Comparable<Any>>(skipNaN),
            )
        }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun `index fast paths give the same index as for the values as a sequence`() {
        for (numberType in numberTypes) {
            for ((case, values) in columns(numberType)) {
                val column = column(numberType, values) as DataColumn<Comparable<Any>?>
                for ((name, aggregator) in selectingAggregators) {
                    val expected = aggregator.indexOfAggregationResult(column.asSequence(), column.type())
                    val actual = aggregator.indexOfAggregationResult(column)

                    withClue("$name of $case of type ${column.type()}: $values") {
                        actual shouldBe expected
                    }
                }
            }
        }
    }

    private val quantileMethods = listOf(
        QuantileEstimationMethod.R1,
        QuantileEstimationMethod.R3,
        QuantileEstimationMethod.R7,
        QuantileEstimationMethod.R8,
    )

    @Suppress("UNCHECKED_CAST")
    @Test
    fun `the quantile fast path gives the same result as the sequence path with every estimation method`() {
        for (numberType1 in numberTypes) {
            for (numberType2 in numberTypes) {
                val sameType = numberType1 === numberType2
                val cases1 = columns(numberType1).entries.toList()
                val cases2 = columns(numberType2).entries.toList().reversed()
                // two columns, and, for one type, each column alone
                val columnCases = cases1.zip(cases2).map { (case1, case2) ->
                    "${case1.key}, ${case2.key}" to
                        listOf(column(numberType1, case1.value), column(numberType2, case2.value))
                } +
                    if (sameType) {
                        cases1.map { (case, values) ->
                            case to listOf(column(numberType1, values))
                        }
                    } else {
                        emptyList()
                    }
                for ((case, columns) in columnCases) {
                    // (empty columns share empty reference storage)
                    val storages = columns.mapNotNull { it.values() as? NumberColumnStorage<*> }
                    val values = columns.flatMap { it.values() }.filterNotNull() as List<Number>
                    // like the values of a column of their type, or, for different types, as Doubles
                    val (sequence, type) = when {
                        sameType -> values.asSequence() to numberType1.type
                        else -> values.map { it.toDouble() }.asSequence() to typeOf<Double>()
                    }
                    for (method in quantileMethods) {
                        // a selected value is of the type of the values
                        if (!sameType && method is QuantileEstimationMethod.Selecting) continue
                        for (skipNaN in listOf(true, false)) {
                            for (p in listOf(0.0, 0.125, 0.25, 0.5, 0.99, 1.0)) {
                                val expected = (sequence as Sequence<Any>).quantileOrNull(
                                    p = p,
                                    type = type,
                                    skipNaN = skipNaN,
                                    method = method as QuantileEstimationMethod<Comparable<Any>, *>,
                                )
                                val actual = storages.quantileOrNull(p, skipNaN, method)

                                withClue("$method, p=$p, skipNaN=$skipNaN of $case: $type") {
                                    shouldBeExactly(actual, expected)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun `min and max of Char and Boolean columns give the same results as for the values as a sequence`() {
        val columns = listOf(
            typeOf<Char>() to listOf('b', 'a', 'c', 'a', 'c'),
            typeOf<Char?>() to listOf(null, 'z', null, 'a', 'z', 'a'),
            typeOf<Char?>() to listOf(null, null),
            typeOf<Boolean>() to listOf(true, false, true, false),
            typeOf<Boolean?>() to listOf(null, true, null, false, true, false),
            typeOf<Boolean>() to listOf(true, true),
        )
        for ((type, values) in columns) {
            for ((name, aggregator) in selectingAggregators) {
                // a new column for every aggregation, as columns cache their statistics
                val column = DataColumn.createValueColumn("column", values, type) as DataColumn<Comparable<Any>?>
                val storage = column.values().shouldBeInstanceOf<PrimitiveColumnStorage<*>>()

                withClue("$name of $type: $values") {
                    val expectedIndex = aggregator.indexOfAggregationResult(column.asSequence(), type)
                    aggregator.indexOfResultFastPath!!(storage) shouldBe expectedIndex
                    aggregator.indexOfAggregationResult(column) shouldBe expectedIndex

                    val expected = aggregator.aggregateSequence(column.asSequence(), type.toValueType())
                    shouldBeExactly(aggregator.aggregateSingleColumn(column), expected)
                }
            }
        }
    }
}
