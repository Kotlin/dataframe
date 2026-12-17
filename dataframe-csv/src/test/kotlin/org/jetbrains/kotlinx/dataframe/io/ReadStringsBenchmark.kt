package org.jetbrains.kotlinx.dataframe.io

import org.jetbrains.kotlinx.dataframe.DataFrame
import org.openjdk.jmh.annotations.Benchmark
import org.openjdk.jmh.annotations.BenchmarkMode
import org.openjdk.jmh.annotations.Fork
import org.openjdk.jmh.annotations.Measurement
import org.openjdk.jmh.annotations.Mode
import org.openjdk.jmh.annotations.OutputTimeUnit
import org.openjdk.jmh.annotations.Param
import org.openjdk.jmh.annotations.Scope
import org.openjdk.jmh.annotations.Setup
import org.openjdk.jmh.annotations.State
import org.openjdk.jmh.annotations.Warmup
import java.util.Random
import java.util.concurrent.TimeUnit

/**
 * Reading a column of 1M strings with [distinct] distinct values, in random order,
 * from few (deduplicated while reading) to all unique (deduplicated only until there are too many distinct strings).
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 10, time = 1)
@Fork(1)
@State(Scope.Benchmark)
open class ReadStringsBenchmark {

    @Param("10", "10000", "50000", "1000000")
    var distinct = 0

    private lateinit var csv: String

    @Setup
    fun setup() {
        val random = Random(1)
        val rows = 1_000_000
        csv = (0..<rows).joinToString("\n", prefix = "string\n") { index ->
            // all values once if they're unique, else random ones
            val value = if (distinct == rows) index else random.nextInt(distinct)
            "value-$value"
        }
    }

    @Benchmark
    fun readStrings(): DataFrame<*> = DataFrame.readCsvStr(csv)
}
