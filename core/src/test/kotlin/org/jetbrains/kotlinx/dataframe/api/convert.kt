package org.jetbrains.kotlinx.dataframe.api

import io.kotest.assertions.asClue
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.FormatStringsInDatetimeFormats
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toJavaLocalTime
import org.jetbrains.kotlinx.dataframe.ColumnsContainer
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.annotations.DataSchema
import org.jetbrains.kotlinx.dataframe.exceptions.CellConversionException
import org.jetbrains.kotlinx.dataframe.exceptions.ColumnTypeMismatchesColumnValuesException
import org.jetbrains.kotlinx.dataframe.exceptions.TypeConversionException
import org.jetbrains.kotlinx.dataframe.exceptions.TypeConverterNotFoundException
import org.jetbrains.kotlinx.dataframe.hasNulls
import org.jetbrains.kotlinx.dataframe.impl.api.toBigDecimal
import org.jetbrains.kotlinx.dataframe.impl.api.toBigInteger
import org.jetbrains.kotlinx.dataframe.withDefaultTimeZone
import org.junit.Test
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.random.Random
import kotlin.reflect.full.starProjectedType
import kotlin.reflect.typeOf
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration
import kotlin.time.toKotlinDuration
import java.time.Duration as JavaDuration
import java.time.Instant as JavaInstant
import java.time.LocalDate as JavaLocalDate
import java.time.LocalDateTime as JavaLocalDateTime
import java.time.LocalTime as JavaLocalTime
import kotlin.time.Instant as StdlibInstant

@OptIn(FormatStringsInDatetimeFormats::class)
class ConvertTests {

    @Test
    fun `convert with can use converted value from preceding row`() {
        val value by columnOf(1, 2, 3, 4)

        val converted = value.toDataFrame().convert { value }.with {
            (prev()?.newValue<Long>() ?: 0L) + it
        }

        converted["value"].values() shouldBe listOf(1L, 3L, 6L, 10L)
    }

    @Test
    fun `convert LocalTime Kotlin to Java and back`() {
        val time by columnOf(LocalTime(11, 22, 33))
        val converted = time.toDataFrame().convert { time }.to<JavaLocalTime>()
        converted[time][0] shouldBe JavaLocalTime.of(11, 22, 33)

        val convertedBack = converted.convert(time).to<LocalTime>()
        convertedBack[time][0] shouldBe time[0]
    }

    @Test
    fun `convert nullable strings to time`() {
        val time by columnOf("11?22?33", null)
        val converted = time.toDataFrame().convert { time }.toLocalTime("HH?mm?ss").get { "time"<String?>() }
        converted.hasNulls shouldBe true
        converted[0] shouldBe LocalTime(11, 22, 33)
    }

    @Test
    fun `nullability persistence after conversion`() {
        val col by columnOf("1", null)
        col.convertToInt().forEach {
        }
    }

    @DataSchema
    data class Schema(val time: Instant)

    @Test
    fun `Instant to LocalDateTime`() {
        val df = listOf(Schema(Clock.System.now())).toDataFrame()
        df.convert { time }.toLocalDateTime()
    }

    enum class EnumClass { A, B }

    @Test
    fun `convert string to enum`() {
        columnOf("A", "B").convertTo<EnumClass>() shouldBe columnOf(EnumClass.A, EnumClass.B)

        dataFrameOf(columnOf("A", "B") named "colA")
            .convert("colA").to<EnumClass>()
            .getColumn("colA") shouldBe columnOf(EnumClass.A, EnumClass.B).named("colA")
    }

    @Test
    fun `convert char to enum`() {
        // Char -> String -> Enum
        columnOf('A', 'B').convertTo<EnumClass>() shouldBe columnOf(EnumClass.A, EnumClass.B)

        dataFrameOf(columnOf('A', 'B') named "colA")
            .convert("colA").to<EnumClass>()
            .getColumn("colA") shouldBe columnOf(EnumClass.A, EnumClass.B).named("colA")
    }

    @JvmInline
    value class IntClass(val v: Int)

    @JvmInline
    value class StringClass(val s: String?)

    @JvmInline
    value class PrivateInt(private val v: Int)

    @Test
    fun `convert string to value class`() {
        columnOf("1").convertTo<IntClass>() shouldBe columnOf(IntClass(1))
    }

    @Test
    fun `convert double to value class`() {
        columnOf(1.0).convertTo<IntClass>() shouldBe columnOf(IntClass(1))
    }

    @Test
    fun `convert from value class `() {
        columnOf(IntClass(1)).convertTo<Double>() shouldBe columnOf(1.0)
        columnOf(StringClass("1"), StringClass(null)).convertTo<Double?>() shouldBe columnOf(1.0, null)
    }

    @Test
    fun `convert to value class exceptions`() {
        shouldThrow<TypeConversionException> {
            columnOf("a").convertTo<IntClass>()
        }

        shouldThrow<CellConversionException> {
            columnOf("1", "10", "a").convertTo<IntClass>()
        }.row shouldBe 2

        shouldThrow<CellConversionException> {
            columnOf("1", "x", "2.5").convertToDouble()
        }.row shouldBe 1

        shouldThrow<TypeConverterNotFoundException> {
            columnOf(EnumClass.A).convertTo<IntClass>()
        }
    }

