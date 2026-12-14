@file:JvmName("ReadDelimDeephavenKt")

package org.jetbrains.kotlinx.dataframe.impl.io

import io.deephaven.csv.CsvSpecs
import io.deephaven.csv.parsers.DataType
import io.deephaven.csv.parsers.DataType.BOOLEAN_AS_BYTE
import io.deephaven.csv.parsers.DataType.BYTE
import io.deephaven.csv.parsers.DataType.CHAR
import io.deephaven.csv.parsers.DataType.DATETIME_AS_LONG
import io.deephaven.csv.parsers.DataType.DOUBLE
import io.deephaven.csv.parsers.DataType.FLOAT
import io.deephaven.csv.parsers.DataType.INT
import io.deephaven.csv.parsers.DataType.LONG
import io.deephaven.csv.parsers.DataType.SHORT
import io.deephaven.csv.parsers.DataType.STRING
import io.deephaven.csv.parsers.DataType.TIMESTAMP_AS_LONG
import io.deephaven.csv.parsers.Parser
import io.deephaven.csv.parsers.Parsers
import io.deephaven.csv.reading.CsvReader
import io.deephaven.csv.util.CsvReaderException
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.apache.commons.io.input.BOMInputStream
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.DataRow
import org.jetbrains.kotlinx.dataframe.api.ParserOptions
import org.jetbrains.kotlinx.dataframe.api.convertTo
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.parse
import org.jetbrains.kotlinx.dataframe.api.parser
import org.jetbrains.kotlinx.dataframe.api.pathOf
import org.jetbrains.kotlinx.dataframe.api.tryParse
import org.jetbrains.kotlinx.dataframe.columns.ColumnPath
import org.jetbrains.kotlinx.dataframe.columns.ValueColumn
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.ADJUST_CSV_SPECS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.ALLOW_MISSING_COLUMNS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.CHARSET
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.COL_TYPES
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.COMPRESSION
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.FIXED_COLUMN_WIDTHS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.HAS_FIXED_WIDTH_COLUMNS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.HEADER
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.IGNORE_EMPTY_LINES
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.IGNORE_EXCESS_COLUMNS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.IGNORE_SURROUNDING_SPACES
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.INPUT_STREAM_READ
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.PARSER_OPTIONS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.PARSE_PARALLEL
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.QUOTE
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.READ_LINES
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.SKIP_LINES
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.TRIM_INSIDE_QUOTED
import org.jetbrains.kotlinx.dataframe.impl.ColumnNameGenerator
import org.jetbrains.kotlinx.dataframe.io.AdjustCsvSpecs
import org.jetbrains.kotlinx.dataframe.io.ColType
import org.jetbrains.kotlinx.dataframe.io.Compression
import org.jetbrains.kotlinx.dataframe.io.DEFAULT_DELIM_NULL_STRINGS
import org.jetbrains.kotlinx.dataframe.io.skippingBomCharacters
import org.jetbrains.kotlinx.dataframe.io.toKType
import org.jetbrains.kotlinx.dataframe.io.useDecompressed
import org.jetbrains.kotlinx.dataframe.schema.DataFrameSchema
import java.io.InputStream
import java.math.BigDecimal
import java.math.BigInteger
import java.net.URL
import java.nio.charset.Charset
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf
import kotlin.time.Duration
import kotlin.time.Instant as StdlibInstant
import kotlinx.datetime.Instant as DeprecatedInstant

/**
 * Implementation to read delimiter-separated data from an [InputStream] based on the Deephaven CSV library.
 *
 * @include [INPUT_STREAM_READ]
 * @include [CHARSET]
 * @param delimiter The field delimiter character. The default is ',' for CSV, '\t' for TSV.
 * @include [HEADER]
 * @include [COL_TYPES]
 * @include [SKIP_LINES]
 * @include [READ_LINES]
 * @include [HAS_FIXED_WIDTH_COLUMNS]
 * @include [FIXED_COLUMN_WIDTHS]
 * @include [PARSER_OPTIONS]
 * @include [IGNORE_EMPTY_LINES]
 * @include [ALLOW_MISSING_COLUMNS]
 * @include [IGNORE_EXCESS_COLUMNS]
 * @include [QUOTE]
 * @include [IGNORE_SURROUNDING_SPACES]
 * @include [TRIM_INSIDE_QUOTED]
 * @include [PARSE_PARALLEL]
 * @include [COMPRESSION]
 * @include [ADJUST_CSV_SPECS]
 */
