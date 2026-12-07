package org.jetbrains.kotlinx.dataframe.io

import io.kotest.matchers.shouldBe
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.apache.arrow.vector.TimeMilliVector
import org.apache.arrow.vector.TimeStampMilliVector
import org.apache.arrow.vector.complex.ListVector
import org.apache.arrow.vector.types.TimeUnit
import org.apache.arrow.vector.types.pojo.ArrowType
import org.apache.arrow.vector.types.pojo.Field
import org.apache.arrow.vector.types.pojo.FieldType
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.junit.Test

/**
 * Reading list columns of times and timestamps: the elements of every row but the first are read from the middle of
 * the list's data vector, so their `null` values must be looked up at their own index in that vector.
 */
class ArrowListOfTimesTest {

    private fun listField(name: String, elementType: ArrowType) =
        Field(
            name,
            FieldType.nullable(ArrowType.List()),
            listOf(Field("element", FieldType.nullable(elementType), null)),
        )

    /** Two rows of two elements: `[null, 1s]` and `[2s, null]`. */
    private fun ListVector.fill(setValue: (index: Int, millis: Int) -> Unit, setNull: (index: Int) -> Unit) {
        allocateNew()
        // flat elements: 0=null 1=1s 2=2s 3=null
        setNull(0)
        setValue(1, 1_000)
        setValue(2, 2_000)
        setNull(3)
        dataVector.valueCount = 4
        startNewValue(0)
        endValue(0, 2)
        startNewValue(1)
        endValue(1, 2)
    }

    @Test
    fun `nulls inside lists of times are read at their own position`() {
        val bytes = arrowBytes(listField("times", ArrowType.Time(TimeUnit.MILLISECOND, 32))) { root ->
            val list = root.getVector("times") as ListVector
            val times = list.dataVector as TimeMilliVector
            list.fill({ index, millis -> times.setSafe(index, millis) }, { times.setNull(it) })
            root.rowCount = 2
        }

        val column = DataFrame.readArrowIPC(bytes)["times"]

        column[0] shouldBe listOf(null, LocalTime(0, 0, 1))
        column[1] shouldBe listOf(LocalTime(0, 0, 2), null)
    }

    @Test
    fun `nulls inside lists of timestamps are read at their own position`() {
        val bytes = arrowBytes(listField("timestamps", ArrowType.Timestamp(TimeUnit.MILLISECOND, null))) { root ->
            val list = root.getVector("timestamps") as ListVector
            val timestamps = list.dataVector as TimeStampMilliVector
            list.fill({ index, millis -> timestamps.setSafe(index, millis.toLong()) }, { timestamps.setNull(it) })
            root.rowCount = 2
        }

        val column = DataFrame.readArrowIPC(bytes)["timestamps"]

        column[0] shouldBe listOf(null, LocalDateTime(1970, 1, 1, 0, 0, 1))
        column[1] shouldBe listOf(LocalDateTime(1970, 1, 1, 0, 0, 2), null)
    }
}
