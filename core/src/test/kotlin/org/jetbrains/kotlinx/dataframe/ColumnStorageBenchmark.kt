package org.jetbrains.kotlinx.dataframe

import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.BenchmarkMode
import kotlinx.benchmark.BenchmarkTimeUnit
import kotlinx.benchmark.Blackhole
import kotlinx.benchmark.Measurement
import kotlinx.benchmark.Mode
import kotlinx.benchmark.OutputTimeUnit
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.benchmark.Warmup
import org.jetbrains.kotlinx.dataframe.api.convertToDouble
import org.jetbrains.kotlinx.dataframe.api.corr
import org.jetbrains.kotlinx.dataframe.api.cumSum
import org.jetbrains.kotlinx.dataframe.api.dropNA
import org.jetbrains.kotlinx.dataframe.api.dropNulls
import org.jetbrains.kotlinx.dataframe.api.filter
import org.jetbrains.kotlinx.dataframe.api.groupBy
import org.jetbrains.kotlinx.dataframe.api.map
import org.jetbrains.kotlinx.dataframe.api.max
import org.jetbrains.kotlinx.dataframe.api.maxBy
import org.jetbrains.kotlinx.dataframe.api.mean
import org.jetbrains.kotlinx.dataframe.api.median
import org.jetbrains.kotlinx.dataframe.api.min
import org.jetbrains.kotlinx.dataframe.api.sortBy
import org.jetbrains.kotlinx.dataframe.api.std
import org.jetbrains.kotlinx.dataframe.api.sum
import org.jetbrains.kotlinx.dataframe.api.toDataFrame
import org.jetbrains.kotlinx.dataframe.api.toDoubleArray
import org.jetbrains.kotlinx.dataframe.api.values
import org.jetbrains.kotlinx.dataframe.api.withItself
import kotlin.random.Random
import kotlin.reflect.typeOf

/**
 * Measures the operations that touch column storage directly:
 * creating a column from a list, reading values, and frame operations that build new columns.
 *
 * Run with `./gradlew core:testColumnStorageBenchmark`.
 * The retained memory of the same columns is reported by [ColumnStorageMemoryFootprint].
 */
@State(Scope.Benchmark)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 10, time = 1)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
open class ColumnStorageBenchmark {

    @Param("1000000")
    var size: Int = 0

    private lateinit var intValues: List<Int>
    private lateinit var doubleValues: List<Double>
    private lateinit var df: DataFrame<*>
    private lateinit var intCol: DataColumn<Int>
    private lateinit var doubleCol: DataColumn<Double>
    private lateinit var nullableIntCol: DataColumn<Int?>
    private lateinit var nullableDoubleCol: DataColumn<Double?>
    private lateinit var charCol: DataColumn<Char>

    @Setup
    fun setup() {
        val random = Random(42)
        intValues = List(size) { random.nextInt() }
        doubleValues = List(size) { random.nextDouble() }
        df = (0 until size).toDataFrame {
            "int" from { intValues[it] }
            "double" from { doubleValues[it] }
            "nullableInt" from { if (it % 10 == 0) null else intValues[it] }
            "nullableDouble" from { if (it % 10 == 0) null else doubleValues[it] }
            "category" from { "c${it % 100}" }
        }
        @Suppress("UNCHECKED_CAST")
        intCol = df["int"] as DataColumn<Int>

        @Suppress("UNCHECKED_CAST")
        doubleCol = df["double"] as DataColumn<Double>

        @Suppress("UNCHECKED_CAST")
        nullableIntCol = df["nullableInt"] as DataColumn<Int?>

        @Suppress("UNCHECKED_CAST")
        nullableDoubleCol = df["nullableDouble"] as DataColumn<Double?>

        // not in `df`, so the benchmarks of whole frames stay comparable;
        // mostly beyond ASCII, as the JVM caches the boxes of ASCII chars
        charCol = DataColumn.createValueColumn("char", List(size) { Char(random.nextInt(32, 0x3000)) }, typeOf<Char>())
    }

    /**
     * A new column with the same values: statistics are cached per column, so each invocation aggregates a fresh one.
     * `values()` of a column is a `List`, which `createValueColumn` reuses without copying.
     */
    private fun <T> DataColumn<T>.fresh(): DataColumn<T> =
        DataColumn.createValueColumn(name(), values() as List<T>, type())

    @Benchmark
    fun createIntColumn(): DataColumn<Int> = DataColumn.createValueColumn("x", intValues, typeOf<Int>())

    @Benchmark
    fun createDoubleColumn(): DataColumn<Double> = DataColumn.createValueColumn("x", doubleValues, typeOf<Double>())

    @Benchmark
    fun indexedAccessInt(): Long {
        var sum = 0L
        for (i in 0 until intCol.size()) sum += intCol[i]
        return sum
    }

    @Benchmark
    fun iterateNullableInt(bh: Blackhole) {
        for (value in nullableIntCol.values()) bh.consume(value)
    }

    @Benchmark
    fun sumInt(): Number = intCol.fresh().sum()

    @Benchmark
    fun sumNullableInt(): Number = nullableIntCol.fresh().sum()

    @Benchmark
    fun meanDouble(): Double = doubleCol.fresh().mean()

    @Benchmark
    fun meanNullableDouble(): Double = nullableDoubleCol.fresh().mean()

    @Benchmark
    fun stdDouble(): Double = doubleCol.fresh().std()

    @Benchmark
    fun minInt(): Int = intCol.fresh().min()

    @Benchmark
    fun maxNullableDouble(): Double = nullableDoubleCol.fresh().max()

    @Benchmark
    fun medianDouble(): Double = doubleCol.fresh().median()

    @Benchmark
    fun cumSumInt(): DataColumn<Int> = intCol.cumSum()

    @Benchmark
    fun cumSumNullableDouble(): DataColumn<Double> = nullableDoubleCol.cumSum()

    // statistics of multiple columns, and these operations, are not cached
    @Benchmark
    fun stdOfTwoColumns(): Double = df.std("double", "int")

    @Benchmark
    fun medianOfTwoColumns(): Any = df.median("double", "nullableDouble")

    @Benchmark
    fun maxByDouble(): DataRow<*> = df.maxBy("double")

    @Benchmark
    fun groupByMaxBy(): DataFrame<*> = df.groupBy("category").maxBy("double").values()

    @Benchmark
    fun corrFrame(): DataFrame<*> = df.corr("int", "double").withItself()

    @Benchmark
    fun dropNullsFrame(): DataFrame<*> = df.dropNulls()

    @Benchmark
    fun dropNANullableDouble(): DataColumn<Double> = nullableDoubleCol.dropNA()

    @Benchmark
    fun toDoubleArray(): DoubleArray = doubleCol.toDoubleArray()

    @Benchmark
    fun maxChar(): Char = charCol.fresh().max()

    @Benchmark
    fun convertIntToDouble(): DataColumn<Double> = intCol.convertToDouble()

    @Benchmark
    fun mapInt(): DataColumn<Int> = intCol.map { it / 2 }

    @Benchmark
    fun filterFrame(): DataFrame<*> = df.filter { (it["int"] as Int) % 2 == 0 }

    @Benchmark
    fun sortFrame(): DataFrame<*> = df.sortBy("double")

    @Benchmark
    fun groupByMean(): DataFrame<*> = df.groupBy("category").mean("double")
}
