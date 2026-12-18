package org.jetbrains.kotlinx.dataframe

import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.BenchmarkMode
import kotlinx.benchmark.BenchmarkTimeUnit
import kotlinx.benchmark.Measurement
import kotlinx.benchmark.Mode
import kotlinx.benchmark.OutputTimeUnit
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.benchmark.Warmup
import org.jetbrains.kotlinx.dataframe.api.concat
import org.jetbrains.kotlinx.dataframe.api.toDataFrame
import kotlin.random.Random

/**
 * Concatenates 10 dataframes of 100K rows each, with an `Int`, a `Double` with nulls, a `Boolean`,
 * and a `String` column.
 */
@State(Scope.Benchmark)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
open class ConcatBenchmark {

    private lateinit var parts: List<DataFrame<*>>

    @Setup
    fun setup() {
        val random = Random(42)
        parts = List(10) {
            (0..<100_000).toDataFrame {
                "int" from { random.nextInt() }
                "double" from { if (random.nextInt(10) == 0) null else random.nextDouble() }
                "boolean" from { random.nextBoolean() }
                "string" from { "value-${random.nextInt(1000)}" }
            }
        }
    }

    @Benchmark
    fun concat(): DataFrame<*> = parts.concat()
}
