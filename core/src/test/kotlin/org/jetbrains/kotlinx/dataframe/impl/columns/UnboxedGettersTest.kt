package org.jetbrains.kotlinx.dataframe.impl.columns

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.jetbrains.kotlinx.dataframe.AnyRow
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.getBoolean
import org.jetbrains.kotlinx.dataframe.api.getByte
import org.jetbrains.kotlinx.dataframe.api.getChar
import org.jetbrains.kotlinx.dataframe.api.getDouble
import org.jetbrains.kotlinx.dataframe.api.getFloat
import org.jetbrains.kotlinx.dataframe.api.getInt
import org.jetbrains.kotlinx.dataframe.api.getLong
import org.jetbrains.kotlinx.dataframe.api.getShort
import org.jetbrains.kotlinx.dataframe.api.named
import org.jetbrains.kotlinx.dataframe.api.pathOf
import org.jetbrains.kotlinx.dataframe.columns.ColumnPath
import org.junit.Test
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

/**
 * The unboxed getters of [ColumnStorage] and [DataRow][org.jetbrains.kotlinx.dataframe.DataRow] give the same value
 * as getting the boxed value and casting it, and throw the same exceptions, whether the values are in primitive
 * storage or (like in a column that was only cast to a primitive type) in object storage.
 */
@Suppress("UNCHECKED_CAST")
class UnboxedGettersTest {

    private class Case(
        val type: KType,
        val values: List<Any>,
        val get: (ColumnStorage<Any?>, Int) -> Any,
        val getFromRow: (AnyRow, ColumnPath) -> Any,
    )

    private val cases = listOf(
        Case(
            type = typeOf<Int>(),
            values = listOf(1, Int.MIN_VALUE, 1000),
            get = { storage, index -> (storage as ColumnStorage<Int?>).getInt(index) },
            getFromRow = { row, path -> row.getInt(path) },
        ),
        Case(
            type = typeOf<Long>(),
            values = listOf(1L, Long.MAX_VALUE, 1000L),
            get = { storage, index -> (storage as ColumnStorage<Long?>).getLong(index) },
            getFromRow = { row, path -> row.getLong(path) },
        ),
        Case(
            type = typeOf<Double>(),
            values = listOf(1.5, -0.0, Double.NaN),
            get = { storage, index -> (storage as ColumnStorage<Double?>).getDouble(index) },
            getFromRow = { row, path -> row.getDouble(path) },
        ),
        Case(
            type = typeOf<Float>(),
            values = listOf(1.5f, -0.0f, Float.NaN),
            get = { storage, index -> (storage as ColumnStorage<Float?>).getFloat(index) },
            getFromRow = { row, path -> row.getFloat(path) },
        ),
        Case(
            type = typeOf<Short>(),
            values = listOf<Short>(1, Short.MIN_VALUE, 1000),
            get = { storage, index -> (storage as ColumnStorage<Short?>).getShort(index) },
            getFromRow = { row, path -> row.getShort(path) },
        ),
        Case(
            type = typeOf<Byte>(),
            values = listOf<Byte>(1, Byte.MIN_VALUE, 100),
            get = { storage, index -> (storage as ColumnStorage<Byte?>).getByte(index) },
            getFromRow = { row, path -> row.getByte(path) },
        ),
        Case(
            type = typeOf<Char>(),
            values = listOf('a', '　', Char.MIN_VALUE),
            get = { storage, index -> (storage as ColumnStorage<Char?>).getChar(index) },
            getFromRow = { row, path -> row.getChar(path) },
        ),
        Case(
            type = typeOf<Boolean>(),
            values = listOf(true, false, true),
            get = { storage, index -> (storage as ColumnStorage<Boolean?>).getBoolean(index) },
            getFromRow = { row, path -> row.getBoolean(path) },
        ),
    )

    /** The value, by its bits if it's floating point, as kotest compares `NaN` to `NaN` as different. */
    private fun Any?.exactly(): Any? =
        when (this) {
            is Double -> toRawBits()
            is Float -> toRawBits()
            else -> this
        }

    @Test
    fun `storage getters give the boxed value, in primitive and in object storage`() {
        for (case in cases) {
            val values = case.values + null
            val storages = listOf(
                values.toColumnStorage(case.type.withNullability(true)),
                case.values.toColumnStorage(case.type),
                values.toColumnStorage(typeOf<Any?>()),
            )
            storages[0].shouldBeInstanceOf<PrimitiveColumnStorage<*>>()
            storages[1].shouldBeInstanceOf<PrimitiveColumnStorage<*>>()
            storages[2].shouldBeInstanceOf<ObjectColumnStorage<*>>()

            for (storage in storages) {
                withClue("${case.type} in ${storage::class.simpleName}") {
                    for (index in case.values.indices) {
                        case.get(storage, index).exactly() shouldBe case.values[index].exactly()
                    }
                    if (storage.size > case.values.size) {
                        shouldThrow<NullPointerException> { case.get(storage, case.values.size) }
                    }
                    shouldThrow<IndexOutOfBoundsException> { case.get(storage, storage.size) }
                }
            }

            // values of another type, which a column of a primitive type can hold outside debug mode (#713)
            val other = listOf<Any?>(case.values[0], "a").toColumnStorage(case.type)
            other.shouldBeInstanceOf<ObjectColumnStorage<*>>()
            case.get(other, 0).exactly() shouldBe case.values[0].exactly()
            shouldThrow<ClassCastException> { case.get(other, 1) }
        }
    }

    @Test
    fun `primitive storage throws for null values instead of giving the placeholder`() {
        val storage = listOf(null, 2).toColumnStorage(typeOf<Int?>()) as IntColumnStorage
        shouldThrow<NullPointerException> { storage.getInt(0) }.message shouldBe "The value at index 0 is null"
        storage.getIntOrPlaceholder(0) shouldBe 0
        storage.getInt(1) shouldBe 2
    }

    @Test
    fun `row getters give the boxed value of top-level and nested columns`() {
        for (case in cases) {
            val values = case.values + null
            val primitive = DataColumn.createValueColumn("value", values, case.type.withNullability(true))
            // a column of Any, like one that was only cast to the primitive type
            val boxed = DataColumn.createValueColumn("boxed", values, typeOf<Any?>())
            val df = dataFrameOf(
                primitive,
                boxed,
                DataColumn.createColumnGroup("group", dataFrameOf(primitive named "value")),
            )
            df["value"].values().shouldBeInstanceOf<PrimitiveColumnStorage<*>>()
            df["boxed"].values().shouldBeInstanceOf<ObjectColumnStorage<*>>()

            withClue(case.type) {
                for (path in listOf(pathOf("value"), pathOf("boxed"), pathOf("group", "value"))) {
                    for (index in case.values.indices) {
                        case.getFromRow(df[index], path).exactly() shouldBe case.values[index].exactly()
                    }
                    shouldThrow<NullPointerException> { case.getFromRow(df[case.values.size], path) }
                }
                // the value of a column group is a row
                shouldThrow<ClassCastException> { case.getFromRow(df[0], pathOf("group")) }
                shouldThrow<IllegalArgumentException> { case.getFromRow(df[0], pathOf("missing")) }
                shouldThrow<IllegalArgumentException> { case.getFromRow(df[0], pathOf("group", "missing")) }
            }
        }
    }
}
