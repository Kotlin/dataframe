package org.jetbrains.kotlinx.dataframe.io

import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.io.OneBillionRowChallenge.averagesByStation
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
import org.openjdk.jmh.annotations.TearDown
import org.openjdk.jmh.annotations.Warmup
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * [The One Billion Row Challenge](https://1brc.dev), with fewer rows, see [OneBillionRowChallenge]:
 * reading the measurements, computing the min, mean, and max per station of read measurements,
 * and both together, as the challenge does.
 */
@BenchmarkMode(Mode.SingleShotTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 5)
@Measurement(iterations = 10)
@Fork(1)
open class OneBillionRowChallengeBenchmark {

    @State(Scope.Benchmark)
    open class MeasurementsFile {

        @Param("1000000", "10000000")
        var rows = 0

        lateinit var file: File

        @Setup
        fun setup() {
            file = File.createTempFile("measurements-$rows-", ".txt")
            OneBillionRowChallenge.createMeasurements(file, rows)
        }

        @TearDown
        fun tearDown() {
            file.delete()
        }
    }

    /** Read measurements, only for the benchmark that needs them, so they don't take up memory in the others. */
    @State(Scope.Benchmark)
    open class Measurements {

        lateinit var dataFrame: DataFrame<*>

        @Setup
        fun setup(measurementsFile: MeasurementsFile) {
            dataFrame = OneBillionRowChallenge.readMeasurements(measurementsFile.file)
        }
    }

    @Benchmark
    fun readMeasurements(measurementsFile: MeasurementsFile): DataFrame<*> =
        OneBillionRowChallenge.readMeasurements(measurementsFile.file)

    @Benchmark
    fun averagesByStation(measurements: Measurements): DataFrame<*> = measurements.dataFrame.averagesByStation()

    @Benchmark
    fun calculateAverages(measurementsFile: MeasurementsFile): String =
        OneBillionRowChallenge.calculateAverages(measurementsFile.file)
}
