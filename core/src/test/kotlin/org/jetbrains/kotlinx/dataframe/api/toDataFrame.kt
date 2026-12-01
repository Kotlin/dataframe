package org.jetbrains.kotlinx.dataframe.api

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.datetime.DateTimePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.DataRow
import org.jetbrains.kotlinx.dataframe.annotations.ColumnName
import org.jetbrains.kotlinx.dataframe.annotations.DataSchema
import org.jetbrains.kotlinx.dataframe.columns.BaseColumn
import org.jetbrains.kotlinx.dataframe.columns.ColumnKind
import org.jetbrains.kotlinx.dataframe.columns.ColumnPath
import org.jetbrains.kotlinx.dataframe.exceptions.DuplicateColumnNamesException
import org.jetbrains.kotlinx.dataframe.exceptions.UnequalColumnSizesException
import org.jetbrains.kotlinx.dataframe.kind
import org.jetbrains.kotlinx.dataframe.type
import org.junit.Ignore
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger
import java.time.temporal.Temporal
import kotlin.collections.toTypedArray
import kotlin.reflect.KProperty
import kotlin.reflect.typeOf

class CreateDataFrameTests {
    open class CreateDataFrameData {
        private val a = 1
        protected val b = 2
        internal val c = 3

        @Suppress("RedundantVisibilityModifier")
        public val d = 4
    }

    @Test
    fun `visibility test`() {
        listOf(CreateDataFrameData()).toDataFrame() shouldBe dataFrameOf("d")(4)
    }

    @Test
    fun `exception test`() {
        class Data {
            val a: Int get() = error("Error")
            val b = 1
        }

        val df = listOf(Data()).toDataFrame()
        df.columnsCount() shouldBe 2
        df.rowsCount() shouldBe 1
        df.columnTypes() shouldBe listOf(typeOf<IllegalStateException>(), typeOf<Int>())
        (df["a"][0] is IllegalStateException) shouldBe true
        df["b"][0] shouldBe 1
    }

    @Test
    fun `create frame column`() {
        val df = dataFrameOf("a")(1)
        val res = listOf(1, 2).toDataFrame {
            "a" from { it }
            "b" from { df }
            "c" from { df[0] }
            "d" from { if (it == 1) it else null }
            "e" from { if (true) it else null }
        }
        res["a"].kind shouldBe ColumnKind.Value
        res["a"].type() shouldBe typeOf<Int>()
        res["b"].kind shouldBe ColumnKind.Frame
        res["c"].kind shouldBe ColumnKind.Group
        res["d"].type() shouldBe typeOf<Int?>()
        res["e"].type() shouldBe typeOf<Int>()
    }

    @Test
    fun `create column with infer type`() {
        val data: List<Any> = listOf(1, 2, 3)
        val res = data.toDataFrame {
            "e" from inferType { it }
            expr(infer = Infer.Type) { it } into "d"
        }

        res["e"].type() shouldBe typeOf<Int>()
        res["e"].kind() shouldBe ColumnKind.Value

        res["d"].type() shouldBe typeOf<Int>()
        res["d"].kind() shouldBe ColumnKind.Value
    }

    @Test
    fun `preserve fields order`() {
        // constructor properties will keep order, so x, c
        class B(val x: Int, val c: String, d: Double) {
            // then child properties will be sorted lexicographically by column name, so a, b
            val b: Int = x
            val a: Double = d
        }

        listOf(B(1, "a", 2.0)).toDataFrame().columnNames() shouldBe listOf("x", "c", "a", "b")
    }

    @Test
    fun `preserve fields order with @ColumnName`() {
        // constructor properties will keep order, so z, y
        class B(
            @ColumnName("z") val x: Int,
            @ColumnName("y") val c: String,
            d: Double,
        ) {
            // then child properties will be sorted lexicographically by column name, so w, x
            @ColumnName("x")
            val a: Double = d

            @ColumnName("w")
            val b: Int = x
        }

        listOf(B(1, "a", 2.0)).toDataFrame().columnNames() shouldBe listOf("z", "y", "w", "x")
    }

    @DataSchema
    data class A(val v: Int)

    @DataSchema
    data class B(
        val str: String,
        val frame: DataFrame<A>,
        val row: DataRow<A>,
        val list: List<A>,
        val a: A,
    )

    @Test
    fun `preserve properties test`() {
        val d1 = listOf(A(2), A(3)).toDataFrame()
        val d2 = listOf(A(4), A(5)).toDataFrame()

        val data = listOf(
            B("q", d1, d1[0], emptyList(), A(7)),
            B("w", d2, d2[1], listOf(A(6)), A(8)),
        )

        val df = data.toDataFrame()

        df.frame.kind shouldBe ColumnKind.Frame
        df.row.kind() shouldBe ColumnKind.Group
        df.list.kind shouldBe ColumnKind.Frame
        df.a.kind() shouldBe ColumnKind.Group

        df.str[1] shouldBe "w"
        df.frame[0].v[1] shouldBe 3
        df.row[1].v shouldBe 5
        df.list[1].v[0] shouldBe 6
        df.a[0].v shouldBe 7

        val df2 = data.toDataFrame {
            properties {
                preserve(B::row)
            }
        }

        df2["row"].kind shouldBe ColumnKind.Value
        df2["row"].type shouldBe typeOf<DataRow<A>>()
        df2.list.kind shouldBe ColumnKind.Frame
        df2.a.kind() shouldBe ColumnKind.Group

        shouldThrow<IllegalArgumentException> {
            data.toDataFrame {
                properties {
                    preserve(DataFrame::class)
                }
            }
        }.message!! shouldContain "If you used `preserve(DataFrame::class)`, please remove it"
    }