internal fun readDelimImpl(
    inputStream: InputStream,
    delimiter: Char,
    header: List<String>,
    charset: Charset?,
    hasFixedWidthColumns: Boolean,
    fixedColumnWidths: List<Int>,
    colTypes: ColTypes,
    skipLines: Long,
    readLines: Long?,
    parserOptions: ParserOptions?,
    ignoreEmptyLines: Boolean,
    allowMissingColumns: Boolean,
    ignoreExcessColumns: Boolean,
    quote: Char,
    ignoreSurroundingSpaces: Boolean,
    trimInsideQuoted: Boolean,
    parseParallel: Boolean,
    compression: Compression<*>,
    adjustCsvSpecs: AdjustCsvSpecs,
): DataFrame<*> {
    // set up the csv specs
    val csvSpecs = with(CsvSpecs.builder()) {
        customDoubleParser(DataFrameCustomDoubleParser(parserOptions))

        // use the given nullStrings if provided, else take the global ones + some extras
        val nullStrings = parserOptions?.nullStrings ?: (DataFrame.parser.nulls + DEFAULT_DELIM_NULL_STRINGS)
        nullValueLiterals(nullStrings)
        headerLegalizer(::legalizeHeader)
        numRows(readLines ?: Long.MAX_VALUE)
        ignoreEmptyLines(ignoreEmptyLines)
        allowMissingColumns(allowMissingColumns)
        ignoreExcessColumns(ignoreExcessColumns)
        if (!hasFixedWidthColumns) delimiter(delimiter)
        quote(quote)
        ignoreSurroundingSpaces(ignoreSurroundingSpaces)
        trim(trimInsideQuoted)
        concurrent(parseParallel)
        header(header)
        hasFixedWidthColumns(hasFixedWidthColumns)
        if (hasFixedWidthColumns && fixedColumnWidths.isNotEmpty()) fixedColumnWidths(fixedColumnWidths)
        skipLines(takeHeaderFromCsv = header.isEmpty(), skipLines = skipLines)
        parsers(parserOptions, colTypes)

        adjustCsvSpecs(this, this)
    }.build()

    val csvReaderResult = inputStream.useDecompressed(compression) { decompressedInputStream ->
        // read the csv
        try {
            val deBommedInputString = decompressedInputStream.skippingBomCharacters()

            // choose charset like: provided? -> from BOM? -> UTF-8
            val streamCharset = charset
                ?: (deBommedInputString as? BOMInputStream)?.bom?.let { Charset.forName(it.charsetName) }
                ?: Charsets.UTF_8

            @Suppress("ktlint:standard:comment-wrapping")
            CsvReader.read(
                /* specs = */ csvSpecs,
                /* stream = */ deBommedInputString,
                /* streamCharset = */ streamCharset,
                /* sinkFactory = */ ListSink.SINK_FACTORY,
            )
        } catch (e: CsvReaderException) {
            when {
                // catch case when the file is empty and header needs to be inferred from it.
                e.message == FILE_EMPTY_EXCEPTION_MESSAGE ->
                    return@readDelimImpl DataFrame.empty()

                // provide extra information when an incorrect parser type is supplied
                INCORRECT_PARSER_TYPE_EXCEPTION_MESSAGE in e.cause?.message.orEmpty() &&
                    when (colTypes) {
                        is ColTypes.TypeMap -> colTypes.map.isNotEmpty()
                        is ColTypes.Schema -> colTypes.schema.columns.isNotEmpty()
                    } ->
                    throw IllegalStateException(
                        "Could not read delimiter-separated data. Check `colTypes`, you may have supplied the wrong type for a column. Cause: ${e.cause?.message}",
                        e,
                    )

                else ->
                    throw IllegalStateException(
                        "Could not read delimiter-separated data: CsvReaderException: ${e.message}: ${e.cause?.message ?: ""}",
                        e,
                    )
            }
        }
    }

    val defaultColType = (colTypes as? ColTypes.TypeMap)?.map?.get(ColType.DEFAULT)

    // convert each ResultColumn to a DataColumn
    val cols = csvReaderResult.map {
        it.toDataColumn(
            parserOptions = parserOptions,
            desiredColType = colTypes[pathOf(it.name())] ?: defaultColType?.toKType(),
        )
    }

    return dataFrameOf(cols)
}

private const val FILE_EMPTY_EXCEPTION_MESSAGE =
    "Can't proceed because hasHeaderRow is set but input file is empty or shorter than skipHeaderRows"

private const val INCORRECT_PARSER_TYPE_EXCEPTION_MESSAGE =
    "Parsing failed on input, with nothing left to fall back to."