    @Test
    fun `convert from value class exceptions`() {
        shouldThrow<TypeConversionException> {
            columnOf(StringClass("a")).convertTo<Int>()
        }.from shouldBe typeOf<String>()

        shouldThrow<TypeConverterNotFoundException> {
            columnOf(IntClass(1)).convertTo<EnumClass>()
        }

        shouldThrow<TypeConversionException> {
            columnOf(StringClass(null)).convertTo<Double>()
        }

        shouldThrow<TypeConversionException> {
            columnOf(PrivateInt(1)).convertTo<Double>()
        }
    }

    @Test
    fun `convert null strings`() {
        val col = columnOf("none")

        shouldThrow<TypeConversionException> {
            col.convertTo<Int>()
        }

        shouldThrow<TypeConversionException> {
            col.convertTo<Int?>()
        }

        DataFrame.parser.addNullString("none")

        shouldThrow<TypeConversionException> {
            col.convertTo<Int>()
        }

        col.convertTo<Int?>() shouldBe DataColumn.createValueColumn("", listOf(null), typeOf<Int?>())

        DataFrame.parser.resetToDefault()
    }

    @Test
    fun `convert to not nullable`() {
        val col = columnOf(1.0, null)

        col.convertToInt() shouldBe columnOf(1, null)

        shouldThrow<TypeConversionException> {
            col.cast<Double>().convertToInt()
        }

        col.convertTo<Int?>() shouldBe columnOf(1, null)
    }

    @Test
    fun `convert to nullable without nulls`() {
        val col = columnOf(1.0, 2.0)

        col.convertTo<Int?>().hasNulls() shouldBe false
    }

    @Test
    fun `convert instant`() {
        println(Clock.System.now().toEpochMilliseconds())
        val kotlinxInstants = columnOf(Instant.fromEpochMilliseconds(1657283006955))
        shouldNotThrow<TypeConverterNotFoundException> {
            val javaInstant = kotlinxInstants.convertTo<java.time.Instant>()
            javaInstant.convertTo<Instant>() shouldBe kotlinxInstants
        }
    }

    @Test
    fun `convert duration to string`() {
        val col = columnOf(1.hours)
        val res = col.convertTo<String>()
        res.print()
    }

    @Test
    fun `convert Int and Char by code`() {
        val col = columnOf(65, 66)
        col.convertTo<Char>() shouldBe columnOf('A', 'B')
        col.convertTo<Char>().convertTo<Int>() shouldBe col

        // this means
        columnOf('1', '2').convertToInt() shouldNotBe columnOf(1, 2)
        columnOf('1', '2').convertToInt() shouldBe columnOf(49, 50)

        // but
        columnOf('1', '2').convertToString().convertToInt() shouldBe columnOf(1, 2)
        // or
        columnOf('1', '2').parse() shouldBe columnOf(1, 2)
    }

