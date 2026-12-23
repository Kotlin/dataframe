package org.jetbrains.kotlinx.dataframe

import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.BenchmarkMode
import kotlinx.benchmark.BenchmarkTimeUnit
import kotlinx.benchmark.Measurement
import kotlinx.benchmark.Mode
import kotlinx.benchmark.OutputTimeUnit
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.benchmark.Warmup
import org.jetbrains.kotlinx.dataframe.api.getDouble
import org.jetbrains.kotlinx.dataframe.api.getInt
import org.jetbrains.kotlinx.dataframe.api.getLong
import org.jetbrains.kotlinx.dataframe.api.group
import org.jetbrains.kotlinx.dataframe.api.into
import org.jetbrains.kotlinx.dataframe.api.pathOf
import org.jetbrains.kotlinx.dataframe.api.toDataFrame
import org.jetbrains.kotlinx.dataframe.columns.ColumnPath
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.getInt
import kotlin.random.Random

/**
 * Reads an `Int` from every row, the way an accessor generated for a `DataRow` could: boxed and cast, like
 * `row["int"] as Int`, or with the unboxed getters, like `row.getInt(path)`.
 *
 * With `polluted = true`, the setup first reads columns of other types the same way, so the calls inside the
 * library that every accessor shares (like `ColumnStorage.get`) see several kinds of storage, as in an application
 * with accessors of several types: then the JIT can't inline them for one kind of storage, and so can't remove the
 * boxing of the casting accessors.
 *
 * Run with `./gradlew core:testRowAccessBenchmark`; for the allocation per operation, run the JMH jar of
 * `./gradlew core:testBenchmarkJar` (in `core/build/benchmarks/test/jars/`) with `RowAccessBenchmark -prof gc`.
 */
@State(Scope.Benchmark)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 10, time = 1)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
open class RowAccessBenchmark {

    @Param("false", "true")
    var polluted: Boolean = false

    private val size = 1_000_000

    private lateinit var df: DataFrame<*>
    private val intPath: ColumnPath = pathOf("int")
    private val nestedIntPath: ColumnPath = pathOf("group", "nestedInt")

    @Setup
    fun setup() {
        val random = Random(42)
        df = (0..<size).toDataFrame {
            // mostly beyond the boxes of -128..127 that the JVM caches
            "int" from { random.nextInt() }
            "nestedInt" from { random.nextInt() }
            "long" from { random.nextLong() }
            "double" from { random.nextDouble() }
            "string" from { "value-$it" }
        }.group("nestedInt").into("group")
        if (polluted) pollute()
    }

    /** Reads columns of every type with each way of reading, so that the shared calls see several kinds of storage. */
    private fun pollute() {
        var sink = 0L
        repeat(3) {
            for (index in 0..<size) {
                val row = df[index]
                sink += (row["long"] as Long) + (row["double"] as Double).toLong() + (row["string"] as String).length
                sink += row.getLong(pathOf("long")) + row.getDouble(pathOf("double")).toLong()
                sink += row[nestedIntPath] as Int
            }
        }
        check(sink != 42L)
    }

    @Benchmark
    fun castByName(): Long {
        var sum = 0L
        for (index in 0..<size) sum += df[index]["int"] as Int
        return sum
    }

    @Benchmark
    fun castByPath(): Long {
        var sum = 0L
        for (index in 0..<size) sum += df[index][intPath] as Int
        return sum
    }

    @Benchmark
    fun unboxedByPath(): Long {
        var sum = 0L
        for (index in 0..<size) sum += df[index].getInt(intPath)
        return sum
    }

    @Benchmark
    fun castNested(): Long {
        var sum = 0L
        for (index in 0..<size) sum += df[index].getColumnGroup("group")["nestedInt"] as Int
        return sum
    }

    @Benchmark
    fun unboxedNested(): Long {
        var sum = 0L
        for (index in 0..<size) sum += df[index].getInt(nestedIntPath)
        return sum
    }

    /** For comparison: reading the column directly, without rows or looking the column up per value. */
    @Suppress("UNCHECKED_CAST")
    @Benchmark
    fun unboxedFromStorage(): Long {
        val values = df["int"].values() as ColumnStorage<Int>
        var sum = 0L
        for (index in 0..<size) sum += values.getInt(index)
        return sum
    }
}
