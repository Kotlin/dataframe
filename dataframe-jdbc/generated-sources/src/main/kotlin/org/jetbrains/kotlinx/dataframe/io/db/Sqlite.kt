package org.jetbrains.kotlinx.dataframe.io.db

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinLocalDateTime
import kotlinx.datetime.toKotlinLocalTime
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.io.DbConnectionConfig
import org.sqlite.SQLiteConfig
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.sql.Types
import java.time.ZoneOffset
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf
import kotlin.time.Instant
import kotlin.time.toKotlinInstant
import java.time.LocalDate as JavaLocalDate
import java.time.LocalDateTime as JavaLocalDateTime
import java.time.LocalTime as JavaLocalTime

/**
 * A user-provided converter from an SQLite declared column type name to
 * the [<code>DataFrame</code>][DataFrame] column type and a lambda that converts each stored value.
 *
 * The type parameter [<code>T</code>][T] (and [<code>expectedType</code>][expectedType] — this type as [<code>KType</code>][KType]) is the **storage-class type** of the column
 * — the actual class of
 * values returned by [<code>java.sql.ResultSet.getObject</code>][ResultSet.getObject] for that column.
 * Used as a result of [<code>DbType.getExpectedJdbcType</code>][DbType.getExpectedJdbcType].
 * The Xerial SQLite JDBC driver's `getObject(int)` returns exactly one of the following, chosen
 * from the runtime storage class of the value (not the declared column type):
 *
 *  - [<code>java.lang.Integer</code>][java.lang.Integer] ([<code>Int</code>][Int]) — `INTEGER` values that fit in `Int` (`-2^31 .. 2^31 - 1`)
 *  - [<code>java.lang.Long</code>][java.lang.Long] ([<code>Long</code>][Long]) — `INTEGER` values outside `Int` range
 *  - [<code>java.lang.Double</code>][java.lang.Double] ([<code>Double</code>][Double]) — `REAL` values
 *  - [<code>java.lang.String</code>][java.lang.String] ([<code>String</code>][String]) — `TEXT` values
 *  - `byte[]` ([<code>ByteArray</code>][ByteArray]) — `BLOB` values
 *  - `null` — NULL
 *
 * The driver never produces any other type — in particular, declared `DATE` / `TIME` / `TIMESTAMP` /
 * `BOOLEAN` columns still surface as one of the six types above, not as their Java-time / Boolean
 * equivalent.
 *
 * The type parameter [<code>R</code>][R] (and [<code>resultingType</code>][resultingType] — this type as [<code>KType</code>][KType]) is the **resulting type** of the column
 * after applying [<code>convert</code>][convert].
 * Used as a result of [<code>DbType.getPreprocessedValueType</code>][DbType.getPreprocessedValueType].
 *
 * ### Example
 * ```kotlin
 * val format = LocalDateTime.Format {
 *     year(); char('-'); monthNumber(); char('-'); day()
 *     char(' ')
 *     hour(); char(':'); minute(); char(':'); second()
 *     chars(" UTC")
 * }
 *
 * val sqlite = Sqlite.withCustomConverters {
 *     // Parse a custom text representation into Instant.
 *     forType("MY_DATETIME") { raw: String? ->
 *         raw?.let { LocalDateTime.parse(it, format).toInstant(TimeZone.UTC) }
 *     }
 *
 *     // Explicitly treat values columns with of `LONGVARCHAR` type as nullable strings.
 *     // This is necessary because SQLite type affinity assigns those columns the `NUMERIC`
 *     // base type, causing DataFrame to expect integer values.
 *     // No conversion is performed; only the expected value type is specified.
 *     forType<String?>("LONGVARCHAR")
 *
 *     // Override conversion for a specific "time" column.
 *     // Column-specific converters take precedence over type-specific converters.
 *     forColumn("time") { raw: String -> raw.toDouble() }
 * }
 *
 * val df = DataFrame.readSqlTable(connection, "events", dbType = sqlite)
 * ```
 */
public data class SqliteCustomTypeConverter<T, R>(
    val expectedType: KType,
    val resultingType: KType,
    val convert: (rawValue: T) -> R,
)

