package org.jetbrains.kotlinx.dataframe.io

import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.api.aggregate
import org.jetbrains.kotlinx.dataframe.api.groupBy
import org.jetbrains.kotlinx.dataframe.api.max
import org.jetbrains.kotlinx.dataframe.api.mean
import org.jetbrains.kotlinx.dataframe.api.min
import org.jetbrains.kotlinx.dataframe.api.rows
import org.jetbrains.kotlinx.dataframe.api.sortBy
import java.io.File
import java.util.Random
import java.util.TreeMap

/**
 * [The One Billion Row Challenge](https://1brc.dev) ([repository](https://github.com/gunnarmorling/1brc)),
 * solved with DataFrame: read measurements `<station>;<temperature>`, one per line, and give the min, mean, and max
 * temperature per station, sorted by station, formatted like `{Abha=-23.0/18.0/59.2, Abidjan=-16.2/26.0/67.3, ...}`.
 *
 * With fewer rows than a billion, which wouldn't fit in memory as a DataFrame.
 */
internal object OneBillionRowChallenge {

    private class WeatherStation(val name: String, val meanTemperature: Double)

    /** The stations that the generator of the challenge uses, see `1brc/weather_stations.csv`. */
    private val weatherStations: List<WeatherStation> by lazy {
        val resource = OneBillionRowChallenge::class.java.getResourceAsStream("/1brc/weather_stations.csv")
        requireNotNull(resource).bufferedReader().useLines { lines ->
            lines.filterNot { it.startsWith("#") }
                .map { line ->
                    val (name, meanTemperature) = line.split(';')
                    WeatherStation(name, meanTemperature.toDouble())
                }.toList()
        }
    }

    /**
     * Writes [rows] measurements to [file], like `CreateMeasurements` of the challenge does:
     * at a random station, normally distributed around its mean temperature with a standard deviation of 10,
     * with one fractional digit. Gives the same measurements for the same [seed].
     */
    fun createMeasurements(file: File, rows: Int, seed: Long = 1) {
        val random = Random(seed)
        file.bufferedWriter().use { writer ->
            repeat(rows) {
                val station = weatherStations[random.nextInt(weatherStations.size)]
                val temperature = round(station.meanTemperature + 10 * random.nextGaussian())
                writer.write("${station.name};$temperature\n")
            }
        }
    }

    /** The result of the challenge for the measurements in [file], computed with DataFrame. */
    fun calculateAverages(file: File): String = readMeasurements(file).averagesByStation().format()

    fun readMeasurements(file: File): DataFrame<*> =
        DataFrame.readCsv(
            file = file,
            delimiter = ';',
            header = listOf("station", "temperature"),
            colTypes = mapOf("station" to ColType.String, "temperature" to ColType.Double),
        )

    fun DataFrame<*>.averagesByStation(): DataFrame<*> =
        groupBy("station").aggregate {
            min("temperature") into "min"
            mean("temperature") into "mean"
            max("temperature") into "max"
        }.sortBy("station")

    private fun DataFrame<*>.format(): String =
        rows().joinToString(prefix = "{", separator = ", ", postfix = "}") { row ->
            val temperatures = listOf("min", "mean", "max").map { round(row[it] as Double) }
            "${row["station"]}=${temperatures.joinToString("/")}"
        }

    /** The result of the challenge for the measurements in [file], computed without DataFrame, to check it. */
    fun calculateAveragesWithoutDataFrame(file: File): String {
        class Temperatures {
            var min = Double.POSITIVE_INFINITY
            var max = Double.NEGATIVE_INFINITY
            var sum = 0.0
            var count = 0

            fun add(temperature: Double) {
                min = minOf(min, temperature)
                max = maxOf(max, temperature)
                sum += temperature
                count++
            }

            override fun toString() = "${round(min)}/${round(sum / count)}/${round(max)}"
        }

        val temperaturesByStation = TreeMap<String, Temperatures>()
        file.forEachLine { line ->
            val (station, value) = line.split(';')
            temperaturesByStation.getOrPut(station) { Temperatures() }.add(value.toDouble())
        }
        return temperaturesByStation.toString()
    }

    /** Rounds to one fractional digit, towards positive infinity at a tie, like the challenge requires. */
    private fun round(value: Double): Double = Math.round(value * 10.0) / 10.0
}
