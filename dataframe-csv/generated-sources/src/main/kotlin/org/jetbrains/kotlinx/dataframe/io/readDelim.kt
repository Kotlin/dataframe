@file:JvmName("ReadDelimDeephavenKt")

package org.jetbrains.kotlinx.dataframe.io

import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.api.ParserOptions
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.ADJUST_CSV_SPECS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.ALLOW_MISSING_COLUMNS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.CHARSET
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.COL_TYPES
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.COMPRESSION
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.DELIM_DELIMITER
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.FILE_OR_URL_READ
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.FILE_READ
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.FIXED_COLUMN_WIDTHS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.HAS_FIXED_WIDTH_COLUMNS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.HEADER
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.IGNORE_EMPTY_LINES
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.IGNORE_EXCESS_COLUMNS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.IGNORE_SURROUNDING_SPACES
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.INPUT_STREAM_READ
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.PARSER_OPTIONS
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.PARSE_PARALLEL
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.PATH_READ
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.QUOTE
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.READ_LINES
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.SKIP_LINES
import org.jetbrains.kotlinx.dataframe.documentationCsv.DelimParams.TRIM_INSIDE_QUOTED
import org.jetbrains.kotlinx.dataframe.impl.io.readDelimImpl
import org.jetbrains.kotlinx.dataframe.util.READ_DELIM_BINARY_COMPATIBILITY
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.URL
import java.nio.charset.Charset
import java.nio.file.Path
import kotlin.io.path.inputStream

/*
 * TODO these currently clash with :core's readDelim(Str) functions.
 *   When those are deprecated, we can let the users fall-back to these.
 *   They do the same as readCsv(Str).
 */

/**
 * ### Read Delimiter-Separated Text File to [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame]
 *
 * Reads any delimiter-separated text file to a [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame].
 *
 * Note that if input dataframe contains duplicate column names,
 * they will be [<code>automatically renamed</code>][org.jetbrains.kotlinx.dataframe.documentation.AutoRenamingColumnsInDataFrame]
 * in the resulting [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame].
 *
 * Parameters you can use to customize the reading process include, for instance, [delimiter],
 * [header], [colTypes], [readLines], and [parserOptions].
 * See the param list below for all settings.
 *
 * The integration is built upon [Deephaven CSV](https://github.com/deephaven/deephaven-csv).
 *
 * ##### Similar Functions
 * With the overloads of [DataFrame.readDelim][readDelim]`()`, you can read any delimiter-separated text by [<code>File</code>][File],
 * [<code>Path</code>][java.nio.file.Path], [<code>URL</code>][URL], or [<code>InputStream</code>][InputStream].
 * Reading by file path or URL can also be done by passing a [<code>String</code>][String].
 *
 * For example, [DataFrame.readDelim][readDelim]`("input.txt")` or with some options:
 *
 * [DataFrame.readDelim][readDelim]`(`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`file = `[<code>File</code>][File]`("input.txt"),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`parserOptions = `[<code>ParserOptions</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions]`(locale = `[<code>Locale</code>][java.util.Locale]`.`[<code>US</code>][java.util.Locale.US]`),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`colTypes = `[<code>mapOf</code>][mapOf]`("a" `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>Int</code>][org.jetbrains.kotlinx.dataframe.io.ColType.Int]`, `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>DEFAULT</code>][ColType.DEFAULT]` `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>String</code>][org.jetbrains.kotlinx.dataframe.io.ColType.String]`),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`readLines = 1000L,`
 *
 * `)`
 *
 * ZIP (.zip) or GZIP (.gz) files are supported by default. [compression] is automatically detected.
 *
 * You can also read "raw" delimiter-separated text data from a [<code>String</code>][String] like this:
 *
 * [DataFrame.readDelimStr][readDelimStr]`("a,b,c", delimiter = ',')`
 *
 * @param path The file path to read.
 *   Use [charset] to specify the encoding.
 *   Can also be compressed as `.gz` or `.zip`, see [<code>Compression</code>][org.jetbrains.kotlinx.dataframe.io.Compression].
 * @param delimiter The field delimiter character. Default: ','.
 *
 *   Ignored if [hasFixedWidthColumns] is `true`.
 * @param compression The compression of the data.
 *   Default: [<code>Compression.None</code>][org.jetbrains.kotlinx.dataframe.io.Compression.None], unless detected otherwise from the input file or url.
 * @param charset The [<code>character set</code>][java.nio.charset.Charset] the input is encoded in.
 *   Default: `null`
 *
 *   If `null`, the Charset will be read from the BOM of the provided input,
 *   defaulting to [<code>UTF-8</code>][Charsets.UTF_8] if no BOM is found.
 * @param header Optional column titles. Default: empty list.
 *
 *   If non-empty, the data will be read with [header] as the column titles
 *   (use [skipLines] if there's a header in the data).
 *   If empty (default), the header will be read from the data.
 * @param hasFixedWidthColumns Whether the data has fixed-width columns instead of a single delimiter.
 *   Default: `false`.
 *
 *   Fixed-width columns can occur, for instance, in multi-space delimited data, where the columns are separated
 *   by multiple spaces instead of a single delimiter, so columns are visually aligned.
 *   Column widths are determined by the header in the data (if present), or manually by setting
 *   [fixedColumnWidths].
 * @param fixedColumnWidths The fixed column widths. Default: empty list.
 *
 *   Requires [hasFixedWidthColumns]. If empty, the column widths will be determined by the header in the data
 *   (if present), else, this manually sets the column widths.
 *   The number of widths should match the number of columns.
 * @param colTypes The expected [<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType] per column name. Default: empty map, a.k.a. infer every column type.
 *
 *   If supplied for a certain column name (inferred from data or given by [header]),
 *   the parser will parse the column with the specified name as the specified type, else it will infer the type.
 *
 *   e.g. `colTypes = `[<code>mapOf</code>][mapOf]`("colName" `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>Int</code>][org.jetbrains.kotlinx.dataframe.io.ColType.Int]`)`.
 *   You can also set [<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>DEFAULT</code>][ColType.DEFAULT]` `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.X`
 *   to set a _default_ column type, like [<code>ColType.String</code>][org.jetbrains.kotlinx.dataframe.io.ColType.String].
 * @param skipLines The number of lines to skip before reading the header and data. Default: `0`.
 *
 *   Useful for files with metadata, or comments at the beginning, or to give a custom [header].
 * @param readLines The maximum number of lines to read from the data. Default: `null`.
 *
 *   If `null`, all lines will be read.
 * @param parserOptions Optional [<code>parsing options</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions] for columns initially read as [<code>String</code>][String].
 *   Default: `null`.
 *
 *   Can configure locale, date format, double parsing, skipping types, etc.
 *
 *   If [parserOptions] or any of the arguments are `null`, the global parser configuration
 *   ([<code>DataFrame.parser</code>][org.jetbrains.kotlinx.dataframe.api.parser]) will be queried.
 *
 *   The only exceptions are:
 *   - [<code>nullStrings</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions.nullStrings], which, if `null`,
 *   will take the global setting + [<code>["", "NA", "N/A", "null", "NULL", "None", "none", "NIL", "nil"]</code>][org.jetbrains.kotlinx.dataframe.io.DEFAULT_DELIM_NULL_STRINGS].
 *   - [<code>skipTypes</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions.skipTypes], which will always add [<code>typesDeephavenAlreadyParses</code>][org.jetbrains.kotlinx.dataframe.impl.io.typesDeephavenAlreadyParses] to
 *   the given types or the global setting.
 * @param ignoreEmptyLines Whether to skip intermediate empty lines. Default: `false`.
 *
 *   If `false`, empty lines will be interpreted as having _empty_ values if [allowMissingColumns].
 * @param allowMissingColumns Whether to allow rows with fewer columns than the header. Default: `true`.
 *
 *   If `true`, rows that are too short will be interpreted as _empty_ values.
 * @param ignoreExcessColumns Whether to ignore excess columns in rows with more columns than the header.
 *   Default: `true`.
 *
 *   If `true`, rows that are too long will have those columns dropped.
 * @param quote The quote character. Default: `"`.
 *
 *   Used when field- or line delimiters should be interpreted as literal text.
 *
 *   For example: `123,"hello, there",456,` would correspond to: `123`; `hello, there`; `456`.
 * @param ignoreSurroundingSpaces Whether to ignore leading and trailing blanks around non-quoted fields.
 *   Default: `true`.
 * @param trimInsideQuoted Whether to ignore leading and trailing blanks inside quoted fields.
 *   Default: `false`.
 * @param parseParallel Whether to parse the data in parallel. Default: `true`.
 *
 *   If `true`, the data will be read and parsed in parallel by the Deephaven parser.
 *   This is usually faster but can be turned off for debugging.
 */