/**
 * DSL builder collected by [<code>Sqlite.withCustomConverters</code>][Sqlite.withCustomConverters]. Register converters via
 * [<code>forType</code>][forType] (matches by declared SQL type name) or [<code>forColumn</code>][forColumn] (matches by column name;
 * takes precedence over [<code>forType</code>][forType]).
 *
 * Two overloads are available for each column or type converter:
 *  - **Converter form** — `forType<T, R>(name) { raw -> ... }` / `forColumn<T, R>(name) { raw -> ... }`.
 *    Accepts a lambda that converts each raw stored value; the [column's type][org.jetbrains.kotlinx.dataframe.DataColumn.type] is derived from
 *    the reified `R` via `typeOf<R>()`.
 *  - **Identity form** — `forType<T>(name)` / `forColumn<T>(name)`. Same shape but with no
 *    conversion — values pass through as `T`. Handy when SQLite's
 *    [type affinity](https://www.sqlite.org/datatype3.html#type_affinity) misclassifies a
 *    declared type and the built-in mapping picks the wrong Kotlin type.
 *
 * ### Example
 * ```kotlin
 * val format = LocalDateTime.Format {
 *     year(); char('-'); monthNumber(); char('-'); day()
 *     char(' ')
 *     hour(); char(':'); minute(); char(':'); second()
 *     chars(" UTC")
 * }
 *
 * val sqlite = Sqlite.withCustomConverters {
 *     // Parse a custom text representation into Instant.
 *     forType("MY_DATETIME") { raw: String? ->
 *         raw?.let { LocalDateTime.parse(it, format).toInstant(TimeZone.UTC) }
 *     }
 *
 *     // Explicitly treat values columns with of `LONGVARCHAR` type as nullable strings.
 *     // This is necessary because SQLite type affinity assigns those columns the `NUMERIC`
 *     // base type, causing DataFrame to expect integer values.
 *     // No conversion is performed; only the expected value type is specified.
 *     forType<String?>("LONGVARCHAR")
 *
 *     // Override conversion for a specific "time" column.
 *     // Column-specific converters take precedence over type-specific converters.
 *     forColumn("time") { raw: String -> raw.toDouble() }
 * }
 *
 * val df = DataFrame.readSqlTable(connection, "events", dbType = sqlite)
 * ```
 */
