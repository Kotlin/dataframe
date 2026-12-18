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
import org.jetbrains.kotlinx.dataframe.api.groupBy
import org.jetbrains.kotlinx.dataframe.api.sum
import org.jetbrains.kotlinx.dataframe.io.readJsonStr
import kotlin.random.Random

/**
 * Reads 200K JSON records with a `String` category of [distinct] values, and groups by it:
 * strings that are read as the same instance are hashed and compared faster.
 */
@State(Scope.Benchmark)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
open class ReadJsonStringsBenchmark {

    @Param("100", "100000")
    var distinct: Int = 0

    private lateinit var json: String
    private lateinit var df: DataFrame<*>

    @Setup
    fun setup() {
        val random = Random(42)
        json = (0..<200_000).joinToString(",", "[", "]") {
            """{"category": "category-${random.nextInt(distinct)}", "value": ${random.nextInt(1000)}}"""
        }
        df = DataFrame.readJsonStr(json)
    }

    @Benchmark
    fun readJson(): DataFrame<*> = DataFrame.readJsonStr(json)

    @Benchmark
    fun groupByCategory(): DataFrame<*> = df.groupBy("category").sum("value")
}
