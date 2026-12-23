package org.jetbrains.kotlinx.dataframe.impl.columns

import com.danrusu.pods4k.immutableArrays.ImmutableDoubleArray
import com.danrusu.pods4k.immutableArrays.ImmutableFloatArray
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.Infer
import org.jetbrains.kotlinx.dataframe.api.cast
import org.jetbrains.kotlinx.dataframe.api.concat
import org.jetbrains.kotlinx.dataframe.api.convert
import org.jetbrains.kotlinx.dataframe.api.convertTo
import org.jetbrains.kotlinx.dataframe.api.convertToDouble
import org.jetbrains.kotlinx.dataframe.api.convertToInt
import org.jetbrains.kotlinx.dataframe.api.corr
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.dropNA
import org.jetbrains.kotlinx.dataframe.api.dropNaNs
import org.jetbrains.kotlinx.dataframe.api.dropNulls
import org.jetbrains.kotlinx.dataframe.api.groupBy
import org.jetbrains.kotlinx.dataframe.api.map
import org.jetbrains.kotlinx.dataframe.api.mapIndexed
import org.jetbrains.kotlinx.dataframe.api.maxBy
import org.jetbrains.kotlinx.dataframe.api.maxByOrNull
import org.jetbrains.kotlinx.dataframe.api.maxOrNull
import org.jetbrains.kotlinx.dataframe.api.median
import org.jetbrains.kotlinx.dataframe.api.minByOrNull
import org.jetbrains.kotlinx.dataframe.api.minOrNull
import org.jetbrains.kotlinx.dataframe.api.percentile
import org.jetbrains.kotlinx.dataframe.api.remove
import org.jetbrains.kotlinx.dataframe.api.std
import org.jetbrains.kotlinx.dataframe.api.toByteArray
import org.jetbrains.kotlinx.dataframe.api.toDoubleArray
import org.jetbrains.kotlinx.dataframe.api.toFloatArray
import org.jetbrains.kotlinx.dataframe.api.toIntArray
import org.jetbrains.kotlinx.dataframe.api.toLong
import org.jetbrains.kotlinx.dataframe.api.toLongArray
import org.jetbrains.kotlinx.dataframe.api.toShortArray
import org.jetbrains.kotlinx.dataframe.api.values
import org.jetbrains.kotlinx.dataframe.api.withItself
import org.jetbrains.kotlinx.dataframe.columns.ColumnGroup
import org.junit.Test
import java.util.BitSet
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/**
 * Operations with a fast path for primitive storage must give exactly the same results as for the same values
 * in reference storage, which they read boxed, like before there was primitive storage.
 */
class PrimitiveStorageFastPathTest {

    private val size = 300
    private val random = Random(7)

    private fun <T> values(value: (index: Int) -> T): List<T> = List(size, value)

    private val columns: List<Triple<String, List<Any?>, KType>> = listOf(
        Triple("int", values { random.nextInt(-5, 5) }, typeOf<Int>()),
        Triple("nullableInt", values { if (it % 7 == 0) null else random.nextInt(-5, 5) }, typeOf<Int?>()),
        Triple("long", values { random.nextLong(-1000, 1000) }, typeOf<Long>()),
        Triple("plainDouble", values { random.nextDouble(-1.0, 1.0) }, typeOf<Double>()),
        Triple(
            "double",
            values {
                when (it % 11) {
                    0 -> Double.NaN
                    1 -> -0.0
                    else -> random.nextDouble(-1.0, 1.0)
                }
            },
            typeOf<Double>(),
        ),
        Triple(
            "nullableDouble",
            values {
                when (it % 5) {
                    0 -> null
                    1 -> Double.NaN
                    else -> random.nextDouble(-1.0, 1.0)
                }
            },
            typeOf<Double?>(),
        ),
        Triple(
            "nullableFloat",
            values {
                when (it % 4) {
                    0 -> null
                    1 -> Float.NaN
                    else -> random.nextFloat()
                }
            },
            typeOf<Float?>(),
        ),
        Triple("short", values { random.nextInt(-100, 100).toShort() }, typeOf<Short>()),
        Triple("byte", values { random.nextInt(-100, 100).toByte() }, typeOf<Byte>()),
        Triple("string", values { if (it % 3 == 0) null else "s${it % 4}" }, typeOf<String?>()),
        Triple("char", values { 'a' + random.nextInt(26) }, typeOf<Char>()),
        Triple("nullableBoolean", values { if (it % 6 == 0) null else random.nextBoolean() }, typeOf<Boolean?>()),
    )