public fun DataFrame.Companion.readDelim(
    path: Path,
    delimiter: Char = DELIM_DELIMITER,
    header: List<String> = HEADER,
    charset: Charset? = CHARSET,
    hasFixedWidthColumns: Boolean = HAS_FIXED_WIDTH_COLUMNS,
    fixedColumnWidths: List<Int> = FIXED_COLUMN_WIDTHS,
    colTypes: Map<String, ColType> = COL_TYPES,
    skipLines: Long = SKIP_LINES,
    readLines: Long? = READ_LINES,
    parserOptions: ParserOptions? = PARSER_OPTIONS,
    ignoreEmptyLines: Boolean = IGNORE_EMPTY_LINES,
    allowMissingColumns: Boolean = ALLOW_MISSING_COLUMNS,
    ignoreExcessColumns: Boolean = IGNORE_EXCESS_COLUMNS,
    quote: Char = QUOTE,
    ignoreSurroundingSpaces: Boolean = IGNORE_SURROUNDING_SPACES,
    trimInsideQuoted: Boolean = TRIM_INSIDE_QUOTED,
    parseParallel: Boolean = PARSE_PARALLEL,
    compression: Compression<*> = Compression.of(path),
): DataFrame<*> =
    path.inputStream().use {
        readDelimImpl(
            inputStream = it,
            delimiter = delimiter,
            header = header,
            charset = charset,
            hasFixedWidthColumns = hasFixedWidthColumns,
            fixedColumnWidths = fixedColumnWidths,
            colTypes = colTypes,
            skipLines = skipLines,
            readLines = readLines,
            parserOptions = parserOptions,
            ignoreEmptyLines = ignoreEmptyLines,
            allowMissingColumns = allowMissingColumns,
            ignoreExcessColumns = ignoreExcessColumns,
            quote = quote,
            ignoreSurroundingSpaces = ignoreSurroundingSpaces,
            trimInsideQuoted = trimInsideQuoted,
            parseParallel = parseParallel,
            compression = compression,
            adjustCsvSpecs = ADJUST_CSV_SPECS,
        )
    }

