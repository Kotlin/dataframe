package org.jetbrains.kotlinx.dataframe.impl.columns

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.add
import org.jetbrains.kotlinx.dataframe.api.concat
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.groupBy
import org.jetbrains.kotlinx.dataframe.api.named
import org.jetbrains.kotlinx.dataframe.api.toColumn
import org.jetbrains.kotlinx.dataframe.columns.ValueColumn
import org.junit.Test
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

/**
 * A column of a primitive type, like `Int` or `Int?`, has the primitive storage of that type, like
 * [IntColumnStorage], however it was created, as long as its values are of that type:
 * so code that reads the values unboxed, like generated accessors, takes the unboxed path whenever it can.
 */
class PrimitiveTypesHavePrimitiveStorageTest {

    private class Case(val type: KType, val values: List<Any>, val storageClass: KClass<*>)

    private val cases = listOf(
        Case(typeOf<Int>(), listOf(1, 2), IntColumnStorage::class),
        Case(typeOf<Long>(), listOf(1L, 2L), LongColumnStorage::class),
        Case(typeOf<Double>(), listOf(1.0, 2.0), DoubleColumnStorage::class),
        Case(typeOf<Float>(), listOf(1f, 2f), FloatColumnStorage::class),
        Case(typeOf<Short>(), listOf<Short>(1, 2), ShortColumnStorage::class),
        Case(typeOf<Byte>(), listOf<Byte>(1, 2), ByteColumnStorage::class),
        Case(typeOf<Char>(), listOf('a', 'b'), CharColumnStorage::class),
        Case(typeOf<Boolean>(), listOf(true, false), BooleanColumnStorage::class),
    )

    private fun column(values: List<Any?>, type: KType): DataColumn<Any?> =
        DataColumn.createValueColumn("column", values, type)

    /** Each way to create a column, from the values and the (nullable or not) type of the column. */
    private val waysToCreate: Map<String, (values: List<Any?>, type: KType) -> DataColumn<Any?>> = mapOf(
        "from a list" to { values, type -> column(values, type) },
        "from a builder" to { values, type ->
            val builder = ColumnStorageBuilder<Any?>()
            values.forEach(builder::add)
            DataColumn.createValueColumn("column", builder.build(), type)
        },
        "by changing the type of a column of Any" to { values, type ->
            (column(values, typeOf<Any?>()) as ValueColumn<Any?>).changeType(type)
        },
        "from the values of a column of Any" to { values, type ->
            DataColumn.createValueColumn("column", column(values, typeOf<Any?>()).values() as List<Any?>, type)
        },
        "as a lazy column of a group" to { values, type ->
            val df = dataFrameOf(column(values, type) named "column", List(values.size) { 0 }.toColumn("key"))
            df.groupBy("key").groups[0]["column"].also {
                (it as DataColumnImpl<*>).hasValues shouldBe false
            }
        },
    )

    @Test
    fun `columns of primitive types have primitive storage`() {
        for (case in cases) {
            val nullable = case.type.withNullability(true)
            val valuesAndTypes = listOf(
                case.values to case.type,
                case.values to nullable,
                listOf(null, case.values[0]) to nullable,
                listOf(case.values[0], null) to nullable,
                // nothing to tell the type from but the type of the column
                listOf(null, null) to nullable,
                emptyList<Any?>() to case.type,
                emptyList<Any?>() to nullable,
            )
            for ((name, create) in waysToCreate) {
                for ((values, type) in valuesAndTypes) {
                    // a group has at least one row
                    if (name.contains("group") && values.isEmpty()) continue
                    withClue("$values of $type, created $name") {
                        val column = create(values, type)
                        // a group gets the nullability of its own values
                        column.type() shouldBe
                            if (name.contains("group")) type.withNullability(values.contains(null)) else type
                        column.values()::class shouldBe case.storageClass
                        column.values() shouldBe values
                        (column.values() as ColumnStorage<*>).hasNulls() shouldBe values.contains(null)
                    }
                }
            }
        }
    }

    @Test
    fun `a column of only nulls computed by add has primitive storage`() {
        val df = dataFrameOf("a")(1, 2)
        df.add("b") { null as Int? }["b"].values().shouldBeInstanceOf<IntColumnStorage>()
        df.add("b") { null as Double? }["b"].values().shouldBeInstanceOf<DoubleColumnStorage>()
    }

    @Test
    fun `concatenating columns of only nulls keeps primitive storage`() {
        val nulls = column(listOf(null, null), typeOf<Int?>())
        listOf(nulls, nulls).concat().values().shouldBeInstanceOf<IntColumnStorage>()
    }

    @Test
    fun `storage of values of another type is kept`() {
        // a column of a primitive type can still hold other values outside debug mode (#713), and storage that
        // doesn't fit the type is used as is, like for columns of non-primitive types
        val longs = listOf(1L, 2L).toColumnStorage(typeOf<Long>())
        longs.toColumnStorage(typeOf<Int>()) shouldBeSameInstanceAs longs

        val mixed = listOf<Any>(1, "a").toColumnStorage(typeOf<Any>())
        mixed.toColumnStorage(typeOf<Int>()) shouldBeSameInstanceAs mixed

        // storage that fits its type is shared, also object storage of primitive values for a non-primitive type
        val strings = listOf("a", "b").toColumnStorage(typeOf<String>())
        strings.toColumnStorage(typeOf<String>()) shouldBeSameInstanceAs strings
        val ints = listOf(1, 2).toColumnStorage(typeOf<Any>())
        ints.shouldBeInstanceOf<ObjectColumnStorage<*>>()
        ints.toColumnStorage(typeOf<Number>()) shouldBeSameInstanceAs ints
    }
}
