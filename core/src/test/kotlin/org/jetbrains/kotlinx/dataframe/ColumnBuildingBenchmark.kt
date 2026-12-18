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
import org.jetbrains.kotlinx.dataframe.api.add
import org.jetbrains.kotlinx.dataframe.api.convert
import org.jetbrains.kotlinx.dataframe.api.prev
import org.jetbrains.kotlinx.dataframe.api.toDataFrame
import org.jetbrains.kotlinx.dataframe.api.update
import org.jetbrains.kotlinx.dataframe.api.with
import kotlin.random.Random

/** Computes a new column row by row: with `add`, `add` reading the previous new value, `update`, and `convert`. */
@State(Scope.Benchmark)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
open class ColumnBuildingBenchmark {

    @Param("100000")
    var rows: Int = 0

    private lateinit var df: DataFrame<*>

    @Setup
    fun setup() {
        val random = Random(42)
        df = (0..<rows).toDataFrame {
            "int" from { random.nextInt(1000) }
        }
    }

    @Benchmark
    fun add(): DataFrame<*> = df.add("double") { "int"<Int>() * 2 }

    @Benchmark
    fun addRunningTotal(): DataFrame<*> = df.add("total") { "int"<Int>() + (prev()?.newValue<Int>() ?: 0) }

    @Benchmark
    fun update(): DataFrame<*> = df.update("int").with { (it as Int) * 2 }

    @Benchmark
    fun convert(): DataFrame<*> = df.convert("int").with { (it as Int).toLong() }
}