    @Test
    fun `convert all number types to each other`() {
        val numberTypes: List<Number> = listOf(
            Random.nextInt().toByte(),
            Random.nextInt().toShort(),
            Random.nextInt(),
            Random.nextLong(),
            Random.nextFloat(),
            Random.nextDouble(),
            BigInteger.valueOf(Random.nextLong()),
            BigDecimal.valueOf(Random.nextDouble()),
        )
        for (a in numberTypes) {
            val aCol = columnOf(a)
            for (b in numberTypes) {
                val bCol = aCol.convertTo(b::class.starProjectedType)
                when (a) {
                    is Byte ->
                        when (b) {
                            is Byte -> bCol.first() shouldBe a.toByte()
                            is Short -> bCol.first() shouldBe a.toShort()
                            is Int -> bCol.first() shouldBe a.toInt()
                            is Long -> bCol.first() shouldBe a.toLong()
                            is Float -> bCol.first() shouldBe a.toFloat()
                            is Double -> bCol.first() shouldBe a.toDouble()
                            is BigInteger -> bCol.first() shouldBe a.toBigInteger()
                            is BigDecimal -> bCol.first() shouldBe a.toBigDecimal()
                        }

                    is Short ->
                        when (b) {
                            is Byte -> bCol.first() shouldBe a.toByte()
                            is Short -> bCol.first() shouldBe a.toShort()
                            is Int -> bCol.first() shouldBe a.toInt()
                            is Long -> bCol.first() shouldBe a.toLong()
                            is Float -> bCol.first() shouldBe a.toFloat()
                            is Double -> bCol.first() shouldBe a.toDouble()
                            is BigInteger -> bCol.first() shouldBe a.toBigInteger()
                            is BigDecimal -> bCol.first() shouldBe a.toBigDecimal()
                        }

                    is Int ->
                        when (b) {
                            is Byte -> bCol.first() shouldBe a.toByte()
                            is Short -> bCol.first() shouldBe a.toShort()
                            is Int -> bCol.first() shouldBe a.toInt()
                            is Long -> bCol.first() shouldBe a.toLong()
                            is Float -> bCol.first() shouldBe a.toFloat()
                            is Double -> bCol.first() shouldBe a.toDouble()
                            is BigInteger -> bCol.first() shouldBe a.toBigInteger()
                            is BigDecimal -> bCol.first() shouldBe a.toBigDecimal()
                        }

                    is Long ->
                        when (b) {
                            is Byte -> bCol.first() shouldBe a.toByte()
                            is Short -> bCol.first() shouldBe a.toShort()
                            is Int -> bCol.first() shouldBe a.toInt()
                            is Long -> bCol.first() shouldBe a.toLong()
                            is Float -> bCol.first() shouldBe a.toFloat()
                            is Double -> bCol.first() shouldBe a.toDouble()
                            is BigInteger -> bCol.first() shouldBe a.toBigInteger()
                            is BigDecimal -> bCol.first() shouldBe a.toBigDecimal()
                        }

                    is Float ->
                        when (b) {
                            is Byte -> bCol.first() shouldBe a.roundToInt().toByte()
                            is Short -> bCol.first() shouldBe a.roundToInt().toShort()
                            is Int -> bCol.first() shouldBe a.roundToInt()
                            is Long -> bCol.first() shouldBe a.roundToLong()
                            is Float -> bCol.first() shouldBe a.toFloat()
                            is Double -> bCol.first() shouldBe a.toDouble()
                            is BigInteger -> bCol.first() shouldBe a.toBigInteger()
                            is BigDecimal -> bCol.first() shouldBe a.toBigDecimal()
                        }

                    is Double ->
                        when (b) {
                            is Byte -> bCol.first() shouldBe a.roundToInt().toByte()
                            is Short -> bCol.first() shouldBe a.roundToInt().toShort()
                            is Int -> bCol.first() shouldBe a.roundToInt()
                            is Long -> bCol.first() shouldBe a.roundToLong()
                            is Float -> bCol.first() shouldBe a.toFloat()
                            is Double -> bCol.first() shouldBe a.toDouble()
                            is BigInteger -> bCol.first() shouldBe a.toBigInteger()
                            is BigDecimal -> bCol.first() shouldBe a.toBigDecimal()
                        }

                    is BigInteger ->
                        when (b) {
                            is Byte -> bCol.first() shouldBe a.toByte()
                            is Short -> bCol.first() shouldBe a.toShort()
                            is Int -> bCol.first() shouldBe a.toInt()
                            is Long -> bCol.first() shouldBe a.toLong()
                            is Float -> bCol.first() shouldBe a.toFloat()
                            is Double -> bCol.first() shouldBe a.toDouble()
                            is BigInteger -> bCol.first() shouldBe a.toBigInteger()
                            is BigDecimal -> bCol.first() shouldBe a.toBigDecimal()
                        }

                    is BigDecimal ->
                        when (b) {
                            is Byte -> bCol.first() shouldBe a.setScale(0, RoundingMode.HALF_UP).toByte()
                            is Short -> bCol.first() shouldBe a.setScale(0, RoundingMode.HALF_UP).toShort()
                            is Int -> bCol.first() shouldBe a.setScale(0, RoundingMode.HALF_UP).toInt()
                            is Long -> bCol.first() shouldBe a.setScale(0, RoundingMode.HALF_UP).toLong()
                            is Float -> bCol.first() shouldBe a.toFloat()
                            is Double -> bCol.first() shouldBe a.toDouble()
                            is BigInteger -> bCol.first() shouldBe a.setScale(0, RoundingMode.HALF_UP).toBigInteger()
                            is BigDecimal -> bCol.first() shouldBe a.toBigDecimal()
                        }
                }
            }
        }
    }

    @Test
    fun `convert BigDecimal to integer types uses HALF_UP rounding`() {
        val values = columnOf(
            BigDecimal("1.9"),
            BigDecimal("1.5"),
            BigDecimal("1.4"),
            BigDecimal("-1.4"),
            BigDecimal("-1.5"),
            BigDecimal("-1.9"),
        )
        values.convertTo<Byte>() shouldBe columnOf<Byte>(2, 2, 1, -1, -2, -2)
        values.convertTo<Short>() shouldBe columnOf<Short>(2, 2, 1, -1, -2, -2)
        values.convertTo<Int>() shouldBe columnOf(2, 2, 1, -1, -2, -2)
        values.convertTo<Long>() shouldBe columnOf(2L, 2L, 1L, -1L, -2L, -2L)
        values.convertTo<BigInteger>() shouldBe columnOf(
            BigInteger.valueOf(2),
            BigInteger.valueOf(2),
            BigInteger.valueOf(1),
            BigInteger.valueOf(-1),
            BigInteger.valueOf(-2),
            BigInteger.valueOf(-2),
        )
        columnOf<Number>(BigDecimal("1.9"), BigDecimal("-1.5")).convertTo<BigInteger>() shouldBe
            columnOf(BigInteger.valueOf(2), BigInteger.valueOf(-2))
    }

    @Test
    fun `convertToDuration from String`() {
        val col = columnOf("1h", "30m")
        col.convertToDuration() shouldBe columnOf(1.hours, 30.minutes)
    }

    @Test
    fun `convertToDuration from nullable String`() {
        val col = columnOf("1h", null)
        col.convertToDuration() shouldBe columnOf(1.hours, null)
    }

    @Test
    fun `convertToDuration from JavaDuration`() {
        val javaDuration = JavaDuration.ofHours(1)
        val col = columnOf(javaDuration)
        col.convertToDuration() shouldBe columnOf(javaDuration.toKotlinDuration())
    }

    @Test
    fun `convertToDuration from nullable JavaDuration`() {
        val javaDuration = JavaDuration.ofMinutes(30)
        val col = columnOf(javaDuration, null)
        col.convertToDuration() shouldBe columnOf(javaDuration.toKotlinDuration(), null)
    }

    @Test
    fun `toDuration from String column`() {
        val duration by columnOf("1h", "30m")
        duration.toDataFrame().convert { duration }.toDuration()["duration"][0] shouldBe 1.hours
    }