public class SqliteCustomConvertersBuilder
    @PublishedApi
    internal constructor() {
        @PublishedApi
        internal val typeMappings: MutableMap<String, SqliteCustomTypeConverter<*, *>> = mutableMapOf()

        @PublishedApi
        internal val columnMappings: MutableMap<String, SqliteCustomTypeConverter<*, *>> = mutableMapOf()

        /**
         * Register a converter for every column with the given declared SQL type name.
         *
         * @param T the storage class of the raw stored value ([<code>String</code>][String], [<code>Int</code>][Int], [<code>Long</code>][Long], [<code>Double</code>][Double],
         *    or [ByteArray]  or their nullable variants).
         * @param R the target Kotlin type for the resulting DataFrame column. Resolved via
         *   `typeOf<R>()` — must be a non-abstract type reachable by reflection.
         *
         * @param [sqlTypeName] name of the declared SQL type (as written in `CREATE TABLE`).
         * @param [convert] lambda to convert the raw stored value to the target Kotlin type.
         */
        public inline fun <reified T, reified R> forType(sqlTypeName: String, crossinline convert: (T) -> R) {
            val mapping: SqliteCustomTypeConverter<T, R> = SqliteCustomTypeConverter(
                expectedType = typeOf<T>(),
                resultingType = typeOf<R>(),
                convert = { raw -> convert(raw) },
            )
            typeMappings[sqlTypeName] = mapping
        }

        /**
         * Register an **identity converter** for every column with the given declared SQL type name:
         * values pass through unchanged, but the [<code>DataFrame</code>][DataFrame] [<code>column type</code>][org.jetbrains.kotlinx.dataframe.DataColumn.type]
         * is fixed to `T` (resolved via `typeOf<T>()`).
         *
         * Useful when SQLite's [type affinity](https://www.sqlite.org/datatype3.html#type_affinity)
         * misclassifies your column and the built-in mapping resolves the wrong Kotlin type. Example:
         * a column declared `MY_ID` has NUMERIC affinity (no `INT`/`CHAR`/`BLOB`/`REAL`/`FLOA`/`DOUB`
         * substring), so SQLite will happily convert `'42'` to an integer on insert; declaring
         * `forType<String>("MY_ID")` pins the column to `String` regardless.
         *
         * @param T the target Kotlin type for the resulting DataFrame column — must be one of the
         *   storage-class types the driver actually returns ([<code>String</code>][String], [<code>Int</code>][Int], [<code>Long</code>][Long], [<code>Double</code>][Double],
         *   or [<code>ByteArray</code>][ByteArray] or their nullable variants).
         *
         * ### Example
         * ```
         * Sqlite.withCustomConverters {
         *     forType<String?>("LONGVARCHAR")   // read as `String?` even though affinity says NUMERIC
         *     forType<ByteArray?>("BINARY_ID")  // read as raw bytes
         * }
         * ```
         */
        public inline fun <reified T> forType(sqlTypeName: String) {
            val kType = typeOf<T>()
            val mapping: SqliteCustomTypeConverter<T, T> = SqliteCustomTypeConverter(
                expectedType = kType,
                resultingType = kType,
                convert = { raw -> raw },
            )
            typeMappings[sqlTypeName] = mapping
        }

        /**
         * Register a converter for a specific column by name. Column-name overrides take
         * precedence over type-name overrides registered via [<code>forType</code>][forType].
         *
         * @param T the storage class of the raw stored value.
         * @param R the target Kotlin type for the resulting DataFrame column.
         */
        public inline fun <reified T, reified R> forColumn(columnName: String, crossinline convert: (T) -> R) {
            val mapping: SqliteCustomTypeConverter<T, R> = SqliteCustomTypeConverter(
                expectedType = typeOf<T>(),
                resultingType = typeOf<R>(),
                convert = { raw -> convert(raw) },
            )
            columnMappings[columnName] = mapping
        }

        /**
         * Register an **identity converter** for a specific column by name: values pass through
         * unchanged, but the DataFrame column type is fixed to `T` (resolved via `typeOf<T>()`).
         * Column-name overrides take precedence over type-name overrides.
         *
         * Useful for a single column whose declared SQL type is misleading — either because SQLite's
         * type affinity picks the wrong bucket or because you want a stricter type than the shared
         * declared type would give.
         *
         * @param T the target Kotlin type for the resulting DataFrame column — must be one of the
         *   storage-class types the driver actually returns ([<code>String</code>][String], [<code>Int</code>][Int], [<code>Long</code>][Long], [<code>Double</code>][Double],
         *   or [<code>ByteArray</code>][ByteArray] or their nullable variants).
         *
         * ### Example
         * ```
         * Sqlite.withCustomConverters {
         *     forColumn<String>("uuid")      // treat the `uuid` column as raw text
         *     forColumn<ByteArray?>("payload")
         * }
         * ```
         */
        public inline fun <reified T> forColumn(columnName: String) {
            val kType = typeOf<T>()
            val mapping: SqliteCustomTypeConverter<T, T> = SqliteCustomTypeConverter(
                expectedType = kType,
                resultingType = kType,
                convert = { raw -> raw },
            )
            columnMappings[columnName] = mapping
        }
    }

// TODO make constructor private? #1797.

