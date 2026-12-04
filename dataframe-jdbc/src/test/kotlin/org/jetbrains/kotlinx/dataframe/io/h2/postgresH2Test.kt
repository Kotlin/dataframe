package org.jetbrains.kotlinx.dataframe.io.h2

import io.kotest.matchers.shouldBe
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.annotations.DataSchema
import org.jetbrains.kotlinx.dataframe.api.add
import org.jetbrains.kotlinx.dataframe.api.cast
import org.jetbrains.kotlinx.dataframe.api.filter
import org.jetbrains.kotlinx.dataframe.api.select
import org.jetbrains.kotlinx.dataframe.io.aliasesNameColumns
import org.jetbrains.kotlinx.dataframe.io.db.PostgreSql
import org.jetbrains.kotlinx.dataframe.io.db.TableColumnMetadata
import org.jetbrains.kotlinx.dataframe.io.inferNullability
import org.jetbrains.kotlinx.dataframe.io.readAllSqlTables
import org.jetbrains.kotlinx.dataframe.io.readSqlQuery
import org.jetbrains.kotlinx.dataframe.io.readSqlTable
import org.jetbrains.kotlinx.dataframe.schema.ColumnSchema
import org.jetbrains.kotlinx.dataframe.schema.DataFrameSchema
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Test
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.sql.Time
import java.sql.Types
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.util.Date
import java.util.UUID
import kotlin.reflect.typeOf
import kotlin.time.Instant
import kotlin.uuid.Uuid

private const val URL =
    "jdbc:h2:mem:test3;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH"

@DataSchema
interface Table1 {
    val id: Int
    val bigintcol: Long
    val smallintcol: Int
    val bigserialcol: Long
    val booleancol: Boolean
    val byteacol: ByteArray
    val charactercol: String
    val characterncol: String
    val charcol: String
    val datecol: Date
    val doublecol: Double
    val integercol: Int
    val jsoncol: String? // no such column in the table yet: read as nulls
    val jsonbcol: String? // no such column in the table yet: read as nulls
}

@DataSchema
interface Table2 {
    val id: Int
    val moneycol: BigDecimal
    val numericcol: BigDecimal
    val realcol: Float
    val smallintcol: Int
    val serialcol: Int
    val textcol: String?
    val timecol: Time
    val timewithzonecol: OffsetTime
    val timestampcol: Instant
    val timestampwithzonecol: OffsetDateTime
    val uuidcol: Uuid
}

@DataSchema
interface ViewTable {
    val id: Int
    val bigintcol: Long
    val textcol: String?
}

