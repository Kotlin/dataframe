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
import org.jetbrains.kotlinx.dataframe.api.fullJoin
import org.jetbrains.kotlinx.dataframe.api.innerJoin
import org.jetbrains.kotlinx.dataframe.api.leftJoin
import org.jetbrains.kotlinx.dataframe.api.toDataFrame
import kotlin.random.Random

/**
 * Joins a dataframe of 1M rows to one of 100K rows with a unique key per row,
 * of which 90 % occur in the left dataframe, by an `Int` key, a `String` key, or both.
 */
@State(Scope.Benchmark)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
open class JoinBenchmark {

    @Param("INT", "STRING", "INT_AND_STRING")
    lateinit var keys: String

    private lateinit var left: DataFrame<*>
    private lateinit var right: DataFrame<*>
    private lateinit var keyNames: Array<String>

    @Setup
    fun setup() {
        val random = Random(42)
        val rightRows = 100_000
        val leftKeys = IntArray(1_000_000) { random.nextInt(rightRows) }
        val rightKeys = (0..<rightRows).map { it + rightRows / 10 }.shuffled(random)
        left = leftKeys.indices.toDataFrame {
            "id" from { leftKeys[it] }
            "name" from { "name-${leftKeys[it]}" }
            "value" from { random.nextDouble() }
        }
        right = rightKeys.indices.toDataFrame {
            "id" from { rightKeys[it] }
            "name" from { "name-${rightKeys[it]}" }
            "payload" from { random.nextInt() }
        }
        keyNames = when (keys) {
            "INT" -> arrayOf("id")
            "STRING" -> arrayOf("name")
            else -> arrayOf("id", "name")
        }
    }

    @Benchmark
    fun innerJoin(): DataFrame<*> = left.innerJoin(right, *keyNames)

    @Benchmark
    fun leftJoin(): DataFrame<*> = left.leftJoin(right, *keyNames)

    @Benchmark
    fun fullJoin(): DataFrame<*> = left.fullJoin(right, *keyNames)
}