    /**
     * Primitive storage of nullable floating point numbers with `NaN` where the values are `null`:
     * storage built from arrays can hold any placeholder there.
     */
    private fun storageWithNaNPlaceholders(values: List<Any?>): ColumnStorage<*>? {
        val nulls = NullMask.of(BitSet().apply { values.indices.filter { values[it] == null }.forEach(::set) }, size)
        return when {
            values.all { it is Double? } ->
                DoubleColumnStorage(ImmutableDoubleArray(size) { values[it] as Double? ?: Double.NaN }, nulls)

            values.all { it is Float? } ->
                FloatColumnStorage(ImmutableFloatArray(size) { values[it] as Float? ?: Float.NaN }, nulls)

            else -> null
        }
    }

    /** The columns, in primitive storage or all in reference storage, also nested in a column group. */
    private fun frame(primitive: Boolean): AnyFrame {
        val columns = columns.map { (name, values, type) ->
            val storage = when {
                !primitive -> values.toObjectStorageForPrimitiveTypes()
                type.isMarkedNullable -> storageWithNaNPlaceholders(values) ?: values.toColumnStorage(type)
                else -> values.toColumnStorage(type)
            }
            DataColumn.createValueColumn(name, storage, type)
        }
        val group = DataColumn.createColumnGroup("group", dataFrameOf(columns.take(2) + columns[5]))
        return dataFrameOf(columns + group)
    }

    private val primitive = frame(primitive = true)
    private val boxed = frame(primitive = false)