    @Test
    fun `toDuration from nullable String column`() {
        val duration by columnOf("1h", null)
        duration.toDataFrame().convert { duration }.toDuration()["duration"].hasNulls shouldBe true
    }

    @Test
    fun `toDuration from JavaDuration column`() {
        val javaDuration = JavaDuration.ofHours(2)
        val duration by columnOf(javaDuration)
        duration.toDataFrame().convert { duration }.toDuration()["duration"][0] shouldBe javaDuration.toKotlinDuration()
    }

    @Test
    fun `toDuration from nullable JavaDuration column`() {
        val javaDuration = JavaDuration.ofMinutes(45)
        val duration by columnOf(javaDuration, null)
        duration.toDataFrame().convert { duration }.toDuration()["duration"][0] shouldBe javaDuration.toKotlinDuration()
    }

    @Test
    fun `toDuration from Long column`() {
        val duration by columnOf(3600_000L, 1800_000L)
        duration.toDataFrame().convert { duration }.toDuration()["duration"][0] shouldBe 1.hours
    }

    @Test
    fun `toDuration from Int column`() {
        val duration by columnOf(3600_000, 1800_000)
        duration.toDataFrame().convert { duration }.toDuration()["duration"][0] shouldBe 1.hours
    }

    @Test
    fun `Duration roundtrip via Long`() {
        val col = columnOf(1.hours, 30.minutes)
        col.convertToLong() shouldBe columnOf(3600_000L, 1800_000L)
        col.convertToLong().convertToDuration() shouldBe col
    }

    @Test
    fun `Duration roundtrip via Int`() {
        val col = columnOf(1.hours, 30.minutes)
        col.convertToInt() shouldBe columnOf(3600_000, 1800_000)
        col.convertToInt().convertToDuration() shouldBe col
    }

    @Test
    fun `Duration roundtrip via JavaDuration`() {
        val col = columnOf(1.hours)
        col.convertTo<JavaDuration>().convertToDuration() shouldBe col
    }

    @Test
    fun `convertToJavaInstant from Long`() {
        val epochMillis = 1657283006955L
        val col = columnOf(epochMillis)
        col.convertToJavaInstant() shouldBe columnOf(JavaInstant.ofEpochMilli(epochMillis))
    }

    @Test
    fun `convertToJavaInstant from nullable Long`() {
        val epochMillis = 1657283006955L
        val col = columnOf(epochMillis, null)
        col.convertToJavaInstant() shouldBe columnOf(JavaInstant.ofEpochMilli(epochMillis), null)
    }

    @Test
    fun `toJavaInstant from Long column`() {
        val epochMillis = 1657283006955L
        val ts by columnOf(epochMillis)
        ts.toDataFrame().convert { ts }.toJavaInstant()["ts"][0] shouldBe JavaInstant.ofEpochMilli(epochMillis)
    }

    @Test
    fun `convertToJavaDuration from Duration`() {
        val col = columnOf(1.hours)
        col.convertToJavaDuration() shouldBe columnOf(1.hours.toJavaDuration())
    }

    @Test
    fun `convertToJavaDuration from nullable Duration`() {
        val col = columnOf(1.hours, null)
        col.convertToJavaDuration() shouldBe columnOf(1.hours.toJavaDuration(), null)
    }

    @Test
    fun `Duration roundtrip via JavaDuration using convertToJavaDuration`() {
        val col = columnOf(1.hours, 30.minutes)
        col.convertToJavaDuration().convertToDuration() shouldBe col
    }

    @Test
    fun `convertToJavaLocalDate from LocalDate`() {
        val date = LocalDate(2024, 1, 15)
        val col = columnOf(date)
        col.convertToJavaLocalDate() shouldBe columnOf(date.toJavaLocalDate())
    }

    @Test
    fun `convertToJavaLocalDate from nullable LocalDate`() {
        val date = LocalDate(2024, 1, 15)
        val col = columnOf(date, null)
        col.convertToJavaLocalDate() shouldBe columnOf(date.toJavaLocalDate(), null)
    }

    @Test
    fun `convertToJavaLocalDate from String`() {
        val col = columnOf("2024-01-15")
        col.convertToJavaLocalDate() shouldBe columnOf(JavaLocalDate.of(2024, 1, 15))
    }

    @Test
    fun `convertToJavaLocalDate from String with formatter`() {
        val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val col = columnOf("15/01/2024")
        col.convertToJavaLocalDate(formatter) shouldBe columnOf(JavaLocalDate.of(2024, 1, 15))
    }

    @Test
    fun `convertToJavaLocalDate from String with pattern`() {
        val col = columnOf("15/01/2024")
        col.convertToJavaLocalDate("dd/MM/yyyy") shouldBe columnOf(JavaLocalDate.of(2024, 1, 15))
    }

    @Test
    fun `convertToJavaLocalDate from nullable String`() {
        val col = columnOf("2024-01-15", null)
        col.convertToJavaLocalDate() shouldBe columnOf(JavaLocalDate.of(2024, 1, 15), null)
    }

    @Test
    fun `toJavaLocalDate from String column with pattern`() {
        val date by columnOf("15/01/2024")
        date.toDataFrame()
            .convert { date }
            .toJavaLocalDate("dd/MM/yyyy")["date"][0] shouldBe JavaLocalDate.of(2024, 1, 15)
    }