/**
 * ### Read Delimiter-Separated Text File to [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame]
 *
 * Reads any delimiter-separated text file to a [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame].
 *
 * Note that if input dataframe contains duplicate column names,
 * they will be [<code>automatically renamed</code>][org.jetbrains.kotlinx.dataframe.documentation.AutoRenamingColumnsInDataFrame]
 * in the resulting [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame].
 *
 * Parameters you can use to customize the reading process include, for instance, [delimiter],
 * [header], [colTypes], [readLines], and [parserOptions].
 * See the param list below for all settings.
 *
 * The integration is built upon [Deephaven CSV](https://github.com/deephaven/deephaven-csv).
 *
 * ##### Similar Functions
 * With the overloads of [DataFrame.readDelim][readDelim]`()`, you can read any delimiter-separated text by [<code>File</code>][File],
 * [<code>Path</code>][java.nio.file.Path], [<code>URL</code>][URL], or [<code>InputStream</code>][InputStream].
 * Reading by file path or URL can also be done by passing a [<code>String</code>][String].
 *
 * For example, [DataFrame.readDelim][readDelim]`("input.txt")` or with some options:
 *
 * [DataFrame.readDelim][readDelim]`(`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`file = `[<code>File</code>][File]`("input.txt"),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`parserOptions = `[<code>ParserOptions</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions]`(locale = `[<code>Locale</code>][java.util.Locale]`.`[<code>US</code>][java.util.Locale.US]`),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`colTypes = `[<code>mapOf</code>][mapOf]`("a" `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>Int</code>][org.jetbrains.kotlinx.dataframe.io.ColType.Int]`, `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>DEFAULT</code>][ColType.DEFAULT]` `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>String</code>][org.jetbrains.kotlinx.dataframe.io.ColType.String]`),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`readLines = 1000L,`
 *
 * `)`
 *
 * ZIP (.zip) or GZIP (.gz) files are supported by default. [compression] is automatically detected.
 *
 * You can also read "raw" delimiter-separated text data from a [<code>String</code>][String] like this:
 *
 * [DataFrame.readDelimStr][readDelimStr]`("a,b,c", delimiter = ',')`
 *
 * @param file The file to read.
 *   Use [charset] to specify the encoding.
 *   Can also be compressed as `.gz` or `.zip`, see [<code>Compression</code>][org.jetbrains.kotlinx.dataframe.io.Compression].
 * @param delimiter The field delimiter character. Default: ','.
 *
 *   Ignored if [hasFixedWidthColumns] is `true`.
 * @param compression The compression of the data.
 *   Default: [<code>Compression.None</code>][org.jetbrains.kotlinx.dataframe.io.Compression.None], unless detected otherwise from the input file or url.
 * @param charset The [<code>character set</code>][java.nio.charset.Charset] the input is encoded in.
 *   Default: `null`
 *
 *   If `null`, the Charset will be read from the BOM of the provided input,
 *   defaulting to [<code>UTF-8</code>][Charsets.UTF_8] if no BOM is found.
 * @param header Optional column titles. Default: empty list.
 *
 *   If non-empty, the data will be read with [header] as the column titles
 *   (use [skipLines] if there's a header in the data).
 *   If empty (default), the header will be read from the data.
 * @param hasFixedWidthColumns Whether the data has fixed-width columns instead of a single delimiter.
 *   Default: `false`.
 *
 *   Fixed-width columns can occur, for instance, in multi-space delimited data, where the columns are separated
 *   by multiple spaces instead of a single delimiter, so columns are visually aligned.
 *   Column widths are determined by the header in the data (if present), or manually by setting
 *   [fixedColumnWidths].
 * @param fixedColumnWidths The fixed column widths. Default: empty list.
 *
 *   Requires [hasFixedWidthColumns]. If empty, the column widths will be determined by the header in the data
 *   (if present), else, this manually sets the column widths.
 *   The number of widths should match the number of columns.
 * @param colTypes The expected [<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType] per column name. Default: empty map, a.k.a. infer every column type.
 *
 *   If supplied for a certain column name (inferred from data or given by [header]),
 *   the parser will parse the column with the specified name as the specified type, else it will infer the type.
 *
 *   e.g. `colTypes = `[<code>mapOf</code>][mapOf]`("colName" `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>Int</code>][org.jetbrains.kotlinx.dataframe.io.ColType.Int]`)`.
 *   You can also set [<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>DEFAULT</code>][ColType.DEFAULT]` `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.X`
 *   to set a _default_ column type, like [<code>ColType.String</code>][org.jetbrains.kotlinx.dataframe.io.ColType.String].
 * @param skipLines The number of lines to skip before reading the header and data. Default: `0`.
 *
 *   Useful for files with metadata, or comments at the beginning, or to give a custom [header].
 * @param readLines The maximum number of lines to read from the data. Default: `null`.
 *
 *   If `null`, all lines will be read.
 * @param parserOptions Optional [<code>parsing options</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions] for columns initially read as [<code>String</code>][String].
 *   Default: `null`.
 *
 *   Can configure locale, date format, double parsing, skipping types, etc.
 *
 *   If [parserOptions] or any of the arguments are `null`, the global parser configuration
 *   ([<code>DataFrame.parser</code>][org.jetbrains.kotlinx.dataframe.api.parser]) will be queried.
 *
 *   The only exceptions are:
 *   - [<code>nullStrings</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions.nullStrings], which, if `null`,
 *   will take the global setting + [<code>["", "NA", "N/A", "null", "NULL", "None", "none", "NIL", "nil"]</code>][org.jetbrains.kotlinx.dataframe.io.DEFAULT_DELIM_NULL_STRINGS].
 *   - [<code>skipTypes</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions.skipTypes], which will always add [<code>typesDeephavenAlreadyParses</code>][org.jetbrains.kotlinx.dataframe.impl.io.typesDeephavenAlreadyParses] to
 *   the given types or the global setting.
 * @param ignoreEmptyLines Whether to skip intermediate empty lines. Default: `false`.
 *
 *   If `false`, empty lines will be interpreted as having _empty_ values if [allowMissingColumns].
 * @param allowMissingColumns Whether to allow rows with fewer columns than the header. Default: `true`.
 *
 *   If `true`, rows that are too short will be interpreted as _empty_ values.
 * @param ignoreExcessColumns Whether to ignore excess columns in rows with more columns than the header.
 *   Default: `true`.
 *
 *   If `true`, rows that are too long will have those columns dropped.
 * @param quote The quote character. Default: `"`.
 *
 *   Used when field- or line delimiters should be interpreted as literal text.
 *
 *   For example: `123,"hello, there",456,` would correspond to: `123`; `hello, there`; `456`.
 * @param ignoreSurroundingSpaces Whether to ignore leading and trailing blanks around non-quoted fields.
 *   Default: `true`.
 * @param trimInsideQuoted Whether to ignore leading and trailing blanks inside quoted fields.
 *   Default: `false`.
 * @param parseParallel Whether to parse the data in parallel. Default: `true`.
 *
 *   If `true`, the data will be read and parsed in parallel by the Deephaven parser.
 *   This is usually faster but can be turned off for debugging.
 */
public fun DataFrame.Companion.readDelim(
    file: File,
    delimiter: Char = DELIM_DELIMITER,
    header: List<String> = HEADER,
    charset: Charset? = CHARSET,
    hasFixedWidthColumns: Boolean = HAS_FIXED_WIDTH_COLUMNS,
    fixedColumnWidths: List<Int> = FIXED_COLUMN_WIDTHS,
    colTypes: Map<String, ColType> = COL_TYPES,
    skipLines: Long = SKIP_LINES,
    readLines: Long? = READ_LINES,
    parserOptions: ParserOptions? = PARSER_OPTIONS,
    ignoreEmptyLines: Boolean = IGNORE_EMPTY_LINES,
    allowMissingColumns: Boolean = ALLOW_MISSING_COLUMNS,
    ignoreExcessColumns: Boolean = IGNORE_EXCESS_COLUMNS,
    quote: Char = QUOTE,
    ignoreSurroundingSpaces: Boolean = IGNORE_SURROUNDING_SPACES,
    trimInsideQuoted: Boolean = TRIM_INSIDE_QUOTED,
    parseParallel: Boolean = PARSE_PARALLEL,
    compression: Compression<*> = Compression.of(file),
): DataFrame<*> =
    FileInputStream(file).use {
        readDelimImpl(
            inputStream = it,
            delimiter = delimiter,
            header = header,
            charset = charset,
            hasFixedWidthColumns = hasFixedWidthColumns,
            fixedColumnWidths = fixedColumnWidths,
            colTypes = colTypes,
            skipLines = skipLines,
            readLines = readLines,
            parserOptions = parserOptions,
            ignoreEmptyLines = ignoreEmptyLines,
            allowMissingColumns = allowMissingColumns,
            ignoreExcessColumns = ignoreExcessColumns,
            quote = quote,
            ignoreSurroundingSpaces = ignoreSurroundingSpaces,
            trimInsideQuoted = trimInsideQuoted,
            parseParallel = parseParallel,
            compression = compression,
            adjustCsvSpecs = ADJUST_CSV_SPECS,
        )
    }