    private val operations: List<Pair<String, (AnyFrame) -> Any?>> = buildList {
        add("dropNulls()" to { it.dropNulls() })
        add("dropNulls(whereAllNull)" to { it.dropNulls(whereAllNull = true) })
        add("dropNulls(columns)" to { it.dropNulls("nullableInt", "nullableFloat") })
        add("dropNulls(columns, whereAllNull)" to { it.dropNulls("nullableInt", "string", whereAllNull = true) })
        add("dropNA()" to { it.dropNA() })
        add("dropNA(whereAllNA)" to { it.dropNA(whereAllNA = true) })
        add("dropNA(columns)" to { it.dropNA("double", "nullableFloat") })
        add("dropNA(columns, whereAllNA)" to { it.dropNA("double", "nullableDouble", whereAllNA = true) })
        add("dropNaNs()" to { it.dropNaNs() })
        add("dropNaNs(whereAllNaN)" to { it.dropNaNs(whereAllNaN = true) })
        add("dropNaNs(columns)" to { it.dropNaNs("nullableDouble", "nullableFloat") })
        for (column in columns.map { it.first }) {
            add("$column.dropNulls()" to { it[column].dropNulls() })
            add("$column.dropNA()" to { it[column].dropNA() })
            add("$column.dropNaNs()" to { it[column].dropNaNs() })
        }
        for (column in listOf("char", "nullableBoolean")) {
            add("max($column)" to { it[column].cast<Comparable<Any>?>().maxOrNull() })
            add("min($column)" to { it[column].cast<Comparable<Any>?>().minOrNull() })
        }
        add("map" to { it["int"].map { value -> (value as Int) / 2 } })
        add("map to nullable" to { it["nullableDouble"].map { value -> (value as Double?)?.toFloat() } })
        add(
            "mapIndexed" to
                { it["char"].mapIndexed<Any?, Any?> { index, value -> if (index % 3 == 0) value else index } },
        )
        add("convertToDouble" to { it["nullableInt"].convertToDouble() })
        add("convertToInt" to { it["plainDouble"].convertToInt() })
        add("convertTo<String>" to { it["byte"].convertTo<String>() })
        add("convert.toLong" to { it.convert("int", "short").toLong() })
        add("concat" to { listOf(it, it[0..<100], it).concat() })
        // rows without nulls in "nullableInt"
        add("concat without nulls" to { listOf(it[1..<7], it[8..<14]).concat() })
        add("concat with missing columns" to { listOf(it, it.remove("int", "nullableDouble"), it).concat() })
        add("concat of different types" to { it["int"].concat(it["nullableInt"].cast(), it["int"]) })
        add("corr" to { it.corr("int", "long", "plainDouble", "short").withItself() })
        add("toDoubleArray" to { it["int"].cast<Number>().toDoubleArray().toList() })
        add("toDoubleArray of Doubles" to { it["double"].cast<Number>().toDoubleArray().toList() })
        add("toFloatArray" to { it["plainDouble"].cast<Number>().toFloatArray().toList() })
        add("toIntArray" to { it["int"].cast<Number>().toIntArray().toList() })
        add("toLongArray" to { it["long"].cast<Number>().toLongArray().toList() })
        add("toShortArray" to { it["short"].cast<Number>().toShortArray().toList() })
        add("toByteArray" to { it["byte"].cast<Number>().toByteArray().toList() })
        for (skipNaN in listOf(true, false)) {
            for (column in listOf("int", "nullableInt", "long", "double", "nullableDouble", "nullableFloat")) {
                add("maxBy($column, skipNaN=$skipNaN)" to { it.maxByOrNull(column, skipNaN)?.index() })
                add("minBy($column, skipNaN=$skipNaN)" to { it.minByOrNull(column, skipNaN)?.index() })
            }
            for (column in listOf("char", "nullableBoolean")) {
                add("maxBy($column, skipNaN=$skipNaN)" to { it.maxByOrNull(column, skipNaN)?.index() })
                add("minBy($column, skipNaN=$skipNaN)" to { it.minByOrNull(column, skipNaN)?.index() })
            }
            add(
                "groupBy.maxBy(skipNaN=$skipNaN)" to
                    { it.groupBy("string").maxBy("nullableDouble", skipNaN).values() },
            )
            for (columns in listOf(listOf("int", "nullableInt"), listOf("double", "nullableDouble", "long"))) {
                add("std($columns, skipNaN=$skipNaN)" to { it.std(*columns.toTypedArray(), skipNaN = skipNaN) })
                add("median($columns, skipNaN=$skipNaN)" to { it.median(*columns.toTypedArray(), skipNaN = skipNaN) })
                add(
                    "percentile($columns, skipNaN=$skipNaN)" to
                        { it.percentile(30.0, *columns.toTypedArray(), skipNaN = skipNaN) },
                )
            }
        }
    }

    @Test
    fun `operations give the same results for primitive storage as for reference storage`() {
        primitive["int"].values().shouldBeInstanceOf<IntColumnStorage>()
        primitive["nullableDouble"].values().shouldBeInstanceOf<DoubleColumnStorage>()
        boxed["int"].values().shouldBeInstanceOf<ObjectColumnStorage<*>>()
        (boxed["group"] as ColumnGroup<*>)["nullableInt"].values().shouldBeInstanceOf<ObjectColumnStorage<*>>()

        for ((name, operation) in operations) {
            val expected = runCatching { operation(boxed) }
            val actual = runCatching { operation(primitive) }
            withClue("$name: expected $expected but was $actual") {
                // like the median of Ints and Doubles, which fails either way
                actual.exceptionOrNull()?.javaClass shouldBe expected.exceptionOrNull()?.javaClass
                // boxed `equals`: NaN equals NaN, -0.0 doesn't equal 0.0
                (actual.getOrNull() == expected.getOrNull()) shouldBe true
            }
        }
    }