    @Test
    fun `convertToJavaLocalTime from LocalTime`() {
        val time = LocalTime(11, 22, 33)
        val col = columnOf(time)
        col.convertToJavaLocalTime() shouldBe columnOf(time.toJavaLocalTime())
    }

    @Test
    fun `convertToJavaLocalTime from nullable LocalTime`() {
        val time = LocalTime(11, 22, 33)
        val col = columnOf(time, null)
        col.convertToJavaLocalTime() shouldBe columnOf(time.toJavaLocalTime(), null)
    }

    @Test
    fun `convertToJavaLocalTime from String`() {
        val col = columnOf("11:22:33")
        col.convertToJavaLocalTime() shouldBe columnOf(JavaLocalTime.of(11, 22, 33))
    }

    @Test
    fun `convertToJavaLocalTime from String with pattern`() {
        val col = columnOf("11?22?33")
        col.convertToJavaLocalTime("HH?mm?ss") shouldBe columnOf(JavaLocalTime.of(11, 22, 33))
    }

    @Test
    fun `convertToJavaLocalTime from nullable String`() {
        val col = columnOf("11:22:33", null)
        col.convertToJavaLocalTime() shouldBe columnOf(JavaLocalTime.of(11, 22, 33), null)
    }

    @Test
    fun `convertToJavaLocalDateTime from LocalDateTime`() {
        val dt = LocalDateTime(2024, 1, 15, 11, 22, 33)
        val col = columnOf(dt)
        col.convertToJavaLocalDateTime() shouldBe columnOf(dt.toJavaLocalDateTime())
    }

    @Test
    fun `convertToJavaLocalDateTime from nullable LocalDateTime`() {
        val dt = LocalDateTime(2024, 1, 15, 11, 22, 33)
        val col = columnOf(dt, null)
        col.convertToJavaLocalDateTime() shouldBe columnOf(dt.toJavaLocalDateTime(), null)
    }

    @Test
    fun `convertToJavaLocalDateTime from String`() {
        val col = columnOf("2024-01-15T11:22:33")
        col.convertToJavaLocalDateTime() shouldBe columnOf(JavaLocalDateTime.of(2024, 1, 15, 11, 22, 33))
    }

    @Test
    fun `convertToJavaLocalDateTime from String with pattern`() {
        val col = columnOf("15/01/2024 11:22:33")
        col.convertToJavaLocalDateTime("dd/MM/yyyy HH:mm:ss") shouldBe
            columnOf(JavaLocalDateTime.of(2024, 1, 15, 11, 22, 33))
    }

    @Test
    fun `convertToJavaLocalDateTime from nullable String`() {
        val col = columnOf("2024-01-15T11:22:33", null)
        col.convertToJavaLocalDateTime() shouldBe columnOf(JavaLocalDateTime.of(2024, 1, 15, 11, 22, 33), null)
    }

    @Test
    fun `toJavaLocalDateTime from String column with pattern`() {
        val dt by columnOf("15/01/2024 11:22:33")
        dt.toDataFrame()
            .convert { dt }
            .toJavaLocalDateTime("dd/MM/yyyy HH:mm:ss")["dt"][0] shouldBe
            JavaLocalDateTime.of(2024, 1, 15, 11, 22, 33)
    }

    private interface Marker

    private val ColumnsContainer<Marker>.a get() = this["a"] as DataColumn<String>

    @Test
    fun `convert with buggy extension property`() {
        shouldThrow<ColumnTypeMismatchesColumnValuesException> {
            dataFrameOf("a")(1, 2, 3).cast<Marker>().convert { a }.with { it }
        }
    }

    // region zone-aware date/time conversions (#2072)

    /** 2024-01-01T23:30:00Z — one hour that belongs to two different calendar days in UTC and Europe/Berlin. */
    private val nearMidnightStdlib = StdlibInstant.parse("2024-01-01T23:30:00Z")

    private val nearMidnightKotlinx = Instant.parse("2024-01-01T23:30:00Z")

    private val nearMidnightMillis = 1_704_151_800_000L // 2024-01-01T23:30:00Z

    private val berlin = TimeZone.of("Europe/Berlin")

    @Test
    fun `converting a kotlin time Instant column to LocalDate in a given time zone`() {
        val col = columnOf(nearMidnightStdlib)
        col.convertToLocalDate(TimeZone.UTC)[0] shouldBe LocalDate(2024, 1, 1)
        col.convertToLocalDate(berlin)[0] shouldBe LocalDate(2024, 1, 2)
    }

    @Test
    fun `converting a nullable kotlin time Instant column to LocalDate in a given time zone preserves nulls`() {
        val col: DataColumn<StdlibInstant?> = columnOf(nearMidnightStdlib, null)
        col.convertToLocalDate(TimeZone.UTC) shouldBe columnOf(LocalDate(2024, 1, 1), null)
        col.convertToLocalDate(berlin) shouldBe columnOf(LocalDate(2024, 1, 2), null)
    }

    @Test
    fun `converting a kotlinx datetime Instant column to LocalDate in a given time zone`() {
        val col = columnOf(nearMidnightKotlinx)
        col.convertToLocalDate(TimeZone.UTC)[0] shouldBe LocalDate(2024, 1, 1)
        col.convertToLocalDate(berlin)[0] shouldBe LocalDate(2024, 1, 2)
    }