    class ExcludeTestData(val s: String, val data: NestedData)

    class NestedData(val i: Int, val nestedStr: String)

    @Test
    fun `preserve T test`() {
        val data = listOf(
            ExcludeTestData("test", NestedData(42, "nested")),
            ExcludeTestData("test2", NestedData(43, "nested2")),
        )

        val res = data.toDataFrame {
            properties(maxDepth = 2) {
                preserve<NestedData>()
            }
        }

        res.schema() shouldBe data.toDataFrame(maxDepth = 0).schema()
    }

    class NestedExcludeClasses(val s: String, val list1: List<String>)

    class ExcludeClasses(val i: Int, val list: List<Int>, val nested: NestedExcludeClasses)

    @Test
    fun `exclude classes`() {
        val list = listOf(
            ExcludeClasses(1, listOf(1, 2, 3), NestedExcludeClasses("str", listOf("foo", "bar"))),
        )
        val df = list.toDataFrame {
            properties(maxDepth = 2) {
                exclude(List::class)
            }
        }

        df shouldBe list.toDataFrame(maxDepth = 2).remove { "list" and "nested"["list1"] }
    }

    enum class DummyEnum { A }

    @Test
    fun `don't convert value types`() {
        data class Entry(
            val a: Int,
            val b: String,
            val c: Boolean,
            val e: DummyEnum,
        )

        val df = listOf(Entry(1, "s", true, DummyEnum.A)).toDataFrame(maxDepth = 100)
        df.columns().forEach {
            it.kind shouldBe ColumnKind.Value
        }
    }

    @Test
    fun `convert type with no properties`() {
        class Child

        class Entry(val a: Int, val child: Child)

        val df = listOf(Entry(1, Child())).toDataFrame(maxDepth = 100)
        df.rowsCount() shouldBe 1

        val childCol = df["child"]
        childCol.kind() shouldBe ColumnKind.Value
    }

    class Child2(val s: String)

    @DataSchema
    class Child1(val child: Child2)

    @DataSchema
    class Entry(val a: Int, val child: Child1)

    @Test
    fun `convert child schemas`() {
        val df = listOf(Entry(1, Child1(Child2("s")))).toDataFrame()
        df.rowsCount() shouldBe 1

        val child1 = df["child"]
        child1.kind shouldBe ColumnKind.Group

        val child2 = child1.asColumnGroup()["child"]
        child2.kind shouldBe ColumnKind.Value
    }

    @Test
    fun inferredTypeForPropertyWithGenericIterableType() {
        class Container<E>(val data: Set<E>)

        val element = Container(setOf(1))
        val value = listOf(element).toDataFrame(maxDepth = 10)

        value["data"].type() shouldBe typeOf<List<Int>>()
    }

    @Test
    fun inferredNullableTypeForPropertyWithGenericIterableType() {
        class Container<E>(val data: List<E>)

        val element = Container(listOf(1, null))
        val value = listOf(element).toDataFrame(maxDepth = 10)

        value["data"].type() shouldBe typeOf<List<Int?>>()
    }

    @Test
    fun `nullable type parameter inside a property type keeps its nullability`() {
        class ListBox<V>(val items: List<V?>)

        val df = listOf(ListBox<Int>(listOf(1, null))).toDataFrame()

        // `items` is `List<V?>`, so for `ListBox<Int>` it is `List<Int?>`.
        df["items"].type() shouldBe typeOf<List<Int?>>()
    }

    @Test
    fun `nullable type parameter inside a property type keeps its nullability with maxDepth`() {
        class ListBox<V>(val items: List<V?>)

        val df = listOf(ListBox<Int>(listOf(1, null))).toDataFrame(maxDepth = 10)

        df["items"].type() shouldBe typeOf<List<Int?>>()
    }

    @Test
    fun `top-level nullable type parameter keeps value-based nullability`() {
        class NullableBox<V>(val value: V?)

        listOf(NullableBox<Int>(1)).toDataFrame()["value"].type() shouldBe typeOf<Int>()
        listOf(NullableBox<Int>(null)).toDataFrame()["value"].type() shouldBe typeOf<Int?>()
    }

    @Suppress("unused")
    @Test
    fun treatErasedGenericAsAny() {
        class IncompatibleVersionErrorData<T>(val expected: T, val actual: T)

        class DeserializedContainerSource(val incompatibility: IncompatibleVersionErrorData<*>)

        val functions = listOf(DeserializedContainerSource(IncompatibleVersionErrorData(1, 2)))

        val df = functions.toDataFrame(maxDepth = 2)

        val col = df.getColumnGroup("incompatibility")
        col["actual"].type() shouldBe typeOf<Any>()
        col["expected"].type() shouldBe typeOf<Any>()
    }

    interface Named {
        val name: String get() = "default impl"
    }

    class Data(override val name: String) : Named

    @Test
    fun simpleInheritance() {
        val name = "temp"
        val df = listOf(Data(name)).toDataFrame(maxDepth = 1)

        df["name"][0] shouldBe name
    }

    @Test
    fun `should convert iterables of primitive arrays to DataFrame with value column`() {
        val intArrays = listOf(intArrayOf(1, 2, 3), intArrayOf(4, 5, 6))
        intArrays.toDataFrame() shouldBe dataFrameOf("value")(*intArrays.toTypedArray())

        val doubleArrays = listOf(doubleArrayOf(1.1, 2.2), doubleArrayOf(3.3, 4.4))
        doubleArrays.toDataFrame() shouldBe dataFrameOf("value")(*doubleArrays.toTypedArray())

        val booleanArrays = listOf(booleanArrayOf(true, false), booleanArrayOf(false, true))
        booleanArrays.toDataFrame() shouldBe dataFrameOf("value")(*booleanArrays.toTypedArray())
    }