/**
 * ### Read Delimiter-Separated Text Url to [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame]
 *
 * Reads any delimiter-separated text url to a [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame].
 *
 * Note that if input dataframe contains duplicate column names,
 * they will be [<code>automatically renamed</code>][org.jetbrains.kotlinx.dataframe.documentation.AutoRenamingColumnsInDataFrame]
 * in the resulting [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame].
 *
 * Parameters you can use to customize the reading process include, for instance, [delimiter],
 * [header], [colTypes], [readLines], and [parserOptions].
 * See the param list below for all settings.
 *
 * The integration is built upon [Deephaven CSV](https://github.com/deephaven/deephaven-csv).
 *
 * ##### Similar Functions
 * With the overloads of [DataFrame.readDelim][readDelim]`()`, you can read any delimiter-separated text by [<code>File</code>][File],
 * [<code>Path</code>][java.nio.file.Path], [<code>URL</code>][URL], or [<code>InputStream</code>][InputStream].
 * Reading by file path or URL can also be done by passing a [<code>String</code>][String].
 *
 * For example, [DataFrame.readDelim][readDelim]`("input.txt")` or with some options:
 *
 * [DataFrame.readDelim][readDelim]`(`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`file = `[<code>File</code>][File]`("input.txt"),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`parserOptions = `[<code>ParserOptions</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions]`(locale = `[<code>Locale</code>][java.util.Locale]`.`[<code>US</code>][java.util.Locale.US]`),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`colTypes = `[<code>mapOf</code>][mapOf]`("a" `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>Int</code>][org.jetbrains.kotlinx.dataframe.io.ColType.Int]`, `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>DEFAULT</code>][ColType.DEFAULT]` `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>String</code>][org.jetbrains.kotlinx.dataframe.io.ColType.String]`),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`readLines = 1000L,`
 *
 * `)`
 *
 * ZIP (.zip) or GZIP (.gz) files are supported by default. [compression] is automatically detected.
 *
 * You can also read "raw" delimiter-separated text data from a [<code>String</code>][String] like this:
 *
 * [DataFrame.readDelimStr][readDelimStr]`("a,b,c", delimiter = ',')`
 *
 * @param url The URL from which to fetch the data.
 *   Use [charset] to specify the encoding.
 *   Can also be compressed as `.gz` or `.zip`, see [<code>Compression</code>][org.jetbrains.kotlinx.dataframe.io.Compression].
 * @param delimiter The field delimiter character. Default: ','.
 *
 *   Ignored if [hasFixedWidthColumns] is `true`.
 * @param compression The compression of the data.
 *   Default: [<code>Compression.None</code>][org.jetbrains.kotlinx.dataframe.io.Compression.None], unless detected otherwise from the input file or url.
 * @param charset The [<code>character set</code>][java.nio.charset.Charset] the input is encoded in.
 *   Default: `null`
 *
 *   If `null`, the Charset will be read from the BOM of the provided input,
 *   defaulting to [<code>UTF-8</code>][Charsets.UTF_8] if no BOM is found.
 * @param header Optional column titles. Default: empty list.
 *
 *   If non-empty, the data will be read with [header] as the column titles
 *   (use [skipLines] if there's a header in the data).
 *   If empty (default), the header will be read from the data.
 * @param hasFixedWidthColumns Whether the data has fixed-width columns instead of a single delimiter.
 *   Default: `false`.
 *
 *   Fixed-width columns can occur, for instance, in multi-space delimited data, where the columns are separated
 *   by multiple spaces instead of a single delimiter, so columns are visually aligned.
 *   Column widths are determined by the header in the data (if present), or manually by setting
 *   [fixedColumnWidths].
 * @param fixedColumnWidths The fixed column widths. Default: empty list.
 *
 *   Requires [hasFixedWidthColumns]. If empty, the column widths will be determined by the header in the data
 *   (if present), else, this manually sets the column widths.
 *   The number of widths should match the number of columns.
 * @param colTypes The expected [<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType] per column name. Default: empty map, a.k.a. infer every column type.
 *
 *   If supplied for a certain column name (inferred from data or given by [header]),
 *   the parser will parse the column with the specified name as the specified type, else it will infer the type.
 *
 *   e.g. `colTypes = `[<code>mapOf</code>][mapOf]`("colName" `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>Int</code>][org.jetbrains.kotlinx.dataframe.io.ColType.Int]`)`.
 *   You can also set [<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>DEFAULT</code>][ColType.DEFAULT]` `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.X`
 *   to set a _default_ column type, like [<code>ColType.String</code>][org.jetbrains.kotlinx.dataframe.io.ColType.String].
 * @param skipLines The number of lines to skip before reading the header and data. Default: `0`.
 *
 *   Useful for files with metadata, or comments at the beginning, or to give a custom [header].
 * @param readLines The maximum number of lines to read from the data. Default: `null`.
 *
 *   If `null`, all lines will be read.
 * @param parserOptions Optional [<code>parsing options</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions] for columns initially read as [<code>String</code>][String].
 *   Default: `null`.
 *
 *   Can configure locale, date format, double parsing, skipping types, etc.
 *
 *   If [parserOptions] or any of the arguments are `null`, the global parser configuration
 *   ([<code>DataFrame.parser</code>][org.jetbrains.kotlinx.dataframe.api.parser]) will be queried.
 *
 *   The only exceptions are:
 *   - [<code>nullStrings</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions.nullStrings], which, if `null`,
 *   will take the global setting + [<code>["", "NA", "N/A", "null", "NULL", "None", "none", "NIL", "nil"]</code>][org.jetbrains.kotlinx.dataframe.io.DEFAULT_DELIM_NULL_STRINGS].
 *   - [<code>skipTypes</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions.skipTypes], which will always add [<code>typesDeephavenAlreadyParses</code>][org.jetbrains.kotlinx.dataframe.impl.io.typesDeephavenAlreadyParses] to
 *   the given types or the global setting.
 * @param ignoreEmptyLines Whether to skip intermediate empty lines. Default: `false`.
 *
 *   If `false`, empty lines will be interpreted as having _empty_ values if [allowMissingColumns].
 * @param allowMissingColumns Whether to allow rows with fewer columns than the header. Default: `true`.
 *
 *   If `true`, rows that are too short will be interpreted as _empty_ values.
 * @param ignoreExcessColumns Whether to ignore excess columns in rows with more columns than the header.
 *   Default: `true`.
 *
 *   If `true`, rows that are too long will have those columns dropped.
 * @param quote The quote character. Default: `"`.
 *
 *   Used when field- or line delimiters should be interpreted as literal text.
 *
 *   For example: `123,"hello, there",456,` would correspond to: `123`; `hello, there`; `456`.
 * @param ignoreSurroundingSpaces Whether to ignore leading and trailing blanks around non-quoted fields.
 *   Default: `true`.
 * @param trimInsideQuoted Whether to ignore leading and trailing blanks inside quoted fields.
 *   Default: `false`.
 * @param parseParallel Whether to parse the data in parallel. Default: `true`.
 *
 *   If `true`, the data will be read and parsed in parallel by the Deephaven parser.
 *   This is usually faster but can be turned off for debugging.
 */
public fun DataFrame.Companion.readDelim(
    url: URL,
    delimiter: Char = DELIM_DELIMITER,
    header: List<String> = HEADER,
    charset: Charset? = CHARSET,
    hasFixedWidthColumns: Boolean = HAS_FIXED_WIDTH_COLUMNS,
    fixedColumnWidths: List<Int> = FIXED_COLUMN_WIDTHS,
    colTypes: Map<String, ColType> = COL_TYPES,
    skipLines: Long = SKIP_LINES,
    readLines: Long? = READ_LINES,
    parserOptions: ParserOptions? = PARSER_OPTIONS,
    ignoreEmptyLines: Boolean = IGNORE_EMPTY_LINES,
    allowMissingColumns: Boolean = ALLOW_MISSING_COLUMNS,
    ignoreExcessColumns: Boolean = IGNORE_EXCESS_COLUMNS,
    quote: Char = QUOTE,
    ignoreSurroundingSpaces: Boolean = IGNORE_SURROUNDING_SPACES,
    trimInsideQuoted: Boolean = TRIM_INSIDE_QUOTED,
    parseParallel: Boolean = PARSE_PARALLEL,
    compression: Compression<*> = Compression.of(url),
): DataFrame<*> =
    catchHttpResponse(url) {
        readDelimImpl(
            inputStream = it,
            delimiter = delimiter,
            header = header,
            charset = charset,
            hasFixedWidthColumns = hasFixedWidthColumns,
            fixedColumnWidths = fixedColumnWidths,
            colTypes = colTypes,
            skipLines = skipLines,
            readLines = readLines,
            parserOptions = parserOptions,
            ignoreEmptyLines = ignoreEmptyLines,
            allowMissingColumns = allowMissingColumns,
            ignoreExcessColumns = ignoreExcessColumns,
            quote = quote,
            ignoreSurroundingSpaces = ignoreSurroundingSpaces,
            trimInsideQuoted = trimInsideQuoted,
            parseParallel = parseParallel,
            compression = compression,
            adjustCsvSpecs = ADJUST_CSV_SPECS,
        )
    }

