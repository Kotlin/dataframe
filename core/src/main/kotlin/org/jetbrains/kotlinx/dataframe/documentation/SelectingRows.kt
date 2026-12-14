package org.jetbrains.kotlinx.dataframe.documentation

import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.DataRow
import org.jetbrains.kotlinx.dataframe.RowFilter
import org.jetbrains.kotlinx.dataframe.RowValueFilter
import org.jetbrains.kotlinx.dataframe.api.count
import org.jetbrains.kotlinx.dataframe.api.diff
import org.jetbrains.kotlinx.dataframe.api.drop
import org.jetbrains.kotlinx.dataframe.api.filter
import org.jetbrains.kotlinx.dataframe.api.first
import org.jetbrains.kotlinx.dataframe.api.format
import org.jetbrains.kotlinx.dataframe.api.gather
import org.jetbrains.kotlinx.dataframe.api.update
import org.jetbrains.kotlinx.dataframe.index

/**
 * ## Selecting Rows
 *
 * Selecting rows that satisfy a "Row Condition" ({@include [DocumentationUrls.DataRow.RowConditions]})
 * can occur in the following two types of operations:
 * - Selecting entire rows ({@include [RowConditionLink]}), for instance in [filter], [drop], [first], and [count]
 * (using [RowFilter]).
 * - Selecting parts of rows using a `where` operation after selecting columns ({@include [RowValueConditionLink]}),
 * such as with [update], [gather], and [format]
 * (using [RowValueFilter]).
 *
 * A Row Condition is similar to a {@include [RowExpressionsLink]} but expects a [Boolean] as result.
 */
internal interface SelectingRows {

    /**
     * {@comment
     *    Row filter KDoc-snippet.
     *    Include it into KDoc with `@include [SelectingRows.RowFilterSnippet]`.
     * }
     *
     * The [predicate\] is a [RowFilter] — a lambda that receives each [DataRow] as both `this` and `it`
     * and is expected to return a [Boolean] value.
     *
     * It allows you to define conditions using the row's values directly,
     * including through [extension properties][AccessApis.ExtensionPropertiesApi]
     * for convenient and type-safe access.
     *
     * For more information, {@include [DocumentationUrls.DataRow.RowFilter]}
     */
    @ExcludeFromSources
    typealias RowFilterSnippet = Nothing

    /**
     * {@comment
     *    Row filter KDoc-snippet.
     *    Include it into KDoc with `@include [SelectingRows.RowValueFilterSnippet]`.
     * }
     *
     * The [predicate\] is a [RowValueFilter] — a lambda that receives each [DataRow] as `this` and
     * the given value as `it`
     * and is expected to return a [Boolean] value.
     *
     * It allows you to define conditions using the row's values directly,
     * including through [extension properties][AccessApis.ExtensionPropertiesApi]
     * for convenient and type-safe access.
     *
     * For more information, {@include [DocumentationUrls.DataRow.RowValueFilter]}
     */
    @ExcludeFromSources
    typealias RowValueFilterSnippet = Nothing

    /*
     * The key for a @set that will define the operation name for the examples below.
     * Make sure to [alias][your examples].
     */
    @ExcludeFromSources
    typealias FIRST_OPERATION = Nothing

    /*
     * The key for a @set that will define the operation name for the examples below.
     * Make sure to [alias][your examples].
     */
    @ExcludeFromSources
    typealias SECOND_OPERATION = Nothing

    /** {@set [FIRST_OPERATION] operation}{@set [SECOND_OPERATION] where} */
    @ExcludeFromSources
    typealias SetDefaultOperationArg = Nothing

    /*
     * The key for a `@set` that defines which rows the operation takes (`first` or `last`).
     */
    @ExcludeFromSources
    typealias WHICH_ROWS = Nothing

    /**
     * {@comment
     *    Column types after a row slice. Include it into KDoc with `@include [SelectingRows.SlicedColumnTypesSnippet]`,
     *    setting [WHICH_ROWS] to `first` or `last`.
     * }
     *
     * If the number of rows to take is greater than or equal to the number of rows, the whole [DataFrame]
     * is returned as it is.
     * Otherwise, each column keeps its runtime type except for nullability: a nullable column
     * whose `{@get [WHICH_ROWS] first}` values contain no `null` becomes non-nullable at runtime;
     * the compile-time type is not affected.
     *
     * When the number of rows to take is `0`, the result has no rows but keeps all columns:
     * a column group keeps its nested columns, and a frame column keeps its schema.
     */
    @ExcludeFromSources
    typealias SlicedColumnTypesSnippet = Nothing

    /** [Entire-Row Condition][EntireRowCondition.WithExample] */
    @ExcludeFromSources
    typealias RowConditionLink = Nothing

    /** Filter or find rows to operate on using a [row filter][RowFilter]. */
    interface EntireRowCondition {

        /**
         * {@include [EntireRowCondition]}
         *
         * For example:
         *
         * `df.`{@get [FIRST_OPERATION]}` { `[index][index]`() % 2 == 0 }`
         *
         * `df.`{@get [FIRST_OPERATION]}` { `[diff][diff]` { age } == 0 }`
         * @include [SetDefaultOperationArg]
         */
        typealias WithExample = Nothing
    }

    /** [Row-Value Condition][RowValueCondition.WithExample] */
    @ExcludeFromSources
    typealias RowValueConditionLink = Nothing

    /**
     * Filter or find rows to operate on after [selecting columns][SelectingColumns] using a
     * [row value filter][RowValueFilter].
     */
    interface RowValueCondition {

        /**
         * {@include [RowValueCondition]}
         *
         * For example:
         *
         * `df.`{@get [FIRST_OPERATION]}` { length }.`{@get [SECOND_OPERATION]}` { it > 10.0 }`
         *
         * `df.`{@get [FIRST_OPERATION]}` { `[cols][org.jetbrains.kotlinx.dataframe.api.ColumnsSelectionDsl.cols]`(1..5) }.`{@get [SECOND_OPERATION]}` { `[index][index]`() > 4 && city != "Paris" }`
         * @include [SetDefaultOperationArg]
         */
        typealias WithExample = Nothing
    }
}

/** [Row Condition][SelectingRows] */
@ExcludeFromSources
internal typealias RowConditionLink = Nothing