@Suppress("UNCHECKED_CAST")
private fun CsvReader.ResultColumn.toDataColumn(parserOptions: ParserOptions?, desiredColType: KType?): DataColumn<*> {
    // TODO treat desiredColType for Json (column groups and frame columns)
    val listSink = data()!! as ListSink
    val columnData = listSink.data
    val dataType = listSink.dataType
    val hasNulls = listSink.hasNulls
    val type = dataType().toKType().withNullability(hasNulls)

    val column = DataColumn.createValueColumn(
        name = name(),
        values = columnData,
        type = type,
    )
    if (dataType != STRING) return column

    // attempt to perform additional parsing if necessary, will remain String if it fails
    column as ValueColumn<String?>

    return when {
        desiredColType != null ->
            column.convertTo(
                newType = desiredColType.withNullability(true),
                parserOptions = parserOptions,
            )

        else -> {
            val givenSkipTypes = parserOptions?.skipTypes ?: DataFrame.parser.skipTypes
            // no need to check for types that Deephaven already parses, skip those too
            val adjustedSkipTypes = givenSkipTypes + typesDeephavenAlreadyParses
            val adjustedParserOptions = (parserOptions ?: ParserOptions())
                .copy(skipTypes = adjustedSkipTypes)

            column.tryParse(adjustedParserOptions)
        }
    }
}

private fun DataType?.toKType(): KType =
    when (this) {
        BOOLEAN_AS_BYTE -> typeOf<Boolean>()

        // unused in Parsers.DEFAULT
        BYTE -> typeOf<Byte>()

        // unused in Parsers.DEFAULT
        SHORT -> typeOf<Short>()

        INT -> typeOf<Int>()

        LONG -> typeOf<Long>()

        // unused in Parsers.COMPLETE and Parsers.DEFAULT
        FLOAT -> typeOf<Float>()

        DOUBLE -> typeOf<Double>()

        DATETIME_AS_LONG -> typeOf<LocalDateTime>()

        CHAR -> typeOf<Char>()

        STRING -> typeOf<String>()

        // unused in Parsers.COMPLETE and Parsers.DEFAULT
        TIMESTAMP_AS_LONG -> typeOf<LocalDateTime>()

        DataType.CUSTOM -> error("custom data type")

        null -> error("null data type")
    }

private fun legalizeHeader(header: Array<String>): Array<String> {
    val generator = ColumnNameGenerator()
    return header.map { generator.addUnique(it) }.toTypedArray()
}

private fun CsvSpecs.Builder.skipLines(takeHeaderFromCsv: Boolean, skipLines: Long): CsvSpecs.Builder =
    if (takeHeaderFromCsv) {
        skipHeaderRows(skipLines)
    } else {
        skipRows(skipLines)
    }

/**
 * Sets the correct parsers for the csv, based on [colTypes] and [ParserOptions.skipTypes].
 * If [ColType.DEFAULT] is present, it sets the default parser.
 *
 * Logic overview:
 *
 * - if no [colTypes] are given
 *     - let deephaven use all its [default parsers][Parsers.DEFAULT] minus [Parsers.DATETIME]
 *     - subtract parsers of [skipTypes][ParserOptions.skipTypes] if those are supplied
 * - if [colTypes] are supplied
 *     - if [ColType.DEFAULT] is among the values
 *       - set the parser for each supplied column+colType
 *       - let deephaven use _only_ the parser given as [ColType.DEFAULT] type
 *     - if [ColType.DEFAULT] is not among the values
 *       - set the parser for each supplied column+coltype
 *       - let deephaven use all its [default parsers][Parsers.DEFAULT] minus [Parsers.DATETIME]
 *       - subtract parsers of [skipTypes][ParserOptions.skipTypes] if those are supplied
 *
 * We will not use [Deephaven's DateTime parser][Parsers.DATETIME].
 * This is done to avoid different behavior compared to [DataFrame.parse];
 * Deephaven parses [Instant] as [LocalDateTime]. [Issue #1047](https://github.com/Kotlin/dataframe/issues/1047)
 *
 * Note that `skipTypes` will never skip a type explicitly set by `colTypes`.
 * This is intended.
 */