/**
 * ### Read Delimiter-Separated Text File or URL to [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame]
 *
 * Reads any delimiter-separated text file or url to a [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame].
 *
 * Note that if input dataframe contains duplicate column names,
 * they will be [<code>automatically renamed</code>][org.jetbrains.kotlinx.dataframe.documentation.AutoRenamingColumnsInDataFrame]
 * in the resulting [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame].
 *
 * Parameters you can use to customize the reading process include, for instance, [delimiter],
 * [header], [colTypes], [readLines], and [parserOptions].
 * See the param list below for all settings.
 *
 * The integration is built upon [Deephaven CSV](https://github.com/deephaven/deephaven-csv).
 *
 * ##### Similar Functions
 * With the overloads of [DataFrame.readDelim][readDelim]`()`, you can read any delimiter-separated text by [<code>File</code>][File],
 * [<code>Path</code>][java.nio.file.Path], [<code>URL</code>][URL], or [<code>InputStream</code>][InputStream].
 * Reading by file path or URL can also be done by passing a [<code>String</code>][String].
 *
 * For example, [DataFrame.readDelim][readDelim]`("input.txt")` or with some options:
 *
 * [DataFrame.readDelim][readDelim]`(`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`file = `[<code>File</code>][File]`("input.txt"),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`parserOptions = `[<code>ParserOptions</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions]`(locale = `[<code>Locale</code>][java.util.Locale]`.`[<code>US</code>][java.util.Locale.US]`),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`colTypes = `[<code>mapOf</code>][mapOf]`("a" `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>Int</code>][org.jetbrains.kotlinx.dataframe.io.ColType.Int]`, `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>DEFAULT</code>][ColType.DEFAULT]` `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>String</code>][org.jetbrains.kotlinx.dataframe.io.ColType.String]`),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`readLines = 1000L,`
 *
 * `)`
 *
 * ZIP (.zip) or GZIP (.gz) files are supported by default. [compression] is automatically detected.
 *
 * You can also read "raw" delimiter-separated text data from a [<code>String</code>][String] like this:
 *
 * [DataFrame.readDelimStr][readDelimStr]`("a,b,c", delimiter = ',')`
 *
 * @param fileOrUrl The file path or URL to read the data from.
 *   Use [charset] to specify the encoding.
 *   Can also be compressed as `.gz` or `.zip`, see [<code>Compression</code>][org.jetbrains.kotlinx.dataframe.io.Compression].
 * @param delimiter The field delimiter character. Default: ','.
 *
 *   Ignored if [hasFixedWidthColumns] is `true`.
 * @param compression The compression of the data.
 *   Default: [<code>Compression.None</code>][org.jetbrains.kotlinx.dataframe.io.Compression.None], unless detected otherwise from the input file or url.
 * @param charset The [<code>character set</code>][java.nio.charset.Charset] the input is encoded in.
 *   Default: `null`
 *
 *   If `null`, the Charset will be read from the BOM of the provided input,
 *   defaulting to [<code>UTF-8</code>][Charsets.UTF_8] if no BOM is found.
 * @param header Optional column titles. Default: empty list.
 *
 *   If non-empty, the data will be read with [header] as the column titles
 *   (use [skipLines] if there's a header in the data).
 *   If empty (default), the header will be read from the data.
 * @param hasFixedWidthColumns Whether the data has fixed-width columns instead of a single delimiter.
 *   Default: `false`.
 *
 *   Fixed-width columns can occur, for instance, in multi-space delimited data, where the columns are separated
 *   by multiple spaces instead of a single delimiter, so columns are visually aligned.
 *   Column widths are determined by the header in the data (if present), or manually by setting
 *   [fixedColumnWidths].
 * @param fixedColumnWidths The fixed column widths. Default: empty list.
 *
 *   Requires [hasFixedWidthColumns]. If empty, the column widths will be determined by the header in the data
 *   (if present), else, this manually sets the column widths.
 *   The number of widths should match the number of columns.
 * @param colTypes The expected [<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType] per column name. Default: empty map, a.k.a. infer every column type.
 *
 *   If supplied for a certain column name (inferred from data or given by [header]),
 *   the parser will parse the column with the specified name as the specified type, else it will infer the type.
 *
 *   e.g. `colTypes = `[<code>mapOf</code>][mapOf]`("colName" `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>Int</code>][org.jetbrains.kotlinx.dataframe.io.ColType.Int]`)`.
 *   You can also set [<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>DEFAULT</code>][ColType.DEFAULT]` `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.X`
 *   to set a _default_ column type, like [<code>ColType.String</code>][org.jetbrains.kotlinx.dataframe.io.ColType.String].
 * @param skipLines The number of lines to skip before reading the header and data. Default: `0`.
 *
 *   Useful for files with metadata, or comments at the beginning, or to give a custom [header].
 * @param readLines The maximum number of lines to read from the data. Default: `null`.
 *
 *   If `null`, all lines will be read.
 * @param parserOptions Optional [<code>parsing options</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions] for columns initially read as [<code>String</code>][String].
 *   Default: `null`.
 *
 *   Can configure locale, date format, double parsing, skipping types, etc.
 *
 *   If [parserOptions] or any of the arguments are `null`, the global parser configuration
 *   ([<code>DataFrame.parser</code>][org.jetbrains.kotlinx.dataframe.api.parser]) will be queried.
 *
 *   The only exceptions are:
 *   - [<code>nullStrings</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions.nullStrings], which, if `null`,
 *   will take the global setting + [<code>["", "NA", "N/A", "null", "NULL", "None", "none", "NIL", "nil"]</code>][org.jetbrains.kotlinx.dataframe.io.DEFAULT_DELIM_NULL_STRINGS].
 *   - [<code>skipTypes</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions.skipTypes], which will always add [<code>typesDeephavenAlreadyParses</code>][org.jetbrains.kotlinx.dataframe.impl.io.typesDeephavenAlreadyParses] to
 *   the given types or the global setting.
 * @param ignoreEmptyLines Whether to skip intermediate empty lines. Default: `false`.
 *
 *   If `false`, empty lines will be interpreted as having _empty_ values if [allowMissingColumns].
 * @param allowMissingColumns Whether to allow rows with fewer columns than the header. Default: `true`.
 *
 *   If `true`, rows that are too short will be interpreted as _empty_ values.
 * @param ignoreExcessColumns Whether to ignore excess columns in rows with more columns than the header.
 *   Default: `true`.
 *
 *   If `true`, rows that are too long will have those columns dropped.
 * @param quote The quote character. Default: `"`.
 *
 *   Used when field- or line delimiters should be interpreted as literal text.
 *
 *   For example: `123,"hello, there",456,` would correspond to: `123`; `hello, there`; `456`.
 * @param ignoreSurroundingSpaces Whether to ignore leading and trailing blanks around non-quoted fields.
 *   Default: `true`.
 * @param trimInsideQuoted Whether to ignore leading and trailing blanks inside quoted fields.
 *   Default: `false`.
 * @param parseParallel Whether to parse the data in parallel. Default: `true`.
 *
 *   If `true`, the data will be read and parsed in parallel by the Deephaven parser.
 *   This is usually faster but can be turned off for debugging.
 */