class PostgresH2Test {
    companion object {
        private lateinit var connection: Connection

        @BeforeClass
        @JvmStatic
        fun setUpClass() {
            connection = DriverManager.getConnection(URL)

            @Language("SQL")
            val createTableStatement =
                """
                CREATE TABLE IF NOT EXISTS table1 (
                    id serial PRIMARY KEY,
                    bigintCol bigint not null,
                    smallintCol smallint not null,
                    bigserialCol bigserial not null,
                    booleanCol boolean not null,
                    byteaCol bytea not null,
                    characterCol character not null,
                    characterNCol character(10) not null,
                    charCol char not null,
                    dateCol date not null,
                    doubleCol double precision not null,
                    integerCol integer,
                    intArrayCol integer array,
                    doubleArrayCol double precision array,
                    dateArrayCol date array,
                    textArrayCol text array,
                    booleanArrayCol boolean array
                )
                """.trimIndent()

            connection.createStatement().execute(createTableStatement.trimIndent())

            @Language("SQL")
            val createTableQuery =
                """
                CREATE TABLE IF NOT EXISTS table2 (
                    id serial PRIMARY KEY,
                    moneyCol money not null,
                    numericCol numeric not null,
                    realCol real not null,
                    smallintCol smallint not null,
                    serialCol serial not null,
                    textCol text,
                    timeCol time not null,
                    timeWithZoneCol time with time zone not null,
                    timestampCol timestamp not null,
                    timestampWithZoneCol timestamp with time zone not null,
                    uuidCol uuid not null
                )
                """.trimIndent()

            connection.createStatement().execute(createTableQuery.trimIndent())

            // Table with STRUCT/ROW column to verify JDBC Types.STRUCT handling
            @Language("SQL")
            val createTableWithStruct =
                """
                CREATE TABLE IF NOT EXISTS table3 (
                    id serial PRIMARY KEY,
                    structCol ROW(a INT, b VARCHAR(10)) not null
                )
                """.trimIndent()

            connection.createStatement().execute(createTableWithStruct)

            @Language("SQL")
            val insertData1 =
                """
                INSERT INTO table1 (
                    bigintCol, smallintCol, bigserialCol,  booleanCol, 
                    byteaCol, characterCol, characterNCol, charCol, 
                    dateCol, doubleCol, 
                    integerCol, intArrayCol,
                    doubleArrayCol, dateArrayCol, textArrayCol, booleanArrayCol
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()

            @Language("SQL")
            val insertData2 =
                """
                INSERT INTO table2 (
                    moneyCol, numericCol, 
                    realCol, smallintCol, 
                    serialCol, textCol, timeCol, 
                    timeWithZoneCol, timestampCol, timestampWithZoneCol, 
                    uuidCol
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()

            val intArray = connection.createArrayOf("INTEGER", arrayOf(1, 2, 3))
            val doubleArray = connection.createArrayOf("DOUBLE", arrayOf(1.1, 2.2, 3.3))
            val dateArray = connection.createArrayOf(
                "DATE",
                arrayOf(java.sql.Date.valueOf("2023-08-01"), java.sql.Date.valueOf("2023-08-02")),
            )
            val textArray = connection.createArrayOf("TEXT", arrayOf("Hello", "World"))
            val booleanArray = connection.createArrayOf("BOOLEAN", arrayOf(true, false, true))

            connection.prepareStatement(insertData1).use { st ->
                // Insert data into table1
                for (i in 1..3) {
                    st.setLong(1, i * 1000L)
                    st.setShort(2, 11.toShort())
                    st.setLong(3, 1000000000L + i)
                    st.setBoolean(4, i % 2 == 1)
                    st.setBytes(5, byteArrayOf(1, 2, 3))
                    st.setString(6, "A")
                    st.setString(7, "Hello")
                    st.setString(8, "A")
                    st.setDate(9, java.sql.Date.valueOf("2023-08-01"))
                    st.setDouble(10, 12.34)
                    st.setInt(11, 12345 * i)
                    st.setArray(12, intArray)
                    st.setArray(13, doubleArray)
                    st.setArray(14, dateArray)
                    st.setArray(15, textArray)
                    st.setArray(16, booleanArray)
                    st.executeUpdate()
                }
            }

            connection.prepareStatement(insertData2).use { st ->
                // Insert data into table2
                for (i in 1..3) {
                    st.setBigDecimal(1, BigDecimal("123.45"))
                    st.setBigDecimal(2, BigDecimal("12.34"))
                    st.setFloat(3, 12.34f)
                    st.setInt(4, 1000 + i)
                    st.setInt(5, 1000000 + i)
                    st.setString(6, null)
                    st.setTime(7, java.sql.Time.valueOf("12:34:56"))
                    st.setTimestamp(8, java.sql.Timestamp(System.currentTimeMillis()))
                    st.setTimestamp(9, java.sql.Timestamp(System.currentTimeMillis()))
                    st.setTimestamp(10, java.sql.Timestamp(System.currentTimeMillis()))
                    st.setObject(11, UUID.randomUUID(), java.sql.Types.OTHER)
                    st.executeUpdate()
                }
            }

            // Insert data into table3 with ROW/STRUCT literals
            @Language("SQL")
            val insertStructs =
                """
                INSERT INTO table3 (structCol) VALUES
                (ROW(1, 'X')),
                (ROW(2, 'Y')),
                (ROW(3, 'Z'))
                """.trimIndent()
            connection.createStatement().execute(insertStructs)
        }

        @AfterClass
        @JvmStatic
        fun tearDownClass() {
            try {
                connection.close()
            } catch (e: SQLException) {
                e.printStackTrace()
            }
        }
    }

    @Test
    fun `read from tables`() {
        val tableName1 = "table1"
        val df1 = DataFrame.readSqlTable(connection, tableName1).cast<Table1>(verify = true)
        val result = df1.filter { "id"<Int>() == 1 }

        result[0][0] shouldBe 1
        result[0][8] shouldBe "A"
        result[0][12] shouldBe arrayOf(1, 2, 3)
        result[0][13] shouldBe arrayOf(1.1, 2.2, 3.3)
        result[0][14] shouldBe arrayOf(java.sql.Date.valueOf("2023-08-01"), java.sql.Date.valueOf("2023-08-02"))
        result[0][15] shouldBe arrayOf("Hello", "World")
        result[0][16] shouldBe arrayOf(true, false, true)

        val schema = DataFrameSchema.readSqlTable(connection, tableName1)
        schema.columns["id"]!!.type shouldBe typeOf<Int>()
        schema.columns["integercol"]!!.type shouldBe typeOf<Int?>()
        schema.columns["smallintcol"]!!.type shouldBe typeOf<Int>()
        schema.columns["intarraycol"]!!.type.classifier shouldBe kotlin.Array::class
        schema.columns["doublearraycol"]!!.type.classifier shouldBe kotlin.Array::class
        schema.columns["datearraycol"]!!.type.classifier shouldBe kotlin.Array::class
        schema.columns["textarraycol"]!!.type.classifier shouldBe kotlin.Array::class
        schema.columns["booleanarraycol"]!!.type.classifier shouldBe kotlin.Array::class

        val tableName2 = "table2"
        val df2 = DataFrame.readSqlTable(connection, tableName2).cast<Table2>(verify = true)
        val result2 = df2.filter { "id"<Int>() == 1 }
        result2[0][4] shouldBe 1001

        val schema2 = DataFrameSchema.readSqlTable(connection, tableName2)
        schema2.columns["id"]!!.type shouldBe typeOf<Int>()
        schema2.columns["textcol"]!!.type shouldBe typeOf<String?>()
    }

    @Test
    fun `read from sql query`() {
        @Language("SQL")
        val sqlQuery =
            """
            SELECT
                t1.id,
                t1.bigintCol,
                t2.textCol
            FROM table1 t1
            JOIN table2 t2 ON t1.id = t2.id
            """.trimIndent()

        val df = DataFrame.readSqlQuery(connection, sqlQuery = sqlQuery).cast<ViewTable>(verify = true)
        val result = df.filter { "id"<Int>() == 1 }
        result[0][2] shouldBe null

        val schema = DataFrameSchema.readSqlQuery(connection, sqlQuery = sqlQuery)
        schema.columns["id"]!!.type shouldBe typeOf<Int>()
        schema.columns["bigintcol"]!!.type shouldBe typeOf<Long>()
        schema.columns["textcol"]!!.type shouldBe typeOf<String?>()
    }

    @Test
    fun `read from all tables`() {
        val dataframes = DataFrame.readAllSqlTables(connection).values.toList()

        val table1Df = dataframes[0].cast<Table1>(verify = true)

        table1Df.rowsCount() shouldBe 3
        table1Df.filter { "integercol"<Int?>()?.let { it > 12345 } ?: false }.rowsCount() shouldBe 2
        table1Df[0][1] shouldBe 1000L
        table1Df[0][2] shouldBe 11

        val table2Df = dataframes[1].cast<Table2>(verify = true)

        table2Df.rowsCount() shouldBe 3
        table2Df.filter {
            "realcol"<Float?>() == 12.34f
        }.rowsCount() shouldBe 3
        table2Df[0][4] shouldBe 1001
    }

    @Test
    fun `read composite column from table`() {
        val tableName3 = "table3"
        val df3 = DataFrame.readSqlTable(connection, tableName3)

        // Validate row count
        df3.rowsCount() shouldBe 3

        // Validate schema type stays as Any for STRUCT (no special mapping yet)
        val schema3 = DataFrameSchema.readSqlTable(connection, tableName3)
        schema3.columns["structcol"]!!.type shouldBe typeOf<Any>()
    }

    @Test
    fun `read columns of different types to check type mapping`() {
        val tableName1 = "table1"
        val df1 = DataFrame.readSqlTable(connection, tableName1).cast<Table1>(verify = true)
        val result = df1.select("smallintcol")
            .add("smallintcol2") { "smallintcol"<Int?>() }
        result[0][1] shouldBe 11

        val result1 = df1.select("bigserialcol")
            .add("bigserialcol2") { "bigserialcol"<Long>() }
        result1[0][1] shouldBe 1000000001L

        val result2 = df1.select("doublecol")
            .add("doublecol2") { "doublecol"<Double>() }
        result2[0][1] shouldBe 12.34

        val tableName2 = "table2"
        val df2 = DataFrame.readSqlTable(connection, tableName2).cast<Table2>(verify = true)

        val result4 = df2.select("numericcol")
            .add("numericcol2") { "numericcol"<BigDecimal>() }
        result4[0][1] shouldBe BigDecimal("12.34")

        val result5 = df2.select("realcol")
            .add("realcol2") { "realcol"<Float>() }
        result5[0][1] shouldBe 12.34f

        val result8 = df2.select("serialcol")
            .add("serialcol2") { "serialcol"<Int>() }
        result8[0][1] shouldBe 1000001

        val schema = DataFrameSchema.readSqlTable(connection, tableName1)
        schema.columns["smallintcol"]!!.type shouldBe typeOf<Int>()
        schema.columns["bigserialcol"]!!.type shouldBe typeOf<Long>()
        schema.columns["doublecol"]!!.type shouldBe typeOf<Double>()

        val schema1 = DataFrameSchema.readSqlTable(connection, tableName2)
        schema1.columns["numericcol"]!!.type shouldBe typeOf<BigDecimal>()
        schema1.columns["realcol"]!!.type shouldBe typeOf<Float>()
        schema1.columns["serialcol"]!!.type shouldBe typeOf<Int>()
    }

    @Test
    fun `infer nullability`() {
        inferNullability(connection)
    }

    @Test
    fun `an SQL alias names the column`() {
        aliasesNameColumns(connection)
    }

    @Test
    fun `JSON column is read as ByteArray, not as the PostgreSQL text form`() {
        try {
            connection.createStatement().use { st ->
                st.execute("DROP TABLE IF EXISTS json_type")
                st.execute("CREATE TABLE json_type(jsonCol JSON)")
                st.execute("""INSERT INTO json_type VALUES (JSON '{"k":1}')""")
            }

            val df = DataFrame.readSqlTable(connection, "json_type")

            df["jsoncol"].type() shouldBe typeOf<ByteArray>()
            (df["jsoncol"][0] as ByteArray).toString(Charsets.UTF_8) shouldBe """{"k":1}"""
        } finally {
            connection.createStatement().use { st -> st.execute("DROP TABLE IF EXISTS json_type") }
        }
    }

    @Test
    fun `NULL values in SQL ARRAY column preserve row alignment`() {
        try {
            connection.createStatement().use { st ->
                st.execute("DROP TABLE IF EXISTS nullable_arrays")
                st.execute("CREATE TABLE nullable_arrays(id INT, ia INT ARRAY, all_null INT ARRAY)")
                st.execute(
                    "INSERT INTO nullable_arrays VALUES " +
                        "(1, ARRAY[1, 2], NULL), (2, NULL, NULL), (3, ARRAY[3], NULL)",
                )
            }

            val df = DataFrame.readSqlTable(connection, "nullable_arrays")

            df.rowsCount() shouldBe 3
            df["ia"].type() shouldBe typeOf<Array<*>?>()
            df["ia"][0] shouldBe arrayOf(1, 2)
            df["ia"][1] shouldBe null
            df["ia"][2] shouldBe arrayOf(3)
            df["all_null"].type() shouldBe typeOf<Array<*>?>()
            df["all_null"][0] shouldBe null
            df["all_null"][1] shouldBe null
            df["all_null"][2] shouldBe null

            val dfNoInfer = DataFrame.readSqlTable(connection, "nullable_arrays", inferNullability = false)
            dfNoInfer.rowsCount() shouldBe 3
            dfNoInfer["ia"].type() shouldBe typeOf<Array<*>?>()
            dfNoInfer["ia"][1] shouldBe null
        } finally {
            connection.createStatement().use { st -> st.execute("DROP TABLE IF EXISTS nullable_arrays") }
        }
    }

    @Test
    fun `NULL values in typed SQL ARRAY column preserve row alignment`() {
        fun sqlArrayOf(values: Array<Int>): java.sql.Array =
            Proxy.newProxyInstance(
                java.sql.Array::class.java.classLoader,
                arrayOf(java.sql.Array::class.java),
            ) { _, method, _ ->
                if (method.name == "getArray") values else null
            } as java.sql.Array

        val metadata = TableColumnMetadata(
            name = "ia",
            sqlTypeName = "_int4",
            jdbcType = Types.ARRAY,
            size = Int.MAX_VALUE,
            javaClassName = "java.sql.Array",
            isNullable = true,
        )
        val column = PostgreSql.buildDataColumn<Any?, Array<*>?>(
            name = "ia",
            values = listOf(sqlArrayOf(arrayOf(1, 2)), null, sqlArrayOf(arrayOf(3))),
            tableColumnMetadata = metadata,
            targetColumnSchema = ColumnSchema.Value(typeOf<Array<*>?>()),
            inferNullability = true,
        )

        column.size() shouldBe 3
        column.type() shouldBe typeOf<Array<*>?>()
        column[0] shouldBe arrayOf(1, 2)
        column[1] shouldBe null
        column[2] shouldBe arrayOf(3)
    }

    @Test
    fun `readSqlQuery should execute a WITH clause and return results`() {
        try {
            // Step 1: Create a temporary table
            @Language("SQL")
            val createTableQuery =
                """
                CREATE TABLE employees (
                    id INT PRIMARY KEY,
                    name VARCHAR(100),
                    salary DOUBLE
                )
                """.trimIndent()
            connection.createStatement().execute(createTableQuery)

            // Step 2: Insert data into the table
            @Language("SQL")
            val insertDataQuery =
                """
                INSERT INTO employees (id, name, salary) VALUES 
                (1, 'Alice', 60000.0),
                (2, 'Bob', 50000.0),
                (3, 'Charlie', 70000.0)
                """.trimIndent()

            connection.createStatement().execute(insertDataQuery)

            // Step 3: Execute the query with a WITH clause
            @Language("SQL")
            val queryWithClause =
                """
                WITH high_earners AS (
                    SELECT name, salary 
                    FROM employees 
                    WHERE salary > 55000.0
                )
                SELECT * FROM high_earners
                """.trimIndent()

            val resultDataFrame = DataFrame.readSqlQuery(connection, queryWithClause)

            // Step 4: Validate the results
            resultDataFrame.rowsCount() shouldBe 2
            resultDataFrame[0][0] shouldBe "Alice"
            resultDataFrame[1][0] shouldBe "Charlie"
        } finally {
            // Step 5: Clean up the temporary table
            @Language("SQL")
            val dropTableQuery = "DROP TABLE IF EXISTS employees"
            connection.createStatement().execute(dropTableQuery)
        }
    }
}