    /** How `map` and `convert` used to create a column: from a list of the new values. */
    private fun oldColumn(
        name: String,
        values: List<Any?>,
        type: KType,
        infer: Infer = Infer.None,
    ): DataColumn<*> = DataColumn.createByType(name, values, type, infer)

    @Test
    fun `map and convert collect the values straight into primitive storage`() {
        val ints = primitive["int"].cast<Int>()
        val nullableInts = primitive["nullableInt"].cast<Int?>()
        val plainDoubles = primitive["plainDouble"].cast<Double>()
        val anys = DataColumn.createValueColumn("any", ints.toList(), typeOf<Any>())

        // the new column, the column created like before, and the class of the storage of the new column
        val cases: List<Triple<DataColumn<*>, DataColumn<*>, KClass<*>>> = listOf(
            Triple(
                ints.map { it / 2 },
                oldColumn("int", ints.toList().map { it / 2 }, typeOf<Int>(), Infer.Nulls),
                IntColumnStorage::class,
            ),
            Triple(
                nullableInts.map { it?.toLong() },
                oldColumn("nullableInt", nullableInts.toList().map { it?.toLong() }, typeOf<Long?>(), Infer.Nulls),
                LongColumnStorage::class,
            ),
            // the type of the column isn't a primitive, but all values are Doubles
            Triple(
                ints.map<Int, Number> { it.toDouble() },
                oldColumn("int", ints.toList().map { it.toDouble() }, typeOf<Number>(), Infer.Nulls),
                DoubleColumnStorage::class,
            ),
            Triple(
                ints.map<Int, Any>(Infer.Type) { if (it > 0) it else it.toString() },
                oldColumn("int", ints.toList().map { if (it > 0) it else it.toString() }, typeOf<Any>(), Infer.Type),
                ObjectColumnStorage::class,
            ),
            Triple(
                ints.map(typeOf<Double?>()) { if (it > 0) it.toDouble() else null },
                oldColumn(
                    "int",
                    ints.toList().map {
                        if (it >
                            0
                        ) {
                            it.toDouble()
                        } else {
                            null
                        }
                    },
                    typeOf<Double?>(),
                    Infer.Nulls,
                ),
                DoubleColumnStorage::class,
            ),
            Triple(
                ints.mapIndexed { index, value -> index % 2 == 0 || value > 0 },
                oldColumn(
                    "int",
                    ints.toList().mapIndexed {
                        index,
                        value,
                        ->
                        index % 2 == 0 || value > 0
                    },
                    typeOf<Boolean>(),
                ),
                BooleanColumnStorage::class,
            ),
            Triple(
                ints.convertToDouble(),
                oldColumn("int", ints.toList().map { it.toDouble() }, typeOf<Double>()),
                DoubleColumnStorage::class,
            ),
            Triple(
                nullableInts.convertTo<Long?>(),
                oldColumn("nullableInt", nullableInts.toList().map { it?.toLong() }, typeOf<Long?>()),
                LongColumnStorage::class,
            ),
            Triple(
                plainDoubles.convertToInt(),
                oldColumn("plainDouble", plainDoubles.toList().map { it.roundToInt() }, typeOf<Int>()),
                IntColumnStorage::class,
            ),
            // a converter for each value
            Triple(
                anys.convertToDouble(),
                oldColumn("any", ints.toList().map { it.toDouble() }, typeOf<Double>()),
                DoubleColumnStorage::class,
            ),
        )
        for ((actual, expected, storageClass) in cases) {
            withClue("${expected.type()}: $expected") {
                actual shouldBe expected
                actual.values()::class shouldBe storageClass
            }
        }
    }
}