public fun DataFrame.Companion.readDelim(
    fileOrUrl: String,
    delimiter: Char = DELIM_DELIMITER,
    header: List<String> = HEADER,
    charset: Charset? = CHARSET,
    hasFixedWidthColumns: Boolean = HAS_FIXED_WIDTH_COLUMNS,
    fixedColumnWidths: List<Int> = FIXED_COLUMN_WIDTHS,
    colTypes: Map<String, ColType> = COL_TYPES,
    skipLines: Long = SKIP_LINES,
    readLines: Long? = READ_LINES,
    parserOptions: ParserOptions? = PARSER_OPTIONS,
    ignoreEmptyLines: Boolean = IGNORE_EMPTY_LINES,
    allowMissingColumns: Boolean = ALLOW_MISSING_COLUMNS,
    ignoreExcessColumns: Boolean = IGNORE_EXCESS_COLUMNS,
    quote: Char = QUOTE,
    ignoreSurroundingSpaces: Boolean = IGNORE_SURROUNDING_SPACES,
    trimInsideQuoted: Boolean = TRIM_INSIDE_QUOTED,
    parseParallel: Boolean = PARSE_PARALLEL,
    compression: Compression<*> = Compression.of(fileOrUrl),
): DataFrame<*> =
    catchHttpResponse(asUrl(fileOrUrl = fileOrUrl)) {
        readDelimImpl(
            inputStream = it,
            delimiter = delimiter,
            header = header,
            charset = charset,
            hasFixedWidthColumns = hasFixedWidthColumns,
            fixedColumnWidths = fixedColumnWidths,
            colTypes = colTypes,
            skipLines = skipLines,
            readLines = readLines,
            parserOptions = parserOptions,
            ignoreEmptyLines = ignoreEmptyLines,
            allowMissingColumns = allowMissingColumns,
            ignoreExcessColumns = ignoreExcessColumns,
            quote = quote,
            ignoreSurroundingSpaces = ignoreSurroundingSpaces,
            trimInsideQuoted = trimInsideQuoted,
            parseParallel = parseParallel,
            compression = compression,
            adjustCsvSpecs = ADJUST_CSV_SPECS,
        )
    }

/**
 *
 * ### Read Delimiter-Separated Text InputStream to [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame]
 *
 * Reads any delimiter-separated text input stream to a [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame].
 *
 * Note that if input dataframe contains duplicate column names,
 * they will be [<code>automatically renamed</code>][org.jetbrains.kotlinx.dataframe.documentation.AutoRenamingColumnsInDataFrame]
 * in the resulting [<code>DataFrame</code>][org.jetbrains.kotlinx.dataframe.DataFrame].
 *
 * Parameters you can use to customize the reading process include, for instance, [delimiter],
 * [header], [colTypes], [readLines], and [parserOptions].
 * See the param list below for all settings.
 *
 * The integration is built upon [Deephaven CSV](https://github.com/deephaven/deephaven-csv).
 *
 * ##### Similar Functions
 * With the overloads of [DataFrame.readDelim][readDelim]`()`, you can read any delimiter-separated text by [<code>File</code>][File],
 * [<code>Path</code>][java.nio.file.Path], [<code>URL</code>][URL], or [<code>InputStream</code>][InputStream].
 * Reading by file path or URL can also be done by passing a [<code>String</code>][String].
 *
 * For example, [DataFrame.readDelim][readDelim]`("input.txt")` or with some options:
 *
 * [DataFrame.readDelim][readDelim]`(`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`file = `[<code>File</code>][File]`("input.txt"),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`parserOptions = `[<code>ParserOptions</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions]`(locale = `[<code>Locale</code>][java.util.Locale]`.`[<code>US</code>][java.util.Locale.US]`),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`colTypes = `[<code>mapOf</code>][mapOf]`("a" `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>Int</code>][org.jetbrains.kotlinx.dataframe.io.ColType.Int]`, `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>DEFAULT</code>][ColType.DEFAULT]` `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>String</code>][org.jetbrains.kotlinx.dataframe.io.ColType.String]`),`
 *
 * &nbsp;&nbsp;&nbsp;&nbsp;`readLines = 1000L,`
 *
 * `)`
 *
 * ZIP (.zip) or GZIP (.gz) files are supported by default. [compression] is automatically detected.
 *
 * You can also read "raw" delimiter-separated text data from a [<code>String</code>][String] like this:
 *
 * [DataFrame.readDelimStr][readDelimStr]`("a,b,c", delimiter = ',')`
 *
 * @param inputStream Represents the file to read.
 *   Use [charset] to specify the encoding.
 * @param delimiter The field delimiter character. Default: ','.
 *
 *   Ignored if [hasFixedWidthColumns] is `true`.
 * @param compression The compression of the data.
 *   Default: [<code>Compression.None</code>][org.jetbrains.kotlinx.dataframe.io.Compression.None], unless detected otherwise from the input file or url.
 * @param charset The [<code>character set</code>][java.nio.charset.Charset] the input is encoded in.
 *   Default: `null`
 *
 *   If `null`, the Charset will be read from the BOM of the provided input,
 *   defaulting to [<code>UTF-8</code>][Charsets.UTF_8] if no BOM is found.
 * @param header Optional column titles. Default: empty list.
 *
 *   If non-empty, the data will be read with [header] as the column titles
 *   (use [skipLines] if there's a header in the data).
 *   If empty (default), the header will be read from the data.
 * @param hasFixedWidthColumns Whether the data has fixed-width columns instead of a single delimiter.
 *   Default: `false`.
 *
 *   Fixed-width columns can occur, for instance, in multi-space delimited data, where the columns are separated
 *   by multiple spaces instead of a single delimiter, so columns are visually aligned.
 *   Column widths are determined by the header in the data (if present), or manually by setting
 *   [fixedColumnWidths].
 * @param fixedColumnWidths The fixed column widths. Default: empty list.
 *
 *   Requires [hasFixedWidthColumns]. If empty, the column widths will be determined by the header in the data
 *   (if present), else, this manually sets the column widths.
 *   The number of widths should match the number of columns.
 * @param colTypes The expected [<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType] per column name. Default: empty map, a.k.a. infer every column type.
 *
 *   If supplied for a certain column name (inferred from data or given by [header]),
 *   the parser will parse the column with the specified name as the specified type, else it will infer the type.
 *
 *   e.g. `colTypes = `[<code>mapOf</code>][mapOf]`("colName" `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>Int</code>][org.jetbrains.kotlinx.dataframe.io.ColType.Int]`)`.
 *   You can also set [<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.`[<code>DEFAULT</code>][ColType.DEFAULT]` `[<code>to</code>][to]` `[<code>ColType</code>][org.jetbrains.kotlinx.dataframe.io.ColType]`.X`
 *   to set a _default_ column type, like [<code>ColType.String</code>][org.jetbrains.kotlinx.dataframe.io.ColType.String].
 * @param skipLines The number of lines to skip before reading the header and data. Default: `0`.
 *
 *   Useful for files with metadata, or comments at the beginning, or to give a custom [header].
 * @param readLines The maximum number of lines to read from the data. Default: `null`.
 *
 *   If `null`, all lines will be read.
 * @param parserOptions Optional [<code>parsing options</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions] for columns initially read as [<code>String</code>][String].
 *   Default: `null`.
 *
 *   Can configure locale, date format, double parsing, skipping types, etc.
 *
 *   If [parserOptions] or any of the arguments are `null`, the global parser configuration
 *   ([<code>DataFrame.parser</code>][org.jetbrains.kotlinx.dataframe.api.parser]) will be queried.
 *
 *   The only exceptions are:
 *   - [<code>nullStrings</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions.nullStrings], which, if `null`,
 *   will take the global setting + [<code>["", "NA", "N/A", "null", "NULL", "None", "none", "NIL", "nil"]</code>][org.jetbrains.kotlinx.dataframe.io.DEFAULT_DELIM_NULL_STRINGS].
 *   - [<code>skipTypes</code>][org.jetbrains.kotlinx.dataframe.api.ParserOptions.skipTypes], which will always add [<code>typesDeephavenAlreadyParses</code>][org.jetbrains.kotlinx.dataframe.impl.io.typesDeephavenAlreadyParses] to
 *   the given types or the global setting.
 * @param ignoreEmptyLines Whether to skip intermediate empty lines. Default: `false`.
 *
 *   If `false`, empty lines will be interpreted as having _empty_ values if [allowMissingColumns].
 * @param allowMissingColumns Whether to allow rows with fewer columns than the header. Default: `true`.
 *
 *   If `true`, rows that are too short will be interpreted as _empty_ values.
 * @param ignoreExcessColumns Whether to ignore excess columns in rows with more columns than the header.
 *   Default: `true`.
 *
 *   If `true`, rows that are too long will have those columns dropped.
 * @param quote The quote character. Default: `"`.
 *
 *   Used when field- or line delimiters should be interpreted as literal text.
 *
 *   For example: `123,"hello, there",456,` would correspond to: `123`; `hello, there`; `456`.
 * @param ignoreSurroundingSpaces Whether to ignore leading and trailing blanks around non-quoted fields.
 *   Default: `true`.
 * @param trimInsideQuoted Whether to ignore leading and trailing blanks inside quoted fields.
 *   Default: `false`.
 * @param parseParallel Whether to parse the data in parallel. Default: `true`.
 *
 *   If `true`, the data will be read and parsed in parallel by the Deephaven parser.
 *   This is usually faster but can be turned off for debugging.
 * @param adjustCsvSpecs Optional extra [<code>CsvSpecs</code>][io.deephaven.csv.CsvSpecs] configuration. Default: `{ it }`.
 *
 *   Before instantiating the [<code>CsvSpecs</code>][io.deephaven.csv.CsvSpecs],
 *   the [<code>CsvSpecs.Builder</code>][io.deephaven.csv.CsvSpecs.Builder] will be passed to this lambda.
 *   This will allow you to configure/overwrite any CSV / TSV parsing options.
 */
