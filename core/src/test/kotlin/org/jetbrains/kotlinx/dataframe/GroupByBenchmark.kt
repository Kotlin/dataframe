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
import org.jetbrains.kotlinx.dataframe.api.GroupBy
import org.jetbrains.kotlinx.dataframe.api.aggregate
import org.jetbrains.kotlinx.dataframe.api.count
import org.jetbrains.kotlinx.dataframe.api.groupBy
import org.jetbrains.kotlinx.dataframe.api.max
import org.jetbrains.kotlinx.dataframe.api.mean
import org.jetbrains.kotlinx.dataframe.api.toDataFrame
import org.jetbrains.kotlinx.dataframe.columns.toColumnSet
import kotlin.random.Random

@State(Scope.Benchmark)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MILLISECONDS)
open class GroupByBenchmark {

    @Param(
        "ROWS_10K_GROUPS_10_KEYS_1_VALUES_4",
        "ROWS_100K_GROUPS_10_KEYS_1_VALUES_4",
        "ROWS_100K_GROUPS_1K_KEYS_1_VALUES_4",
        "ROWS_100K_GROUPS_1K_KEYS_3_VALUES_4",
        "ROWS_100K_GROUPS_1K_KEYS_1_VALUES_32",
        "ROWS_1M_GROUPS_1K_KEYS_1_VALUES_4",
        "ROWS_1M_GROUPS_100K_KEYS_1_VALUES_4",
    )
    lateinit var scenario: String

    private lateinit var df: DataFrame<*>
    private lateinit var keyColumnNames: Array<String>

    @Setup
    fun setup() {
        val parameters = GroupByScenario.valueOf(scenario)
        val random = Random(42)
        val groupIds = (0 until parameters.rows).map { it % parameters.groups }.shuffled(random)

        df = (0 until parameters.rows).toDataFrame {
            "key1" from { groupIds[it] }
            if (parameters.keys == 3) {
                "key2" from { "bucket_${groupIds[it] % 17}" }
                "key3" from { groupIds[it] % 31 }
            }
            repeat(parameters.values) { columnIndex ->
                "value$columnIndex" from { random.nextInt() }
            }
        }
        keyColumnNames = Array(parameters.keys) { "key${it + 1}" }
    }

    @Benchmark
    fun groupBy(): GroupBy<*, *> = df.groupBy { keyColumnNames.toColumnSet() }

    /** A statistic of one column per group. */
    @Benchmark
    fun groupByMean(): DataFrame<*> = df.groupBy { keyColumnNames.toColumnSet() }.mean("value0")

    /** Several statistics per group, in an `aggregate` body. */
    @Benchmark
    fun groupByAggregate(): DataFrame<*> =
        df.groupBy { keyColumnNames.toColumnSet() }.aggregate {
            mean("value0") into "mean"
            max("value1") into "max"
            count() into "count"
        }
}

private enum class GroupByScenario(
    val rows: Int,
    val groups: Int,
    val keys: Int,
    val values: Int,
) {
    ROWS_10K_GROUPS_10_KEYS_1_VALUES_4(10_000, 10, 1, 4),
    ROWS_100K_GROUPS_10_KEYS_1_VALUES_4(100_000, 10, 1, 4),
    ROWS_100K_GROUPS_1K_KEYS_1_VALUES_4(100_000, 1_000, 1, 4),
    ROWS_100K_GROUPS_1K_KEYS_3_VALUES_4(100_000, 1_000, 3, 4),
    ROWS_100K_GROUPS_1K_KEYS_1_VALUES_32(100_000, 1_000, 1, 32),
    ROWS_1M_GROUPS_1K_KEYS_1_VALUES_4(1_000_000, 1_000, 1, 4),
    ROWS_1M_GROUPS_100K_KEYS_1_VALUES_4(1_000_000, 100_000, 1, 4),
}