    @Test
    fun `should convert iterables of built-in primitive types to DataFrame with value column`() {
        val bytes: List<Byte?> = listOf(1, 2, null)
        bytes.toDataFrame() shouldBe dataFrameOf("value")(*bytes.toTypedArray())

        val shorts: List<Short?> = listOf(10, 20, null)
        shorts.toDataFrame() shouldBe dataFrameOf("value")(*shorts.toTypedArray())

        val ints: List<Int?> = listOf(100, 200, null)
        ints.toDataFrame() shouldBe dataFrameOf("value")(*ints.toTypedArray())

        val longs: List<Long?> = listOf(1000L, 2000L, null)
        longs.toDataFrame() shouldBe dataFrameOf("value")(*longs.toTypedArray())

        val floats: List<Float?> = listOf(1.1f, 2.2f, null)
        floats.toDataFrame() shouldBe dataFrameOf("value")(*floats.toTypedArray())

        val doubles: List<Double?> = listOf(1.1, 2.2, null)
        doubles.toDataFrame() shouldBe dataFrameOf("value")(*doubles.toTypedArray())

        val booleans: List<Boolean?> = listOf(true, false, null)
        booleans.toDataFrame() shouldBe dataFrameOf("value")(*booleans.toTypedArray())

        val chars: List<Char?> = listOf('A', 'B', null)
        chars.toDataFrame() shouldBe dataFrameOf("value")(*chars.toTypedArray())

        val strings: List<String?> = listOf("hello", "world", null)
        strings.toDataFrame() shouldBe dataFrameOf("value")(*strings.toTypedArray())
    }

    @Test
    fun `should convert iterables of unsigned types to DataFrame with value column`() {
        val ubytes: List<UByte?> = listOf(1u, 2u, null)
        ubytes.toDataFrame() shouldBe dataFrameOf("value")(*ubytes.toTypedArray())

        val ushorts: List<UShort?> = listOf(100u, 200u, null)
        ushorts.toDataFrame() shouldBe dataFrameOf("value")(*ushorts.toTypedArray())

        val uints: List<UInt?> = listOf(1000u, 2000u, null)
        uints.toDataFrame() shouldBe dataFrameOf("value")(*uints.toTypedArray())

        val ulongs: List<ULong?> = listOf(10000u, 20000u, null)
        ulongs.toDataFrame() shouldBe dataFrameOf("value")(*ulongs.toTypedArray())
    }

    @Test
    fun `should convert iterables of BigDecimal and BigInteger to DataFrame with value column`() {
        val bigDecimals: List<BigDecimal?> = listOf(BigDecimal("1.1"), BigDecimal("2.2"), null)
        bigDecimals.toDataFrame() shouldBe dataFrameOf("value")(*bigDecimals.toTypedArray())

        val bigIntegers: List<BigInteger?> = listOf(BigInteger("100"), BigInteger("200"), null)
        bigIntegers.toDataFrame() shouldBe dataFrameOf("value")(*bigIntegers.toTypedArray())
    }

    @Test
    fun `should convert iterables of java time types to DataFrame with value column`() {
        val localDates: List<java.time.LocalDate?> = listOf(java.time.LocalDate.of(2024, 2, 28), null)
        localDates.toDataFrame() shouldBe dataFrameOf("value")(*localDates.toTypedArray())

        val localDateTimes: List<java.time.LocalDateTime?> =
            listOf(java.time.LocalDateTime.of(2024, 2, 28, 14, 30), null)
        localDateTimes.toDataFrame() shouldBe dataFrameOf("value")(*localDateTimes.toTypedArray())

        val localTimes: List<java.time.LocalTime?> = listOf(java.time.LocalTime.of(14, 30), null)
        localTimes.toDataFrame() shouldBe dataFrameOf("value")(*localTimes.toTypedArray())

        val instants: List<java.time.Instant?> = listOf(java.time.Instant.parse("2024-02-28T14:30:00Z"), null)
        instants.toDataFrame() shouldBe dataFrameOf("value")(*instants.toTypedArray())

        val durations: List<java.time.Duration?> = listOf(java.time.Duration.ofHours(2), null)
        durations.toDataFrame() shouldBe dataFrameOf("value")(*durations.toTypedArray())

        val temporals: List<Temporal?> = listOf(
            java.time.LocalDate.of(2024, 2, 28),
            java.time.LocalDateTime.of(2024, 2, 28, 14, 30),
            null,
        )
        temporals.toDataFrame() shouldBe dataFrameOf("value")(*temporals.toTypedArray())
    }

    @Test
    fun `should convert iterables of kotlinx datetime types to DataFrame with value column`() {
        val localDates: List<LocalDate?> = listOf(LocalDate(2024, 2, 28), null)
        localDates.toDataFrame() shouldBe dataFrameOf("value")(*localDates.toTypedArray())

        val localDateTimes: List<LocalDateTime?> = listOf(LocalDateTime(2024, 2, 28, 14, 30, 0), null)
        localDateTimes.toDataFrame() shouldBe dataFrameOf("value")(*localDateTimes.toTypedArray())

        val instants: List<Instant?> = listOf(Instant.parse("2024-02-28T14:30:00Z"), null)
        instants.toDataFrame() shouldBe dataFrameOf("value")(*instants.toTypedArray())

        val timeZones: List<TimeZone?> = listOf(TimeZone.of("UTC"), TimeZone.of("Europe/Moscow"), null)
        timeZones.toDataFrame() shouldBe dataFrameOf("value")(*timeZones.toTypedArray())

        val months: List<Month?> = listOf(Month.JANUARY, Month.FEBRUARY, null)
        months.toDataFrame() shouldBe dataFrameOf("value")(*months.toTypedArray())

        val daysOfWeek: List<DayOfWeek?> = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, null)
        daysOfWeek.toDataFrame() shouldBe dataFrameOf("value")(*daysOfWeek.toTypedArray())