public fun DataFrame.Companion.readDelim(
    inputStream: InputStream,
    delimiter: Char = DELIM_DELIMITER,
    header: List<String> = HEADER,
    charset: Charset? = CHARSET,
    hasFixedWidthColumns: Boolean = HAS_FIXED_WIDTH_COLUMNS,
    fixedColumnWidths: List<Int> = FIXED_COLUMN_WIDTHS,
    colTypes: Map<String, ColType> = COL_TYPES,
    skipLines: Long = SKIP_LINES,
    readLines: Long? = READ_LINES,
    parserOptions: ParserOptions? = PARSER_OPTIONS,
    ignoreEmptyLines: Boolean = IGNORE_EMPTY_LINES,
    allowMissingColumns: Boolean = ALLOW_MISSING_COLUMNS,
    ignoreExcessColumns: Boolean = IGNORE_EXCESS_COLUMNS,
    quote: Char = QUOTE,
    ignoreSurroundingSpaces: Boolean = IGNORE_SURROUNDING_SPACES,
    trimInsideQuoted: Boolean = TRIM_INSIDE_QUOTED,
    parseParallel: Boolean = PARSE_PARALLEL,
    compression: Compression<*> = COMPRESSION,
    adjustCsvSpecs: AdjustCsvSpecs = ADJUST_CSV_SPECS,
): DataFrame<*> =
    readDelimImpl(
        inputStream = inputStream,
        delimiter = delimiter,
        header = header,
        charset = charset,
        hasFixedWidthColumns = hasFixedWidthColumns,
        fixedColumnWidths = fixedColumnWidths,
        colTypes = colTypes,
        skipLines = skipLines,
        readLines = readLines,
        parserOptions = parserOptions,
        ignoreEmptyLines = ignoreEmptyLines,
        allowMissingColumns = allowMissingColumns,
        ignoreExcessColumns = ignoreExcessColumns,
        quote = quote,
        ignoreSurroundingSpaces = ignoreSurroundingSpaces,
        trimInsideQuoted = trimInsideQuoted,
        parseParallel = parseParallel,
        compression = compression,
        adjustCsvSpecs = adjustCsvSpecs,
    )

// region deprecations

@Deprecated(READ_DELIM_BINARY_COMPATIBILITY, level = DeprecationLevel.HIDDEN)
public fun DataFrame.Companion.readDelim(
    path: Path,
    delimiter: Char = DELIM_DELIMITER,
    header: List<String> = HEADER,
    hasFixedWidthColumns: Boolean = HAS_FIXED_WIDTH_COLUMNS,
    fixedColumnWidths: List<Int> = FIXED_COLUMN_WIDTHS,
    colTypes: Map<String, ColType> = COL_TYPES,
    skipLines: Long = SKIP_LINES,
    readLines: Long? = READ_LINES,
    parserOptions: ParserOptions? = PARSER_OPTIONS,
    ignoreEmptyLines: Boolean = IGNORE_EMPTY_LINES,
    allowMissingColumns: Boolean = ALLOW_MISSING_COLUMNS,
    ignoreExcessColumns: Boolean = IGNORE_EXCESS_COLUMNS,
    quote: Char = QUOTE,
    ignoreSurroundingSpaces: Boolean = IGNORE_SURROUNDING_SPACES,
    trimInsideQuoted: Boolean = TRIM_INSIDE_QUOTED,
    parseParallel: Boolean = PARSE_PARALLEL,
    compression: Compression<*> = Compression.of(path),
): DataFrame<*> =
    readDelim(
        path,
        delimiter,
        header,
        CHARSET,
        hasFixedWidthColumns,
        fixedColumnWidths,
        colTypes,
        skipLines,
        readLines,
        parserOptions,
        ignoreEmptyLines,
        allowMissingColumns,
        ignoreExcessColumns,
        quote,
        ignoreSurroundingSpaces,
        trimInsideQuoted,
        parseParallel,
        compression,
    )

