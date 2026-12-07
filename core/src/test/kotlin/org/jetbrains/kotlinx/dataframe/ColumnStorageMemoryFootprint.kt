package org.jetbrains.kotlinx.dataframe

import org.jetbrains.kotlinx.dataframe.api.toDataFrame
import org.jetbrains.kotlinx.dataframe.io.readCsvStr
import org.openjdk.jol.info.GraphLayout
import kotlin.random.Random

/**
 * Prints the retained memory of the values of typical columns.
 *
 * Only the object graph reachable from [DataColumn.values] is measured (storage + cell values), so shared objects
 * like the column `KType` don't distort the numbers.
 *
 * Run with `./gradlew core:columnStorageMemoryFootprint`.
 * See [ColumnStorageBenchmark] for the timings of the same columns.
 */
fun main() {
    val size = 1_000_000
    val random = Random(42)

    val built = (0 until size).toDataFrame {
        "int" from { random.nextInt() }
        "long" from { random.nextLong() }
        "double" from { random.nextDouble() }
        "boolean" from { random.nextBoolean() }
        "nullableInt" from { if (it % 10 == 0) null else random.nextInt() }
        "string" from { "s${it % 1000}" }
    }

    val csv = buildString {
        appendLine("int,double,boolean")
        repeat(size) { appendLine("${random.nextInt()},${random.nextDouble()},${random.nextBoolean()}") }
    }
    val read = DataFrame.readCsvStr(csv)

    println("Retained size of column values, $size rows")
    println("| source | column | type | retained size (MB) |")
    println("|---|---|---|---:|")
    for ((source, df) in listOf("toDataFrame" to built, "readCsvStr" to read)) {
        for (col in df.columns()) {
            val bytes = GraphLayout.parseInstance(col.values()).totalSize()
            println("| $source | ${col.name()} | ${col.type()} | ${"%.2f".format(bytes / 1024.0 / 1024.0)} |")
        }
    }
}