private fun CsvSpecs.Builder.parsers(parserOptions: ParserOptions?, colTypes: ColTypes): CsvSpecs.Builder {
    when (colTypes) {
        is ColTypes.TypeMap -> {
            for ((colName, colType) in colTypes.map) {
                if (colName == ColType.DEFAULT) continue
                putParserForName(colName, colType.toCsvParser())
            }
        }

        is ColTypes.Schema -> {
            for ((colName, colSchema) in colTypes.schema.columns) {
                putParserForName(colName, colSchema.type.toColType().toCsvParser())
            }
        }
    }
    // BOOLEAN, INT, LONG, DOUBLE, CHAR, STRING
    val defaultParsers = Parsers.DEFAULT - Parsers.DATETIME
    val skipTypes = parserOptions?.skipTypes ?: DataFrame.parser.skipTypes
    val parsersToUse = when {
        colTypes is ColTypes.TypeMap && ColType.DEFAULT in colTypes.map ->
            listOf(colTypes.map[ColType.DEFAULT]!!.toCsvParser(), Parsers.STRING)

        skipTypes.isNotEmpty() -> {
            val parsersToSkip = skipTypes.mapNotNull { it.toColType().toCsvParserOrNull() }
            defaultParsers.toSet() - parsersToSkip.toSet()
        }

        else -> defaultParsers
    }
    parsers(parsersToUse)
    return this
}

/**
 * There are two supported ways to specify column types:
 * - [TypeMap]: A map of column names to [ColType]s. This can also specify a default type via [ColType.DEFAULT].
 * - [Schema]: A [DataFrameSchema] that defines the column types.
 */
internal sealed interface ColTypes {

    operator fun get(path: ColumnPath): KType?

    data class TypeMap(val map: Map<String, ColType>) : ColTypes {
        override operator fun get(path: ColumnPath): KType? = map[path.name()]?.toKType()
    }

    data class Schema(val schema: DataFrameSchema) : ColTypes {
        override operator fun get(path: ColumnPath): KType? = DataFrame.empty(schema).getColumnOrNull(path)?.type()
    }
}

private fun CsvSpecs.Builder.header(header: List<String>): CsvSpecs.Builder =
    if (header.isEmpty()) {
        // take header from csv
        hasHeaderRow(true)
    } else {
        hasHeaderRow(false)
            .headers(header)
    }

/**
 * Converts a [ColType] to a [Parser] from the Deephaven CSV library.
 * If no direct [Parser] exists, it returns `null`.
 */
internal fun ColType.toCsvParserOrNull(): Parser<*>? =
    when (this) {
        ColType.Int -> Parsers.INT
        ColType.Long -> Parsers.LONG
        ColType.Double -> Parsers.DOUBLE
        ColType.Char -> Parsers.CHAR
        ColType.Boolean -> Parsers.BOOLEAN
        ColType.String -> Parsers.STRING
        else -> null
    }

/**
 * Converts a [ColType] to a [Parser] from the Deephaven CSV library.
 * If no direct [Parser] exists, it defaults to [Parsers.STRING] so that [DataFrame.parse] can handle it.
 */
internal fun ColType.toCsvParser(): Parser<*> = toCsvParserOrNull() ?: Parsers.STRING

internal fun KType.toColType(): ColType =
    when (this.withNullability(false)) {
        typeOf<Int>() -> ColType.Int
        typeOf<Long>() -> ColType.Long
        typeOf<Double>() -> ColType.Double
        typeOf<Boolean>() -> ColType.Boolean
        typeOf<BigDecimal>() -> ColType.BigDecimal
        typeOf<BigInteger>() -> ColType.BigInteger
        typeOf<LocalDate>() -> ColType.LocalDate
        typeOf<LocalTime>() -> ColType.LocalTime
        typeOf<LocalDateTime>() -> ColType.LocalDateTime
        typeOf<String>() -> ColType.String
        typeOf<DeprecatedInstant>() -> ColType.DeprecatedInstant
        typeOf<StdlibInstant>() -> ColType.StdlibInstant
        typeOf<Duration>() -> ColType.Duration
        typeOf<URL>() -> ColType.Url
        typeOf<DataFrame<*>>() -> ColType.JsonArray
        typeOf<DataRow<*>>() -> ColType.JsonObject
        typeOf<Char>() -> ColType.Char
        else -> ColType.String
    }

/**
 * Types that Deephaven already parses, so we can skip them when
 * defaulting to DataFrame's String parsers.
 *
 * [LocalDateTime] and [java.time.LocalDateTime] are not included because Deephaven cannot recognize all formats.
 */
internal val typesDeephavenAlreadyParses: Set<KType> =
    setOf(
        typeOf<Int>(),
        typeOf<Long>(),
        typeOf<Double>(),
        typeOf<Char>(),
        typeOf<Boolean>(),
    )