    @Test
    fun `converting a nullable kotlinx datetime Instant column to LocalDate in a given time zone preserves nulls`() {
        val col: DataColumn<Instant?> = columnOf(nearMidnightKotlinx, null)
        col.convertToLocalDate(TimeZone.UTC) shouldBe columnOf(LocalDate(2024, 1, 1), null)
        col.convertToLocalDate(berlin) shouldBe columnOf(LocalDate(2024, 1, 2), null)
    }

    @Test
    fun `converting a kotlin time Instant column to LocalTime in a given time zone`() {
        val col = columnOf(nearMidnightStdlib)
        col.convertToLocalTime(TimeZone.UTC)[0] shouldBe LocalTime(23, 30)
        col.convertToLocalTime(berlin)[0] shouldBe LocalTime(0, 30)
    }

    @Test
    fun `converting a nullable kotlin time Instant column to LocalTime in a given time zone preserves nulls`() {
        val col: DataColumn<StdlibInstant?> = columnOf(nearMidnightStdlib, null)
        col.convertToLocalTime(TimeZone.UTC) shouldBe columnOf(LocalTime(23, 30), null)
        col.convertToLocalTime(berlin) shouldBe columnOf(LocalTime(0, 30), null)
    }

    @Test
    fun `converting a kotlinx datetime Instant column to LocalTime in a given time zone`() {
        val col = columnOf(nearMidnightKotlinx)
        col.convertToLocalTime(TimeZone.UTC)[0] shouldBe LocalTime(23, 30)
        col.convertToLocalTime(berlin)[0] shouldBe LocalTime(0, 30)
    }

    @Test
    fun `converting a nullable kotlinx datetime Instant column to LocalTime in a given time zone preserves nulls`() {
        val col: DataColumn<Instant?> = columnOf(nearMidnightKotlinx, null)
        col.convertToLocalTime(TimeZone.UTC) shouldBe columnOf(LocalTime(23, 30), null)
        col.convertToLocalTime(berlin) shouldBe columnOf(LocalTime(0, 30), null)
    }

    @Test
    fun `toLocalDate with a time zone works on a typed Instant column`() {
        val ts by columnOf(nearMidnightStdlib, null)
        ts.toDataFrame().convert { ts }.toLocalDate(TimeZone.UTC)[ts.name()].values().toList() shouldBe
            listOf(LocalDate(2024, 1, 1), null)
        ts.toDataFrame().convert { ts }.toLocalDate(berlin)[ts.name()].values().toList() shouldBe
            listOf(LocalDate(2024, 1, 2), null)
    }

    @Test
    fun `toLocalDate with a time zone works on a typed kotlinx datetime Instant column`() {
        val ts by columnOf(nearMidnightKotlinx, null)
        ts.toDataFrame().convert { ts }.toLocalDate(TimeZone.UTC)[ts.name()].values().toList() shouldBe
            listOf(LocalDate(2024, 1, 1), null)
        ts.toDataFrame().convert { ts }.toLocalDate(berlin)[ts.name()].values().toList() shouldBe
            listOf(LocalDate(2024, 1, 2), null)
    }

    @Test
    fun `toLocalTime with a time zone works on a typed Instant column`() {
        val ts by columnOf(nearMidnightStdlib, null)
        ts.toDataFrame().convert { ts }.toLocalTime(TimeZone.UTC)[ts.name()].values().toList() shouldBe
            listOf(LocalTime(23, 30), null)
        ts.toDataFrame().convert { ts }.toLocalTime(berlin)[ts.name()].values().toList() shouldBe
            listOf(LocalTime(0, 30), null)
    }

    @Test
    fun `toLocalTime with a time zone works on a typed kotlinx datetime Instant column`() {
        val ts by columnOf(nearMidnightKotlinx, null)
        ts.toDataFrame().convert { ts }.toLocalTime(TimeZone.UTC)[ts.name()].values().toList() shouldBe
            listOf(LocalTime(23, 30), null)
        ts.toDataFrame().convert { ts }.toLocalTime(berlin)[ts.name()].values().toList() shouldBe
            listOf(LocalTime(0, 30), null)
    }

    @Test
    fun `the zone argument of the Long to LocalDateTime conversion is honoured`() {
        val col = columnOf(nearMidnightMillis)
        col.convertToLocalDateTime(TimeZone.UTC)[0] shouldBe LocalDateTime(2024, 1, 1, 23, 30)
        col.convertToLocalDateTime(berlin)[0] shouldBe LocalDateTime(2024, 1, 2, 0, 30)
    }

    @Test
    fun `converting an Instant column to LocalDate defaults to the system time zone`() {
        val col = columnOf(nearMidnightStdlib)
        listOf(
            "UTC" to LocalDate(2024, 1, 1),
            "Europe/Berlin" to LocalDate(2024, 1, 2),
        ).forEach { (zoneId, expected) ->
            zoneId.asClue {
                withDefaultTimeZone(zoneId) {
                    col.convertToLocalDate()[0] shouldBe expected
                }
            }
        }
    }

    @Test
    fun `converting an Instant column to LocalTime defaults to the system time zone`() {
        val col = columnOf(nearMidnightStdlib)
        listOf(
            "UTC" to LocalTime(23, 30),
            "Europe/Berlin" to LocalTime(0, 30),
        ).forEach { (zoneId, expected) ->
            zoneId.asClue {
                withDefaultTimeZone(zoneId) {
                    col.convertToLocalTime()[0] shouldBe expected
                }
            }
        }
    }