/**
 * Represents the Sqlite database type.
 *
 * This class provides methods to convert data from a [<code>ResultSet</code>][ResultSet] to the appropriate type for
 * [Sqlite](https://sqlite.org/),
 * and to generate the corresponding [<code>DataFrame</code>][DataFrame] schema.
 *
 * Two levels of custom overrides are supported, with the following resolution order (first match
 * wins):
 *  1. [<code>customColumnsMap</code>][customColumnsMap] — keyed by the **column name**. Use this to override a specific column,
 *     regardless of its declared type.
 *  2. [<code>customTypesMap</code>][customTypesMap] — keyed by the declared **SQL type name** (as written in `CREATE TABLE`).
 *     Use this to override every column that shares a declared type.
 *  3. The built-in SQLite conversion for BOOLEAN, DATE, DATETIME, TIME, TIMESTAMP, DECIMAL,
 *     NUMERIC and INT.
 *     **This conversion is also applied to declared types that contain one of these names as a
 *     substring**. So every column with SQLite's `INTEGER` affinity (`INT`, `INTEGER`, `TINYINT`,
 *     `BIGINT`, …) is read as [Long]. A `REAL` or `TEXT` value stored in such a column is not
 *     converted: reading the table throws.
 *  4. The base `DbType` mapping.
 */