@Deprecated(READ_DELIM_BINARY_COMPATIBILITY, level = DeprecationLevel.HIDDEN)
public fun DataFrame.Companion.readDelim(
    file: File,
    delimiter: Char = DELIM_DELIMITER,
    header: List<String> = HEADER,
    hasFixedWidthColumns: Boolean = HAS_FIXED_WIDTH_COLUMNS,
    fixedColumnWidths: List<Int> = FIXED_COLUMN_WIDTHS,
    colTypes: Map<String, ColType> = COL_TYPES,
    skipLines: Long = SKIP_LINES,
    readLines: Long? = READ_LINES,
    parserOptions: ParserOptions? = PARSER_OPTIONS,
    ignoreEmptyLines: Boolean = IGNORE_EMPTY_LINES,
    allowMissingColumns: Boolean = ALLOW_MISSING_COLUMNS,
    ignoreExcessColumns: Boolean = IGNORE_EXCESS_COLUMNS,
    quote: Char = QUOTE,
    ignoreSurroundingSpaces: Boolean = IGNORE_SURROUNDING_SPACES,
    trimInsideQuoted: Boolean = TRIM_INSIDE_QUOTED,
    parseParallel: Boolean = PARSE_PARALLEL,
    compression: Compression<*> = Compression.of(file),
): DataFrame<*> =
    readDelim(
        file,
        delimiter,
        header,
        CHARSET,
        hasFixedWidthColumns,
        fixedColumnWidths,
        colTypes,
        skipLines,
        readLines,
        parserOptions,
        ignoreEmptyLines,
        allowMissingColumns,
        ignoreExcessColumns,
        quote,
        ignoreSurroundingSpaces,
        trimInsideQuoted,
        parseParallel,
        compression,
    )

@Deprecated(READ_DELIM_BINARY_COMPATIBILITY, level = DeprecationLevel.HIDDEN)
public fun DataFrame.Companion.readDelim(
    url: URL,
    delimiter: Char = DELIM_DELIMITER,
    header: List<String> = HEADER,
    hasFixedWidthColumns: Boolean = HAS_FIXED_WIDTH_COLUMNS,
    fixedColumnWidths: List<Int> = FIXED_COLUMN_WIDTHS,
    colTypes: Map<String, ColType> = COL_TYPES,
    skipLines: Long = SKIP_LINES,
    readLines: Long? = READ_LINES,
    parserOptions: ParserOptions? = PARSER_OPTIONS,
    ignoreEmptyLines: Boolean = IGNORE_EMPTY_LINES,
    allowMissingColumns: Boolean = ALLOW_MISSING_COLUMNS,
    ignoreExcessColumns: Boolean = IGNORE_EXCESS_COLUMNS,
    quote: Char = QUOTE,
    ignoreSurroundingSpaces: Boolean = IGNORE_SURROUNDING_SPACES,
    trimInsideQuoted: Boolean = TRIM_INSIDE_QUOTED,
    parseParallel: Boolean = PARSE_PARALLEL,
    compression: Compression<*> = Compression.of(url),
): DataFrame<*> =
    readDelim(
        url,
        delimiter,
        header,
        CHARSET,
        hasFixedWidthColumns,
        fixedColumnWidths,
        colTypes,
        skipLines,
        readLines,
        parserOptions,
        ignoreEmptyLines,
        allowMissingColumns,
        ignoreExcessColumns,
        quote,
        ignoreSurroundingSpaces,
        trimInsideQuoted,
        parseParallel,
        compression,
    )

@Deprecated(READ_DELIM_BINARY_COMPATIBILITY, level = DeprecationLevel.HIDDEN)
public fun DataFrame.Companion.readDelim(
    fileOrUrl: String,
    delimiter: Char = DELIM_DELIMITER,
    header: List<String> = HEADER,
    hasFixedWidthColumns: Boolean = HAS_FIXED_WIDTH_COLUMNS,
    fixedColumnWidths: List<Int> = FIXED_COLUMN_WIDTHS,
    colTypes: Map<String, ColType> = COL_TYPES,
    skipLines: Long = SKIP_LINES,
    readLines: Long? = READ_LINES,
    parserOptions: ParserOptions? = PARSER_OPTIONS,
    ignoreEmptyLines: Boolean = IGNORE_EMPTY_LINES,
    allowMissingColumns: Boolean = ALLOW_MISSING_COLUMNS,
    ignoreExcessColumns: Boolean = IGNORE_EXCESS_COLUMNS,
    quote: Char = QUOTE,
    ignoreSurroundingSpaces: Boolean = IGNORE_SURROUNDING_SPACES,
    trimInsideQuoted: Boolean = TRIM_INSIDE_QUOTED,
    parseParallel: Boolean = PARSE_PARALLEL,
    compression: Compression<*> = Compression.of(fileOrUrl),
): DataFrame<*> =
    readDelim(
        fileOrUrl,
        delimiter,
        header,
        CHARSET,
        hasFixedWidthColumns,
        fixedColumnWidths,
        colTypes,
        skipLines,
        readLines,
        parserOptions,
        ignoreEmptyLines,
        allowMissingColumns,
        ignoreExcessColumns,
        quote,
        ignoreSurroundingSpaces,
        trimInsideQuoted,
        parseParallel,
        compression,
    )

@Deprecated(READ_DELIM_BINARY_COMPATIBILITY, level = DeprecationLevel.HIDDEN)
public fun DataFrame.Companion.readDelim(
    inputStream: InputStream,
    delimiter: Char = DELIM_DELIMITER,
    header: List<String> = HEADER,
    hasFixedWidthColumns: Boolean = HAS_FIXED_WIDTH_COLUMNS,
    fixedColumnWidths: List<Int> = FIXED_COLUMN_WIDTHS,
    colTypes: Map<String, ColType> = COL_TYPES,
    skipLines: Long = SKIP_LINES,
    readLines: Long? = READ_LINES,
    parserOptions: ParserOptions? = PARSER_OPTIONS,
    ignoreEmptyLines: Boolean = IGNORE_EMPTY_LINES,
    allowMissingColumns: Boolean = ALLOW_MISSING_COLUMNS,
    ignoreExcessColumns: Boolean = IGNORE_EXCESS_COLUMNS,
    quote: Char = QUOTE,
    ignoreSurroundingSpaces: Boolean = IGNORE_SURROUNDING_SPACES,
    trimInsideQuoted: Boolean = TRIM_INSIDE_QUOTED,
    parseParallel: Boolean = PARSE_PARALLEL,
    compression: Compression<*> = COMPRESSION,
    adjustCsvSpecs: AdjustCsvSpecs = ADJUST_CSV_SPECS,
): DataFrame<*> =
    readDelim(
        inputStream,
        delimiter,
        header,
        CHARSET,
        hasFixedWidthColumns,
        fixedColumnWidths,
        colTypes,
        skipLines,
        readLines,
        parserOptions,
        ignoreEmptyLines,
        allowMissingColumns,
        ignoreExcessColumns,
        quote,
        ignoreSurroundingSpaces,
        trimInsideQuoted,
        parseParallel,
        compression,
        adjustCsvSpecs,
    )

// endregion