    @Test
    fun `toLocalDate defaults to the system time zone on a column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightMillis)
        listOf(
            "UTC" to LocalDate(2024, 1, 1),
            "Europe/Berlin" to LocalDate(2024, 1, 2),
        ).forEach { (zoneId, expected) ->
            zoneId.asClue {
                withDefaultTimeZone(zoneId) {
                    df.convert("ts").toLocalDate()["ts"][0] shouldBe expected
                }
            }
        }
    }

    @Test
    fun `toLocalDate defaults to the system time zone on a typed Instant column`() {
        val ts by columnOf(nearMidnightStdlib, null)
        listOf(
            "UTC" to listOf(LocalDate(2024, 1, 1), null),
            "Europe/Berlin" to listOf(LocalDate(2024, 1, 2), null),
        ).forEach { (zoneId, expected) ->
            zoneId.asClue {
                withDefaultTimeZone(zoneId) {
                    ts.toDataFrame().convert { ts }.toLocalDate()[ts.name()].values().toList() shouldBe expected
                }
            }
        }
    }

    @Test
    fun `toLocalDate with a time zone works on a column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightMillis)
        df.convert("ts").toLocalDate(TimeZone.UTC)["ts"][0] shouldBe LocalDate(2024, 1, 1)
        df.convert("ts").toLocalDate(berlin)["ts"][0] shouldBe LocalDate(2024, 1, 2)
    }

    @Test
    fun `toLocalTime with a time zone works on a column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightMillis)
        df.convert("ts").toLocalTime(TimeZone.UTC)["ts"][0] shouldBe LocalTime(23, 30)
        df.convert("ts").toLocalTime(berlin)["ts"][0] shouldBe LocalTime(0, 30)
    }

    @Test
    fun `toLocalDateTime with a time zone works on a column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightMillis)
        df.convert("ts").toLocalDateTime(TimeZone.UTC)["ts"][0] shouldBe LocalDateTime(2024, 1, 1, 23, 30)
        df.convert("ts").toLocalDateTime(berlin)["ts"][0] shouldBe LocalDateTime(2024, 1, 2, 0, 30)
    }

    @Test
    fun `toLocalDate with a time zone works on an Instant column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightStdlib)
        df.convert("ts").toLocalDate(TimeZone.UTC)["ts"][0] shouldBe LocalDate(2024, 1, 1)
        df.convert("ts").toLocalDate(berlin)["ts"][0] shouldBe LocalDate(2024, 1, 2)
    }

    /** Int timestamps are epoch milliseconds too, so an Int column only reaches late January 1970. */
    private val nearMidnightIntMillis = 1_726_200_000 // 1970-01-20T23:30:00Z

    @Test
    fun `toLocalDate with a time zone works on an Int column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightIntMillis)
        df.convert("ts").toLocalDate(TimeZone.UTC)["ts"][0] shouldBe LocalDate(1970, 1, 20)
        df.convert("ts").toLocalDate(berlin)["ts"][0] shouldBe LocalDate(1970, 1, 21)
    }

    @Test
    fun `toLocalTime with a time zone works on an Int column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightIntMillis)
        df.convert("ts").toLocalTime(TimeZone.UTC)["ts"][0] shouldBe LocalTime(23, 30)
        df.convert("ts").toLocalTime(berlin)["ts"][0] shouldBe LocalTime(0, 30)
    }

    @Test
    fun `toLocalDateTime with a time zone works on an Int column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightIntMillis)
        df.convert("ts").toLocalDateTime(TimeZone.UTC)["ts"][0] shouldBe LocalDateTime(1970, 1, 20, 23, 30)
        df.convert("ts").toLocalDateTime(berlin)["ts"][0] shouldBe LocalDateTime(1970, 1, 21, 0, 30)
    }

    @Test
    fun `toLocalDate with a time zone preserves nulls in a String column selected by name`() {
        val df = dataFrameOf("d")("2024-01-01", null)
        df.convert("d").toLocalDate(berlin)["d"].values().toList() shouldBe listOf(LocalDate(2024, 1, 1), null)
    }

    @Test
    fun `toLocalDate with a time zone preserves nulls in a Long column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightMillis, null)
        df.convert("ts").toLocalDate(TimeZone.UTC)["ts"].values().toList() shouldBe listOf(LocalDate(2024, 1, 1), null)
    }

    @Test
    fun `toLocalDate with a time zone works on a kotlinx datetime Instant column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightKotlinx)
        df.convert("ts").toLocalDate(TimeZone.UTC)["ts"][0] shouldBe LocalDate(2024, 1, 1)
        df.convert("ts").toLocalDate(berlin)["ts"][0] shouldBe LocalDate(2024, 1, 2)
    }

    @Test
    fun `toLocalTime with a time zone works on a kotlinx datetime Instant column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightKotlinx)
        df.convert("ts").toLocalTime(TimeZone.UTC)["ts"][0] shouldBe LocalTime(23, 30)
        df.convert("ts").toLocalTime(berlin)["ts"][0] shouldBe LocalTime(0, 30)
    }

    @Test
    fun `toLocalDateTime with a time zone works on a kotlinx datetime Instant column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightKotlinx)
        df.convert("ts").toLocalDateTime(TimeZone.UTC)["ts"][0] shouldBe LocalDateTime(2024, 1, 1, 23, 30)
        df.convert("ts").toLocalDateTime(berlin)["ts"][0] shouldBe LocalDateTime(2024, 1, 2, 0, 30)
    }

    @Test
    fun `toLocalTime with a time zone works on an Instant column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightStdlib)
        df.convert("ts").toLocalTime(TimeZone.UTC)["ts"][0] shouldBe LocalTime(23, 30)
        df.convert("ts").toLocalTime(berlin)["ts"][0] shouldBe LocalTime(0, 30)
    }

    @Test
    fun `toLocalDateTime with a time zone works on an Instant column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightStdlib)
        df.convert("ts").toLocalDateTime(TimeZone.UTC)["ts"][0] shouldBe LocalDateTime(2024, 1, 1, 23, 30)
        df.convert("ts").toLocalDateTime(berlin)["ts"][0] shouldBe LocalDateTime(2024, 1, 2, 0, 30)
    }

    @Test
    fun `toLocalDate with a time zone works on a mixed Long and Int column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightMillis, nearMidnightIntMillis)
        withDefaultTimeZone("Europe/Berlin") {
            df.convert("ts").toLocalDate(TimeZone.UTC)["ts"].values().toList() shouldBe
                listOf(LocalDate(2024, 1, 1), LocalDate(1970, 1, 20))
        }
        df.convert("ts").toLocalDate(berlin)["ts"].values().toList() shouldBe
            listOf(LocalDate(2024, 1, 2), LocalDate(1970, 1, 21))
    }

    @Test
    fun `toLocalTime with a time zone works on a mixed Long and Int column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightMillis, nearMidnightIntMillis)
        withDefaultTimeZone("Europe/Berlin") {
            df.convert("ts").toLocalTime(TimeZone.UTC)["ts"].values().toList() shouldBe
                listOf(LocalTime(23, 30), LocalTime(23, 30))
        }
    }

    @Test
    fun `toLocalDateTime with a time zone works on a mixed Long and Int column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightMillis, nearMidnightIntMillis)
        withDefaultTimeZone("Europe/Berlin") {
            df.convert("ts").toLocalDateTime(TimeZone.UTC)["ts"].values().toList() shouldBe
                listOf(LocalDateTime(2024, 1, 1, 23, 30), LocalDateTime(1970, 1, 20, 23, 30))
        }
    }

    @Test
    fun `toLocalDate with a time zone works on a mixed column of both Instant types selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightStdlib, Instant.parse("2024-06-15T08:45:00Z"))
        withDefaultTimeZone("Europe/Berlin") {
            df.convert("ts").toLocalDate(TimeZone.UTC)["ts"].values().toList() shouldBe
                listOf(LocalDate(2024, 1, 1), LocalDate(2024, 6, 15))
        }
    }

    @Test
    fun `toLocalDate with a time zone preserves nulls in a mixed column selected by name`() {
        val df = dataFrameOf("ts")(nearMidnightMillis, null, nearMidnightIntMillis)
        withDefaultTimeZone("Europe/Berlin") {
            df.convert("ts").toLocalDate(TimeZone.UTC)["ts"].values().toList() shouldBe
                listOf(LocalDate(2024, 1, 1), null, LocalDate(1970, 1, 20))
        }
    }

    @Test
    fun `a java time Instant value in a mixed column keeps the system current time zone`() {
        val df = dataFrameOf("ts")(nearMidnightMillis, JavaInstant.parse("2024-01-01T23:30:00Z"))
        withDefaultTimeZone("Europe/Berlin") {
            df.convert("ts").toLocalDate(TimeZone.UTC)["ts"].values().toList() shouldBe
                listOf(LocalDate(2024, 1, 1), LocalDate(2024, 1, 2))
        }
    }

    @Test
    fun `a value that fails to convert in a mixed column is reported with its column and row`() {
        val df = dataFrameOf("ts")(nearMidnightMillis, "abc")
        listOf<() -> Any?>(
            { df.convert("ts").toLocalDate(TimeZone.UTC) },
            { df.convert("ts").toLocalTime(TimeZone.UTC) },
            { df.convert("ts").toLocalDateTime(TimeZone.UTC) },
        ).forEach { conversion ->
            val e = shouldThrow<CellConversionException> { conversion() }
            e.value shouldBe "abc"
            e.row shouldBe 1
            e.column shouldBe pathOf("ts")
        }
    }

    @Test
    fun `a value without a converter in a mixed column is reported with its column`() {
        val df = dataFrameOf("ts")(nearMidnightMillis, 1.5)
        listOf<() -> Any?>(
            { df.convert("ts").toLocalDate(TimeZone.UTC) },
            { df.convert("ts").toLocalTime(TimeZone.UTC) },
            { df.convert("ts").toLocalDateTime(TimeZone.UTC) },
        ).forEach { conversion ->
            shouldThrow<TypeConverterNotFoundException> { conversion() }.column shouldBe pathOf("ts")
        }
    }

    @Test
    fun `a time zone conversion keeps the converted column in place`() {
        val df = dataFrameOf("name", "ts")("Alice", nearMidnightMillis)
        val converted = df.convert("ts").toLocalDate(TimeZone.UTC)
        converted.columnNames() shouldBe listOf("name", "ts")
        converted["ts"][0] shouldBe LocalDate(2024, 1, 1)
    }

    @Test
    fun `the zone argument has no effect on conversions that do not depend on a time zone`() {
        val df = dataFrameOf("d")("2024-01-01")
        df.convert("d").toLocalDate(berlin)["d"][0] shouldBe LocalDate(2024, 1, 1)
    }

    // endregion
}