public class Sqlite(
    public val customTypesMap: Map<String, SqliteCustomTypeConverter<*, *>> = emptyMap(),
    public val customColumnsMap: Map<String, SqliteCustomTypeConverter<*, *>> = emptyMap(),
) : AdvancedDbType("sqlite") {
    override val driverClassName: String
        get() = "org.sqlite.JDBC"

    private val customColumnsConverterCache = mutableMapOf<String, AnyJdbcToDataFrameConverter>()

    // override AdvancedDbType converter for columns with custom converters
    override fun getConverter(tableColumnMetadata: TableColumnMetadata): AnyJdbcToDataFrameConverter {
        val columnName = tableColumnMetadata.name
        return if (columnName in customColumnsMap) {
            customColumnsConverterCache.getOrPut(columnName) {
                generateConverter(tableColumnMetadata)
            }
        } else {
            super.getConverter(tableColumnMetadata)
        }
    }

    /**
     * Delegate all unexpected column type handling to the default [<code>DbType</code>][DbType]
     */
    private val fallback: DbType = object : DbType("sqlite") {
        override val driverClassName: String get() = "org.sqlite.JDBC"

        override fun isSystemTable(tableMetadata: TableMetadata): Boolean = false

        override fun buildTableMetadata(tables: ResultSet): TableMetadata = TableMetadata("", null, null)
    }

    // SQLite is dynamically typed with only five storage classes (NULL, INTEGER, REAL, TEXT, BLOB).
    // The declared column type is a hint (type affinity), so a column declared DATE/DATETIME/
    // TIMESTAMP/DECIMAL/NUMERIC can actually hold a String, Integer, or Double at runtime.
    //
    // - For DATE / DATETIME / TIME / TIMESTAMP we detect the declared type by name (Xerial changes
    //   the reported `jdbcType` based on the stored value's storage class — e.g. a DATE column
    //   with a REAL value is reported as `Types.FLOAT`) and return an idiomatic Kotlin date-time
    //   type (`kotlinx.datetime.LocalDate` / `LocalDateTime` / `LocalTime` / `kotlin.time.Instant`).
    //   The raw storage value is converted eagerly in the [DbResultSetReader].
    // - For BOOLEAN/BIT — Xerial reports `Types.BOOLEAN` metadata but `getObject` returns Integer;
    //   we convert to `Boolean` via `convertToBoolean`.
    // - For DECIMAL/NUMERIC — no canonical numeric type; we trust the driver-reported class.
    // - For everything else, we delegate to the base [DbType] mapping end-to-end.
    override fun generateConverter(tableColumnMetadata: TableColumnMetadata): AnyJdbcToDataFrameConverter {
        val nullable = tableColumnMetadata.isNullable
        val declaredUpper = tableColumnMetadata.sqlTypeName.uppercase()

        val expectedKType = javaClassNameToKType(tableColumnMetadata.javaClassName, nullable)

        // 1) Custom mapping. Column-name override beats type-name override.
        customMappingFor(tableColumnMetadata)?.let { converter ->
            @Suppress("UNCHECKED_CAST")
            val convert = converter.convert as (Any?) -> Any?
            return jdbcToDfConverterFor<Any?>(
                converter.expectedType,
            ).withPreprocessor(preprocessedValueType = converter.resultingType) {
                convert(it)
            }
        }

        // 2) Date/time affinity by declared type name substring (matters more than jdbcType —
        //    Xerial derives that from the actual storage class and flips it to FLOAT/INTEGER
        //    when the stored value is a Julian day / Unix seconds).
        when {
            "DATETIME" in declaredUpper ->
                return jdbcToDfConverterFor<Any?>(expectedKType)
                    .withPreprocessor {
                        convertToLocalDateTime(it, tableColumnMetadata)
                    }

            "TIMESTAMP" in declaredUpper ->
                return jdbcToDfConverterFor<Any?>(expectedKType)
                    .withPreprocessor {
                        convertToInstant(it, tableColumnMetadata)
                    }

            "DATE" in declaredUpper ->
                return jdbcToDfConverterFor<Any?>(expectedKType)
                    .withPreprocessor {
                        convertToLocalDate(it, tableColumnMetadata)
                    }

            "TIME" in declaredUpper ->
                return jdbcToDfConverterFor<Any?>(expectedKType)
                    .withPreprocessor {
                        convertToLocalTime(it, tableColumnMetadata)
                    }
        }

        // 3) BOOLEAN / BIT — SQLite has no boolean storage class. Xerial reports `Types.BOOLEAN`
        //    metadata but `getObject` returns Integer (0/1). Convert explicitly.
        //    Also catch other columns (TEXT, REAL) that contain Boolean in String/Double format
        if (
            tableColumnMetadata.jdbcType == Types.BOOLEAN ||
            tableColumnMetadata.jdbcType == Types.BIT ||
            "BOOL" in declaredUpper || "BIT" in declaredUpper
        ) {
            return jdbcToDfConverterFor<Any?>(expectedKType)
                .withPreprocessor {
                    convertToBoolean(it, tableColumnMetadata)
                }
        }

        // 4) DECIMAL / NUMERIC — trust the driver-reported class of the stored value.
        when (tableColumnMetadata.jdbcType) {
            Types.DECIMAL, Types.NUMERIC -> return jdbcToDfConverterFor<Any>(expectedKType)
        }

        // 5) CLOB — stored as String.
        if ("CLOB" in declaredUpper) {
            return jdbcToDfConverterFor<String>(expectedKType)
        }

        // 6) INTEGER affinity — SQLite stores every integer as a 64-bit value, whatever width the
        //    declared type names, so the column is `Long`. Detected by the declared type name, by
        //    SQLite's own affinity rule: Xerial reports both `javaClassName` and `jdbcType` from the
        //    storage class of the first row, so a column whose first row is NULL or does not fit in
        //    an Integer would otherwise be declared differently from the rows that follow (see #2087).
        //    A REAL or TEXT value cannot become a `Long` without losing data, so it fails instead.
        if ("INT" in declaredUpper) {
            return jdbcToDfConverterFor<Any>(nullable)
                .withPreprocessor { convertToLong(it, tableColumnMetadata) }
        }

        // 7) Fallback — delegate to the base [DbType] end-to-end pipeline.
        return fallbackConverter(tableColumnMetadata)
    }

    /**
     * Builds a converter that mirrors the base [<code>DbType</code>][DbType] pipeline end-to-end for this column using [<code>fallback</code>][fallback].
     */
    private fun fallbackConverter(meta: TableColumnMetadata): AnyJdbcToDataFrameConverter {
        val expectedJdbcTypeBase = fallback.getExpectedJdbcType(meta)
        val preprocessedValueType = fallback.getPreprocessedValueType(meta, expectedJdbcTypeBase)
        return jdbcToDfConverterFor<Any?>(
            expectedJdbcTypeBase,
        ).withPreprocessor<Any?, Any?>(
            preprocessedValueType,
            valuePreprocessor = {
                fallback.preprocessValue(it, meta, expectedJdbcTypeBase, preprocessedValueType)
            },
        )
    }

    /**
     * Resolves the effective custom mapping for a column: by-name takes precedence over by-type.
     * The returned mapping is cast so the converter accepts `Any?` — at runtime the user's
     * declared `T` is erased and the raw value is passed straight through.
     */
    @Suppress("UNCHECKED_CAST")
    private fun customMappingFor(
        tableColumnMetadata: TableColumnMetadata,
    ): SqliteCustomTypeConverter<out Any?, out Any?>? =
        (
            customColumnsMap[tableColumnMetadata.name]
                ?: customTypesMap[tableColumnMetadata.sqlTypeName]
        )

    // Xerial only can return one of these (or java.lang.Object)
    private fun javaClassNameToKType(className: String, nullable: Boolean): KType =
        when (className) {
            "java.lang.String" -> typeOf<String>()
            "java.lang.Integer" -> typeOf<Int>()
            "java.lang.Long" -> typeOf<Long>()
            "java.lang.Double" -> typeOf<Double>()
            "[B" -> typeOf<ByteArray>()
            else -> typeOf<Any>()
        }.withNullability(nullable)

    private fun convertToBoolean(value: Any?, meta: TableColumnMetadata): Boolean? =
        when (value) {
            null -> null

            // SQLite convention: booleans are stored as INTEGER (0/1). Any non-zero → true.
            is Int -> value != 0

            is Long -> value != 0L

            // Some users may store booleans as REAL. Any non-zero → true.
            is Double -> value != 0.0

            is String -> when (value.trim().lowercase()) {
                "true", "1", "yes", "y", "t" -> true
                "false", "0", "no", "n", "f" -> false
                else -> parseFailure(value, "Boolean", meta)
            }

            else -> unsupportedConversion(value, "Boolean", meta)
        }

    private fun convertToLong(value: Any?, meta: TableColumnMetadata): Long? =
        when (value) {
            null -> null
            is Int -> value.toLong()
            is Long -> value
            else -> unsupportedConversion(value, "Long", meta)
        }

    private fun convertToInstant(value: Any?, meta: TableColumnMetadata): Instant? =
        when (value) {
            null -> null

            // SQLite convention: INTEGER = Unix seconds since 1970-01-01 UTC.
            is Int -> Instant.fromEpochSeconds(value.toLong())

            is Long -> Instant.fromEpochSeconds(value)

            // SQLite convention: REAL = Julian day (days since -4713-11-24 12:00 UTC).
            is Double -> julianDayToInstant(value)

            is String -> parseStringAsInstant(value, meta)

            else -> unsupportedConversion(value, "kotlin.time.Instant", meta)
        }

    private fun convertToLocalDate(value: Any?, meta: TableColumnMetadata): LocalDate? =
        when (value) {
            null -> null

            is Int -> instantToLocalDate(Instant.fromEpochSeconds(value.toLong()))

            is Long -> instantToLocalDate(Instant.fromEpochSeconds(value))

            // SQLite convention: REAL = Julian day (days since -4713-11-24 12:00 UTC).
            is Double -> instantToLocalDate(julianDayToInstant(value))

            is String -> parseStringAsLocalDate(value, meta)

            else -> unsupportedConversion(value, "kotlinx.datetime.LocalDate", meta)
        }

    private fun convertToLocalDateTime(value: Any?, meta: TableColumnMetadata): LocalDateTime? =
        when (value) {
            null -> null
            is Int -> instantToLocalDateTime(Instant.fromEpochSeconds(value.toLong()))
            is Long -> instantToLocalDateTime(Instant.fromEpochSeconds(value))
            is Double -> instantToLocalDateTime(julianDayToInstant(value))
            is String -> parseStringAsLocalDateTime(value, meta)
            else -> unsupportedConversion(value, "kotlinx.datetime.LocalDateTime", meta)
        }

    private fun convertToLocalTime(value: Any?, meta: TableColumnMetadata): LocalTime? =
        when (value) {
            null -> null

            // Interpret INTEGER as seconds since midnight.
            is Int -> JavaLocalTime.ofSecondOfDay(value.toLong()).toKotlinLocalTime()

            is Long -> JavaLocalTime.ofSecondOfDay(value).toKotlinLocalTime()

            // Fractional part is ignored
            is Double -> JavaLocalTime.ofSecondOfDay(value.toLong()).toKotlinLocalTime()

            is String -> parseStringAsLocalTime(value, meta)

            else -> unsupportedConversion(value, "kotlinx.datetime.LocalTime", meta)
        }

    @Suppress("RETURN_VALUE_NOT_USED")
    private fun parseStringAsInstant(s: String, meta: TableColumnMetadata): Instant {
        // Try, in order: full ISO instant, LocalDateTime (T or space separator), LocalDate.
        runCatching { return Instant.parse(s) }
        val normalised = s.replace(' ', 'T')
        runCatching {
            return JavaLocalDateTime.parse(normalised).toInstant(ZoneOffset.UTC).toKotlinInstant()
        }
        runCatching {
            return JavaLocalDate.parse(s).atStartOfDay(ZoneOffset.UTC).toInstant().toKotlinInstant()
        }
        parseFailure(s, "an ISO 8601 date/time", meta)
    }

    @Suppress("RETURN_VALUE_NOT_USED")
    private fun parseStringAsLocalDate(s: String, meta: TableColumnMetadata): LocalDate {
        runCatching { return JavaLocalDate.parse(s).toKotlinLocalDate() }
        // Also accept full date-time / instant strings — truncate to the date portion.
        runCatching { return instantToLocalDate(parseStringAsInstant(s, meta)) }
        parseFailure(s, "an ISO 8601 date", meta)
    }

    @Suppress("RETURN_VALUE_NOT_USED")
    private fun parseStringAsLocalDateTime(s: String, meta: TableColumnMetadata): LocalDateTime {
        val normalised = s.replace(' ', 'T')
        runCatching { return JavaLocalDateTime.parse(normalised).toKotlinLocalDateTime() }
        runCatching { return JavaLocalDate.parse(s).atStartOfDay().toKotlinLocalDateTime() }
        // As a last resort, accept ISO instant strings and convert to LocalDateTime at UTC.
        runCatching { return instantToLocalDateTime(Instant.parse(s)) }
        parseFailure(s, "an ISO 8601 date-time", meta)
    }

    @Suppress("RETURN_VALUE_NOT_USED")
    private fun parseStringAsLocalTime(s: String, meta: TableColumnMetadata): LocalTime {
        runCatching { return JavaLocalTime.parse(s).toKotlinLocalTime() }
        parseFailure(s, "an ISO 8601 time", meta)
    }

    private fun instantToLocalDate(instant: Instant): LocalDate =
        java.time.Instant.ofEpochSecond(instant.epochSeconds)
            .atZone(ZoneOffset.UTC)
            .toLocalDate()
            .toKotlinLocalDate()

    private fun instantToLocalDateTime(instant: Instant): LocalDateTime =
        java.time.Instant.ofEpochSecond(instant.epochSeconds)
            .atZone(ZoneOffset.UTC)
            .toLocalDateTime()
            .toKotlinLocalDateTime()

    private fun julianDayToInstant(julianDay: Double): Instant {
        // Round instead of truncate — Double arithmetic on (julianDay - JD_UNIX) * SECONDS_PER_DAY
        // can produce values like `1689897600.9999999…` for an exact second boundary, which
        // `.toLong()` would truncate down to the previous second.
        val epochSeconds = kotlin.math.round((julianDay - JULIAN_DAY_UNIX_EPOCH) * SECONDS_PER_DAY).toLong()
        return Instant.fromEpochSeconds(epochSeconds)
    }

    private fun unsupportedConversion(value: Any?, target: String, meta: TableColumnMetadata): Nothing =
        conversionError(
            "cannot convert value of type ${value?.javaClass?.name} to $target",
            meta,
        )

    private fun parseFailure(value: Any?, target: String, meta: TableColumnMetadata): Nothing =
        conversionError("cannot parse '$value' as $target", meta)

    private fun conversionError(problem: String, meta: TableColumnMetadata): Nothing =
        error(
            "SQLite: $problem from column '${meta.name}' (declared '${meta.sqlTypeName}'). " +
                "Register a custom converter for this type or column via " +
                "`Sqlite.withCustomConverters { }` to override the built-in mapping.",
        )

    override fun isSystemTable(tableMetadata: TableMetadata): Boolean = tableMetadata.name.startsWith("sqlite_")

    override fun buildTableMetadata(tables: ResultSet): TableMetadata =
        TableMetadata(
            tables.getString("TABLE_NAME"),
            tables.getString("TABLE_SCHEM"),
            tables.getString("TABLE_CAT"),
        )

    override fun createConnection(dbConfig: DbConnectionConfig): Connection =
        if (dbConfig.readOnly) {
            val config = SQLiteConfig()
            config.setReadOnly(true)
            config.createConnection(dbConfig.url)
        } else {
            DriverManager.getConnection(dbConfig.url, dbConfig.user, dbConfig.password)
        }

    public companion object {
        /**
         * Default [<code>Sqlite</code>][Sqlite] instance with no custom overrides.
         *
         * Uses built-in SQLite conversions for most common types (`BOOLEAN`, `DATE`, `DATETIME`, `TIME`, `TIMESTAMP`,
         * `DECIMAL`, `NUMERIC`).
         *
         * See [<code>Sqlite.withCustomConverters</code>][Sqlite.withCustomConverters] to register custom type converters.
         */
        public val default: Sqlite = Sqlite()

        /**
         * Builds a [<code>Sqlite</code>][Sqlite] with custom type converters registered via a [<code>SqliteCustomConvertersBuilder</code>][SqliteCustomConvertersBuilder] DSL block.
         *
         * * use [<code>forType</code>][SqliteCustomConvertersBuilder.forType] to register a converter
         * keyed by the declared SQL type name (as written in `CREATE TABLE`);
         * * use [<code>forColumn</code>][SqliteCustomConvertersBuilder.forColumn] to register a converter keyed by column name
         * (takes precedence over [<code>forType</code>][SqliteCustomConvertersBuilder.forType] for the named column).
         *
         * Both DSL functions accept two generic type parameters:
         *  - `T` — the storage class of the raw stored value ([<code>String</code>][String], [<code>Int</code>][Int], [<code>Long</code>][Long], [<code>Double</code>][Double],
         *         or [ByteArray] or their nullable variants).
         *  - `R` — the target Kotlin type of the resulting DataFrame column; must be reified.
         *
         * The converting lambda receives the raw value and returns the converted result;
         *
         * ### Example
         * ```kotlin
         * val format = LocalDateTime.Format {
         *     year(); char('-'); monthNumber(); char('-'); day()
         *     char(' ')
         *     hour(); char(':'); minute(); char(':'); second()
         *     chars(" UTC")
         * }
         *
         * val sqlite = Sqlite.withCustomConverters {
         *     // Parse a custom text representation into Instant.
         *     forType("MY_DATETIME") { raw: String? ->
         *         raw?.let { LocalDateTime.parse(it, format).toInstant(TimeZone.UTC) }
         *     }
         *
         *     // Explicitly treat values columns with of `LONGVARCHAR` type as nullable strings.
         *     // This is necessary because SQLite type affinity assigns those columns the `NUMERIC`
         *     // base type, causing DataFrame to expect integer values.
         *     // No conversion is performed; only the expected value type is specified.
         *     forType<String?>("LONGVARCHAR")
         *
         *     // Override conversion for a specific "time" column.
         *     // Column-specific converters take precedence over type-specific converters.
         *     forColumn("time") { raw: String -> raw.toDouble() }
         * }
         *
         * val df = DataFrame.readSqlTable(connection, "events", dbType = sqlite)
         * ```
         */
        public fun withCustomConverters(block: SqliteCustomConvertersBuilder.() -> Unit): Sqlite {
            val builder = SqliteCustomConvertersBuilder().also { it.block() }
            return Sqlite(builder.typeMappings, builder.columnMappings)
        }

        // Julian day number at Unix epoch (1970-01-01 00:00 UTC).
        private const val JULIAN_DAY_UNIX_EPOCH = 2440587.5
        private const val SECONDS_PER_DAY = 86_400
    }
}
