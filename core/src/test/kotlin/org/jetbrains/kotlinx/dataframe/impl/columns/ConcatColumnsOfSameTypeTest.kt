package org.jetbrains.kotlinx.dataframe.impl.columns

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.datetime.LocalDate
import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.AnyRow
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.concat
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.columns.ColumnKind
import org.jetbrains.kotlinx.dataframe.columns.TypeSuggestion
import org.jetbrains.kotlinx.dataframe.hasNulls
import org.jetbrains.kotlinx.dataframe.impl.nothingType
import org.jetbrains.kotlinx.dataframe.kind
import org.junit.Test
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

/**
 * `concat` copies columns of the same type straight into new storage: check that it gives the same column as the
 * general case, which collects the values in a list and creates a column of that type, inferring its nullability.
 */
class ConcatColumnsOfSameTypeTest {

    private val otherNaN = Double.fromBits(0x7ff8000000000001)

    /** Values, split into the columns to concatenate, and their type. */
    private val cases: List<Pair<List<List<Any?>>, KType>> = listOf(
        listOf(listOf(1, 2), listOf(3), emptyList()) to typeOf<Int>(),
        listOf(listOf(1, null), listOf(3)) to typeOf<Int?>(),
        // nullable type, but no nulls
        listOf(listOf(1, 2), listOf(3)) to typeOf<Int?>(),
        listOf(listOf(null, null), listOf(null)) to typeOf<Int?>(),
        listOf(listOf(Double.NaN, -0.0), listOf(otherNaN, null, 0.0)) to typeOf<Double?>(),
        listOf(listOf(1.5f, Float.NaN), listOf(-0f)) to typeOf<Float>(),
        listOf(listOf(1L shl 40), listOf(Long.MIN_VALUE, null)) to typeOf<Long?>(),
        listOf(listOf<Short>(1, 2), listOf<Short>(3)) to typeOf<Short>(),
        listOf(listOf<Byte?>(1, null), listOf<Byte>(3)) to typeOf<Byte?>(),
        listOf(listOf('a', 'b'), listOf(null, 'c')) to typeOf<Char?>(),
        listOf(listOf(true, false), listOf(true)) to typeOf<Boolean>(),
        listOf(listOf("a", null), listOf("b", "a")) to typeOf<String?>(),
        listOf(listOf("a", "b"), listOf("c")) to typeOf<String?>(),
        listOf(listOf(1, "a"), listOf(2.0, 'c')) to typeOf<Any>(),
        // not a primitive type, but all values are Ints
        listOf(listOf(1, 2), listOf(null, 3)) to typeOf<Any?>(),
        listOf(listOf(1, 2), listOf(3.0)) to typeOf<Number>(),
        listOf(listOf(LocalDate(2026, 1, 1), null), listOf(LocalDate(2026, 12, 18))) to typeOf<LocalDate?>(),
        listOf(listOf(null), listOf(null, null)) to typeOf<Nothing?>(),
        listOf(emptyList<Any?>(), emptyList()) to nothingType,
    )

    /** How `concat` creates the column in general. */
    private fun generalConcat(columns: List<DataColumn<Any?>>, type: KType): DataColumn<Any?> =
        createColumnGuessingType(
            name = columns.first().name(),
            values = columns.flatMap { it.toList() },
            suggestedType = TypeSuggestion.Use(type.withNullability(columns.any { it.hasNulls })),
            defaultValue = columns.firstNotNullOfOrNull { it.defaultValue() },
        )

    @Test
    fun `concat gives the same column as the general case`() {
        for ((parts, type) in cases) {
            // in the storage for the type, and all in object storage
            for (storageType in listOf(type, typeOf<Any?>())) {
                // `storageType` only names the storage in the clue
                withClue("$parts of $type in storage for $storageType") {
                    val columns = parts.mapIndexed { index, values ->
                        DataColumn.createValueColumn(
                            name = "column",
                            values = if (storageType == type) {
                                values.toColumnStorage(type)
                            } else {
                                values.toObjectStorageForPrimitiveTypes()
                            },
                            type = type,
                            defaultValue = if (index == 1) values.firstOrNull() else null,
                        )
                    }
                    val expected = generalConcat(columns, type)
                    val actual = columns.concat()
                    actual.type() shouldBe expected.type()
                    actual.toList().map { it.exactly() } shouldBe expected.toList().map { it.exactly() }
                    actual.defaultValue().exactly() shouldBe expected.defaultValue().exactly()
                    actual.shouldBeInstanceOf<ValueColumnImpl<*>>()

                    // the same when concatenating dataframes
                    dataFrameOf(columns.take(1)).concat(columns.drop(1).map { dataFrameOf(it) })["column"] shouldBe
                        actual
                }
            }
        }
    }

    @Test
    fun `primitive values are copied into primitive storage`() {
        val columns = listOf(listOf(1, null), listOf(2, 3)).map {
            DataColumn.createValueColumn("int", it, typeOf<Int?>())
        }
        columns.concat().values().shouldBeInstanceOf<IntColumnStorage>()
    }

    @Test
    fun `list columns are concatenated as in general`() {
        val columns = listOf(listOf(listOf(1), null), listOf(listOf(2, 3))).map {
            DataColumn.createValueColumn("list", it, typeOf<List<Int>?>())
        }
        // the general case replaces nulls with empty lists
        columns.concat() shouldBe DataColumn.createValueColumn("list", listOf(listOf(1), emptyList(), listOf(2, 3)))
    }

    @Test
    fun `value columns of dataframes and rows become frame columns and column groups as in general`() {
        val df = dataFrameOf("a")(1, 2)
        val frames = List(2) { DataColumn.createValueColumn("frame", listOf(df, null), typeOf<AnyFrame?>()) }
        frames.concat().kind() shouldBe ColumnKind.Frame
        val rows = List(2) { DataColumn.createValueColumn("row", listOf(df[0], df[1]), typeOf<AnyRow>()) }
        rows.concat().kind() shouldBe ColumnKind.Group
    }

    /** The bits of a floating-point value, as kotest compares `NaN` to `NaN` as different. */
    private fun Any?.exactly(): Any? =
        when (this) {
            is Double -> toRawBits()
            is Float -> toRawBits()
            else -> this
        }
}