        val dateTimePeriods: List<DateTimePeriod?> = listOf(DateTimePeriod(years = 1, months = 2), null)
        dateTimePeriods.toDataFrame().convert("value") { it.toString() } shouldBe
            dataFrameOf("value")("P1Y2M", "null")

        val dateTimeUnits: List<DateTimeUnit?> = listOf(DateTimeUnit.MonthBased(3), DateTimeUnit.DayBased(7), null)
        dateTimeUnits.toDataFrame()
            .convert("value") { it.toString().trim() } shouldBe
            dataFrameOf("value")("QUARTER", "WEEK", "null")
    }

    enum class TestEnum { VALUE_ONE, VALUE_TWO }

    @Test
    fun `should convert iterables of Enum to DataFrame with value column`() {
        val enums: List<TestEnum?> = listOf(TestEnum.VALUE_ONE, TestEnum.VALUE_TWO, null)
        enums.toDataFrame() shouldBe dataFrameOf("value")(*enums.toTypedArray())
    }

    @Test
    fun `should convert iterables of non-JSON Map to DataFrame with value column`() {
        val maps: List<Map<*, *>?> = listOf(mapOf(1 to null, 2 to "val"), mapOf(3 to 1, 4 to true), null)
        val df = maps.toDataFrame()
        df.columnNames() shouldBe listOf("value")
        df["value"].toList() shouldBe maps
    }

    @Test
    fun `should convert iterables of maps representing rows to DataFrame with value columns`() {
        val maps: Iterable<Map<String, *>> = listOf(mapOf("a" to 1, "b" to true), mapOf("c" to 2, "d" to false))
        val df = maps.toDataFrame()
        df["a"][0] shouldBe 1
        df["b"][0] shouldBe true
        df["c"][1] shouldBe 2
        df["d"][1] shouldBe false
        df.columns().all { it.type().isMarkedNullable } shouldBe true
        df["a"].type() shouldBe typeOf<Int?>()
    }

    class NoPublicPropsClass(private val a: Int, private val b: String)

    @Test
    fun `should convert class with no public properties to DataFrame with value column`() {
        val objs: List<NoPublicPropsClass> = listOf(NoPublicPropsClass(1, "a"), NoPublicPropsClass(2, "b"))
        objs.toDataFrame() shouldBe dataFrameOf("value")(*objs.toTypedArray())
    }

    interface Animal {
        fun say(): String
    }

    class Dog(val name: String) : Animal {
        override fun say() = "bark"
    }

    class Cat(val name: String) : Animal {
        override fun say() = "meow"
    }

    @Test
    fun `should convert list of type with no properties to DataFrame with value column`() {
        val animals: List<Animal> = listOf(Dog("dog"), Cat("cat"))
        animals.toDataFrame() shouldBe dataFrameOf("value")(*animals.toTypedArray())
    }

    // nullable field here - no generated unwrapping code
    @JvmInline
    internal value class Speed(val kmh: Number?)

    internal class PathSegment(val id: String, val speedLimit: Speed? = null)

    @Test
    fun valueClassNullableField() {
        val segments = listOf(PathSegment("foo", Speed(2.3)), PathSegment("bar"))

        val df = segments.toDataFrame()
        df["speedLimit"].values() shouldBe listOf(Speed(2.3), null)
    }

    @Test
    fun valueClassNullableField1() {
        val segments = listOf(PathSegment("foo", Speed(2.3)), PathSegment("bar", Speed(null)))

        val df = segments.toDataFrame()
        df["speedLimit"].values() shouldBe listOf(Speed(2.3), Speed(null))
    }

    @JvmInline
    internal value class Speed1(val kmh: Number)

    internal class PathSegment1(val id: String, val speedLimit: Speed1? = null)

    @Test
    fun valueClass() {
        val segments = listOf(PathSegment1("foo", Speed1(2.3)), PathSegment1("bar"))

        val df = segments.toDataFrame()
        df["speedLimit"].values() shouldBe listOf(Speed1(2.3), null)
    }

    @Test
    fun testKPropertyGet() {
        val segment = PathSegment("bar")
        val result = PathSegment::speedLimit.call(segment)
        result shouldBe null
    }

    fun call(kProperty0: KProperty<*>, obj: Any) = kProperty0.call(obj)

    @Test
    fun testKPropertyCallLibrary() {
        val segment = PathSegment1("bar")
        val result = call(PathSegment1::speedLimit, segment)
        // Sudden result! I cannot create this value, so toString.
        // In the test above you can see decompiled code that "fixes" this strange wrapping
        result.toString() shouldBe "Speed1(kmh=null)"
    }

    private class PrivateClass(val a: Int)

    @Test
    fun `convert private class with public members`() {
        listOf(PrivateClass(1)).toDataFrame() shouldBe dataFrameOf("a")(1)
    }

    class KotlinPojo {

        private var a: Int = 0
        private var b: String = ""

        constructor(b: String, a: Int) {
            this.a = a
            this.b = b
        }

        fun getA(): Int = a

        fun setA(a: Int) {
            this.a = a
        }

        fun getB(): String = b

        fun setB(b: String) {
            this.b = b
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is KotlinPojo) return false

            if (a != other.a) return false
            if (b != other.b) return false

            return true
        }

        override fun hashCode(): Int {
            var result = a
            result = 31 * result + b.hashCode()
            return result
        }

        override fun toString(): String = "FakePojo(a=$a, b='$b')"
    }

    @Test
    fun `convert POJO to DF`() {
        // even though the names b, a, follow the constructor order
        listOf(KotlinPojo("bb", 1)).toDataFrame() shouldBe dataFrameOf("b", "a")("bb", 1)

        // cannot read java constructor parameter names with reflection, so sort lexicographically
        listOf(JavaPojo(2.0, null, "bb", 1)).toDataFrame() shouldBe
            dataFrameOf(
                DataColumn.createValueColumn("a", listOf(1), typeOf<Int>()),
                DataColumn.createValueColumn("b", listOf("bb"), typeOf<String>()),
                DataColumn.createValueColumn("c", listOf(null), typeOf<Int?>()),
                DataColumn.createValueColumn("d", listOf(2.0), typeOf<Number>()),
            )

        listOf(KotlinPojo("bb", 1)).toDataFrame { properties(KotlinPojo::getA) } shouldBe
            dataFrameOf("a")(1)
        listOf(KotlinPojo("bb", 1)).toDataFrame { properties(KotlinPojo::getB) } shouldBe
            dataFrameOf("b")("bb")

        listOf(JavaPojo(2.0, 3, "bb", 1)).toDataFrame {
            properties(JavaPojo::getA)
        } shouldBe dataFrameOf("a")(1)

        listOf(JavaPojo(2.0, 3, "bb", 1)).toDataFrame {
            properties(JavaPojo::getB)
        } shouldBe dataFrameOf("b")("bb")
    }

    data class Arrays(val a: IntArray, val b: Array<Int>, val c: Array<Int?>)

    @Test
    fun `arrays in to DF`() {
        val df = listOf(
            Arrays(intArrayOf(1, 2), arrayOf(3, 4), arrayOf(5, null)),
        ).toDataFrame(maxDepth = Int.MAX_VALUE)

        df.schema() shouldBe dataFrameOf(
            DataColumn.createValueColumn("a", listOf(intArrayOf(1, 2)), typeOf<IntArray>()),
            DataColumn.createValueColumn("b", listOf(arrayOf(3, 4)), typeOf<Array<Int>>()),
            DataColumn.createValueColumn("c", listOf(arrayOf(5, null)), typeOf<Array<Int?>>()),
        ).schema()
    }

    @DataSchema
    data class Person(
        val firstName: String,
        val lastName: String,
        val age: Int,
        val city: String?,
    ) : DataRowSchema

    @DataSchema
    data class Group(val id: String, val participants: List<Person>) : DataRowSchema

    @Test
    fun `deeply convert data schema and list of data schema`() {
        val participants1 = listOf(
            Person("Alice", "Cooper", 15, "London"),
            Person("Bob", "Dylan", 45, "Dubai"),
        )
        val participants2 = listOf(
            Person("Charlie", "Daniels", 20, "Moscow"),
            Person("Charlie", "Chaplin", 40, "Milan"),
        )
        val df = dataFrameOf(
            Group("1", participants1),
            Group("2", participants2),
        )
        shouldNotThrowAny {
            df.participants[0].firstName
            df.participants[0].city
        }
    }

    @Test
    fun toDataFrameColumn() {
        val files = listOf(File("data.csv"))
        val df = files.toDataFrame(columnName = "files")
        df["files"][0] shouldBe File("data.csv")
    }

    class MyEmptyDeclaration

    class TestItem(val name: String, val containingDeclaration: MyEmptyDeclaration, val test: Int)

    @Test
    fun `preserve empty interface consistency`() {
        val df = listOf(MyEmptyDeclaration(), MyEmptyDeclaration()).toDataFrame()
        df["value"].type() shouldBe typeOf<MyEmptyDeclaration>()
    }

    @Test
    fun `preserve nested empty interface consistency`() {
        val df = List(10) {
            TestItem(
                "Test1",
                MyEmptyDeclaration(),
                123,
            )
        }.toDataFrame(maxDepth = 2)

        df["containingDeclaration"].type() shouldBe typeOf<MyEmptyDeclaration>()
    }

    @Test
    fun `preserve value type consistency`() {
        val list = listOf(mapOf("a" to 1))
        val df = list.toDataFrame(maxDepth = 1)
        df["value"].type() shouldBe typeOf<Map<String, Int>>()
    }

    class MapContainer(val map: Map<String, Int>)

    @Test
    fun `preserve nested value type consistency`() {
        val list = listOf(MapContainer(mapOf("a" to 1)))
        val df = list.toDataFrame(maxDepth = 2)
        df["map"].type() shouldBe typeOf<Map<String, Int>>()
    }

    @Test
    fun `parsing row-major lines into structured dataframe`() {
        // I think finding data in such format will be rare, so we need an optional header parameter.
        val lines = buildList {
            addAll(listOf("stamp", "header", "data"))
            repeat(33) { row ->
                add("stamp $row")
                add("header $row")
                add("data $row")
            }
        }

        val df = lines.chunked(3).toDataFrame(header = null)

        df.columnNames() shouldBe listOf("stamp", "header", "data")
        df.columnTypes() shouldBe listOf(typeOf<String>(), typeOf<String>(), typeOf<String>())
        df.rowsCount() shouldBe 33
        df[0].values() shouldBe listOf("stamp 0", "header 0", "data 0")
    }

    @Test
    fun `parsing srt lines into structured dataframe`() {
        // *.srt subtitle file format
        val lines = buildList {
            repeat(33) { row ->
                add("stamp $row")
                add("header $row")
                add("data $row")
                add("\n")
            }
        }

        val df = lines.chunked(4).map { it.dropLast(1) }.toDataFrame(header = listOf("stamp", "header", "data"))

        df.columnNames() shouldBe listOf("stamp", "header", "data")
        df.columnTypes() shouldBe listOf(typeOf<String>(), typeOf<String>(), typeOf<String>())
        df.rowsCount() shouldBe 33
        df[0].values() shouldBe listOf("stamp 0", "header 0", "data 0")

        // Different approach. I think the dropLast one is better
        lines.chunked(4)
            .toDataFrame(header = listOf("stamp", "header", "data", "whitespace"))
            .remove("whitespace") shouldBe df
    }

    @Test
    fun `parsing column-major lines into structured dataframe`() {
        val lines = buildList {
            repeat(4) { col ->
                repeat(5) { row ->
                    add("data$col $row")
                }
                add("\n")
            }
        }

        val header = List(4) { "col $it" }
        val df = lines
            .chunked(6)
            .map { it.dropLast(1) }
            .toDataFrame(header = header, containsColumns = true)
        df.columnNames() shouldBe header
        df.columnTypes() shouldBe List(4) { typeOf<String>() }
        df["col 0"].values() shouldBe listOf("data0 0", "data0 1", "data0 2", "data0 3", "data0 4")
    }

    @Test
    fun `parsing column-major lines with header into structured dataframe`() {
        val lines = buildList {
            repeat(4) { col ->
                add("col $col")
                repeat(5) { row ->
                    add("data$col $row")
                }
                add("\n")
            }
        }

        val header = List(4) { "col $it" }
        val df = lines
            .chunked(7)
            .map { it.dropLast(1) }
            .toDataFrame(header = null, containsColumns = true)
        df.columnNames() shouldBe header
        df.columnTypes() shouldBe List(4) { typeOf<String>() }
        df["col 0"].values() shouldBe listOf("data0 0", "data0 1", "data0 2", "data0 3", "data0 4")
    }

    @Test
    fun `toDataFrameFromPairs groups columns by path and makes duplicate top-level names unique`() {
        val c1 = DataColumn.createValueColumn("ignored1", listOf(1, 2), typeOf<Int>())
        val c2 = DataColumn.createValueColumn("ignored2", listOf(3, 4), typeOf<Int>())
        val pairs: List<Pair<ColumnPath, DataColumn<Int>>> = listOf(
            ColumnPath("a") to c1,
            ColumnPath("a") to c2,
            pathOf("b", "x") to c1,
            pathOf("b", "y") to c2,
            ColumnPath("b") to c1,
            pathOf("c", "d", "x") to c2,
        )
        val df = pairs.toDataFrameFromPairs<Unit>()

        df.columnNames() shouldBe listOf("a", "a1", "b", "b1", "c")
        df["a"].kind shouldBe ColumnKind.Value
        df["a1"].kind shouldBe ColumnKind.Value
        df["b"].kind shouldBe ColumnKind.Group
        df["b1"].kind shouldBe ColumnKind.Value
        df["c"].kind shouldBe ColumnKind.Group

        df["a"].toList() shouldBe listOf(1, 2)
        df["a1"].toList() shouldBe listOf(3, 4)
        df["b1"].toList() shouldBe listOf(1, 2)

        val group = df["b"].asColumnGroup()
        group.columnNames() shouldBe listOf("x", "y")
        group["x"].toList() shouldBe listOf(1, 2)
        group["y"].toList() shouldBe listOf(3, 4)

        // a three-segment path nests one group per segment except the last, which names the column
        val d = df["c"].asColumnGroup()["d"]
        d.kind shouldBe ColumnKind.Group
        d.asColumnGroup()["x"].toList() shouldBe listOf(3, 4)
    }

    @Test
    fun `toDataFrameFromPairs renames a group that comes after a column with the same name`() {
        val c1 = DataColumn.createValueColumn("ignored1", listOf(1, 2), typeOf<Int>())
        val c2 = DataColumn.createValueColumn("ignored2", listOf(3, 4), typeOf<Int>())
        val pairs: List<Pair<ColumnPath, DataColumn<Int>>> = listOf(
            ColumnPath("b") to c1,
            pathOf("b", "x") to c2,
        )
        val df = pairs.toDataFrameFromPairs<Unit>()

        df.columnNames() shouldBe listOf("b", "b1")
        df["b"].kind shouldBe ColumnKind.Value
        df["b"].toList() shouldBe listOf(1, 2)
        df["b1"].kind shouldBe ColumnKind.Group
        df["b1"].asColumnGroup()["x"].toList() shouldBe listOf(3, 4)
    }

    @Test
    fun `toDataFrameFromPairs makes duplicate names unique inside groups too`() {
        val c1 = DataColumn.createValueColumn("ignored1", listOf(1, 2), typeOf<Int>())
        val pairs: List<Pair<ColumnPath, DataColumn<Int>>> = listOf(
            pathOf("g", "x") to c1,
            pathOf("g", "x") to c1,
        )
        val df = pairs.toDataFrameFromPairs<Unit>()

        df.columnNames() shouldBe listOf("g")
        val g = df["g"].asColumnGroup()
        g.columnNames() shouldBe listOf("x", "x1")
        g["x"].toList() shouldBe listOf(1, 2)
        g["x1"].toList() shouldBe listOf(1, 2)
    }

    @Test
    fun `toDataFrameFromPairs from String to Iterable infers value column types`() {
        val pairs = listOf(
            "a" to listOf(1, 2),
            "b" to listOf("x", "y"),
        )
        val df = pairs.toDataFrameFromPairs()

        df.columnNames() shouldBe listOf("a", "b")
        df["a"].type() shouldBe typeOf<Int>()
        df["b"].type() shouldBe typeOf<String>()
        df["a"].toList() shouldBe listOf(1, 2)
        df["b"].toList() shouldBe listOf("x", "y")
    }

    @Test
    fun `toDataFrameFromPairs from ColumnPath to Iterable nests column groups`() {
        val pairs = listOf(
            pathOf("g", "x") to listOf(1, 2),
            ColumnPath("top") to listOf("a", "b"),
        )
        val df = pairs.toDataFrameFromPairs()

        df.columnNames() shouldBe listOf("g", "top")
        df["g"].kind shouldBe ColumnKind.Group
        df["top"].kind shouldBe ColumnKind.Value
        df["g"].asColumnGroup()["x"].toList() shouldBe listOf(1, 2)
        df["top"].toList() shouldBe listOf("a", "b")
    }

    data class Level3(val z: Int)

    data class Level2(val y: Int, val level3: Level3)

    data class Level1(val x: Int, val level2: Level2)

    @Test
    fun `maxDepth limits how deep object properties are expanded`() {
        val list = listOf(Level1(1, Level2(2, Level3(3))))

        val df0 = list.toDataFrame(maxDepth = 0)
        df0["level2"].kind shouldBe ColumnKind.Value

        val df1 = list.toDataFrame(maxDepth = 1)
        df1["level2"].kind shouldBe ColumnKind.Group
        val level2 = df1["level2"].asColumnGroup()
        level2.columnNames() shouldBe listOf("y", "level3")
        level2["level3"].kind shouldBe ColumnKind.Value

        val df2 = list.toDataFrame(maxDepth = 2)
        val level3 = df2["level2"].asColumnGroup()["level3"]
        level3.kind shouldBe ColumnKind.Group
        level3.asColumnGroup()["z"].toList() shouldBe listOf(3)
    }

    data class ListItem(val z: Int)

    data class ListHolder(val items: List<ListItem>)

    @Test
    fun `lists of objects become frame columns only when maxDepth reaches them`() {
        val list = listOf(ListHolder(listOf(ListItem(1), ListItem(2))))

        val df0 = list.toDataFrame(maxDepth = 0)
        df0["items"].kind shouldBe ColumnKind.Value
        df0["items"].type() shouldBe typeOf<List<ListItem>>()

        val df1 = list.toDataFrame(maxDepth = 1)
        df1["items"].kind shouldBe ColumnKind.Frame
        val frame = df1["items"][0] as DataFrame<*>
        frame.columnNames() shouldBe listOf("z")
        frame["z"].toList() shouldBe listOf(1, 2)
    }

    @Test
    fun `rows of the same DataFrame keep their new order when converted back to a DataFrame`() {
        val df = dataFrameOf("a")(1, 2)
        val rows: List<DataRow<*>> = listOf(df[1], df[0])
        val restored = rows.toDataFrame()
        restored["a"].toList() shouldBe listOf(2, 1)
    }

    @Test
    fun `rows from different DataFrames are stacked in list order`() {
        val df1 = dataFrameOf("a")(1, 2)
        val df2 = dataFrameOf("a")(3)
        val rows: List<DataRow<*>> = listOf(df1[0], df2[0])
        val res = rows.toDataFrame()
        res["a"].toList() shouldBe listOf(1, 3)
    }

    @Test
    fun `rows from DataFrames with different columns union the columns and fill gaps with nulls`() {
        val df1 = dataFrameOf("a")(1)
        val df2 = dataFrameOf("b")(5)
        val rows: List<DataRow<*>> = listOf(df1[0], df2[0])
        val res = rows.toDataFrame()
        res.columnNames() shouldBe listOf("a", "b")
        res["a"].toList() shouldBe listOf(1, null)
        res["b"].toList() shouldBe listOf(null, 5)
    }

    @Test
    fun `map of column names to values produces one column per entry`() {
        val map: Map<String, Iterable<Any?>> = mapOf(
            "name" to listOf("Alice", "Bob"),
            "age" to listOf(15, 20),
        )
        val df = map.toDataFrame()
        df.columnNames() shouldBe listOf("name", "age")
        df["name"].toList() shouldBe listOf("Alice", "Bob")
        df["age"].toList() shouldBe listOf(15, 20)
    }

    @Test
    fun `map of ColumnPath to values nests column groups for paths longer than one`() {
        val map: Map<ColumnPath, Iterable<Any?>> = mapOf(
            pathOf("g", "x") to listOf(1, 2),
            ColumnPath("top") to listOf("a", "b"),
        )
        val df = map.toDataFrame()
        df.columnNames() shouldBe listOf("g", "top")
        df["g"].kind shouldBe ColumnKind.Group
        df["g"].asColumnGroup()["x"].toList() shouldBe listOf(1, 2)
        df["top"].toList() shouldBe listOf("a", "b")
    }

    @Test
    fun `iterable of maps with different keys unions the keys and fills missing values with nulls`() {
        val maps: List<Map<String, Any?>> = listOf(
            mapOf("a" to 1, "shared" to "x"),
            mapOf("b" to 2, "shared" to "y"),
        )
        val df = maps.toDataFrame()
        df.columnNames() shouldBe listOf("a", "shared", "b")
        df["a"].toList() shouldBe listOf(1, null)
        df["b"].toList() shouldBe listOf(null, 2)
        df["shared"].toList() shouldBe listOf("x", "y")
    }

    @Test
    fun `should convert iterables of object arrays to DataFrame with value column`() {
        val arrays: List<Array<Int>> = listOf(arrayOf(1, 2), arrayOf(3, 4))
        val df = arrays.toDataFrame()
        df.columnNames() shouldBe listOf("value")
        df["value"].type() shouldBe typeOf<Array<Int>>()
        df["value"].toList() shouldBe arrays
    }

    @Test
    fun `empty iterable of maps converts to an empty DataFrame`() {
        val df = emptyList<Map<String, Any?>>().toDataFrame()
        df.columnsCount() shouldBe 0
        df.rowsCount() shouldBe 0
    }

    data class Excluded(val y: Int)

    data class ExcludedHolder(val excluded: Excluded, val z: Int)

    data class ExcludeRoot(
        val x: Int,
        val excluded: Excluded,
        val list: List<Excluded>,
        val holder: ExcludedHolder,
    )

    @Test
    fun `exclude of a class skips properties of exactly that type at any depth but not lists of it`() {
        val root = ExcludeRoot(1, Excluded(2), listOf(Excluded(3)), ExcludedHolder(Excluded(4), 5))
        val df = listOf(root).toDataFrame {
            properties(maxDepth = 2) { exclude(Excluded::class) }
        }

        // the `excluded` property is skipped, the `List<Excluded>` one is not
        df.columnNames() shouldBe listOf("x", "list", "holder")
        df["list"].kind shouldBe ColumnKind.Frame
        (df["list"][0] as DataFrame<*>)["y"].toList() shouldBe listOf(3)
        // one level deeper the property of the excluded type is skipped as well
        df["holder"].asColumnGroup().columnNames() shouldBe listOf("z")
    }

    open class ExcludedBase(val y: Int)

    class ExcludedSub(y: Int) : ExcludedBase(y)

    data class ExcludedSubHolder(val sub: ExcludedSub)

    @Test
    fun `exclude of a class keeps a property typed as its subclass`() {
        val df = listOf(ExcludedSubHolder(ExcludedSub(1))).toDataFrame {
            properties(maxDepth = 2) { exclude(ExcludedBase::class) }
        }

        df.columnNames() shouldBe listOf("sub")
        df["sub"].asColumnGroup()["y"].toList() shouldBe listOf(1)
    }

    @Test
    fun `iterable of columns with duplicate names throws DuplicateColumnNamesException`() {
        val columns: List<BaseColumn<*>> = listOf(columnOf(1, 2).named("a"), columnOf(3, 4).named("a"))
        shouldThrow<DuplicateColumnNamesException> { columns.toDataFrame() }
    }

    @Test
    fun `iterable of columns of different sizes throws UnequalColumnSizesException`() {
        val columns: List<BaseColumn<*>> = listOf(columnOf(1, 2).named("a"), columnOf(3, 4, 5).named("b"))
        shouldThrow<UnequalColumnSizesException> { columns.toDataFrame() }
    }

    @Test
    fun `iterable of columns names a column with an empty name untitled`() {
        val columns: List<BaseColumn<*>> = listOf(columnOf(1, 2).named("a"), columnOf(3, 4))
        columns.toDataFrame().columnNames() shouldBe listOf("a", "untitled")
    }

    @Test
    fun `toDataFrameFromPairs throws UnequalColumnSizesException for columns of different sizes`() {
        val columns: List<Pair<ColumnPath, BaseColumn<*>>> = listOf(
            pathOf("a") to columnOf(1, 2),
            pathOf("b") to columnOf(1, 2, 3),
        )
        shouldThrow<UnequalColumnSizesException> { columns.toDataFrameFromPairs<Unit>() }

        val pathsToValues = listOf(pathOf("a") to listOf(1, 2), pathOf("b") to listOf(1, 2, 3))
        shouldThrow<UnequalColumnSizesException> { pathsToValues.toDataFrameFromPairs() }

        val namesToValues = listOf("a" to listOf(1, 2), "b" to listOf(1, 2, 3))
        shouldThrow<UnequalColumnSizesException> { namesToValues.toDataFrameFromPairs() }
    }

    @Test
    fun `toDataFrameFromPairs names a column with an empty name in the path untitled`() {
        listOf(pathOf("") to listOf(1, 2)).toDataFrameFromPairs().columnNames() shouldBe listOf("untitled")
        listOf("" to listOf(1, 2)).toDataFrameFromPairs().columnNames() shouldBe listOf("untitled")

        val nested = listOf(
            pathOf("person", "") to listOf(1, 2),
            pathOf("person", "age") to listOf(30, 40),
        ).toDataFrameFromPairs()
        nested["person"].asColumnGroup().columnNames() shouldBe listOf("untitled", "age")
    }

    @Test
    fun `maps of columns with different numbers of values throw UnequalColumnSizesException`() {
        val byName: Map<String, Iterable<Any?>> = mapOf("a" to listOf(1, 2), "b" to listOf(1, 2, 3))
        shouldThrow<UnequalColumnSizesException> { byName.toDataFrame() }

        val byPath: Map<ColumnPath, Iterable<Any?>> = mapOf(
            pathOf("a") to listOf(1, 2),
            pathOf("g", "b") to listOf(1, 2, 3),
        )
        shouldThrow<UnequalColumnSizesException> { byPath.toDataFrame() }
    }

    @Test
    fun `expr creates a column with an empty name that into puts under a name or at a path`() {
        var exprName: String? = null
        val df = listOf(1, 2).toDataFrame {
            val column = expr { it * 10 }
            exprName = column.name()
            column into "tens"
            expr { it + 1 } into pathOf("g", "next")
        }

        exprName shouldBe ""
        df.columnNames() shouldBe listOf("tens", "g")
        df["tens"].toList() shouldBe listOf(10, 20)
        df["g"].asColumnGroup()["next"].toList() shouldBe listOf(2, 3)
    }
}
