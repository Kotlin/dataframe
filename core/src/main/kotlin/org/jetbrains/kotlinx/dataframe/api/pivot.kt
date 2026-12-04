package org.jetbrains.kotlinx.dataframe.api

import org.jetbrains.kotlinx.dataframe.ColumnsSelector
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.DataRow
import org.jetbrains.kotlinx.dataframe.RowExpression
import org.jetbrains.kotlinx.dataframe.RowFilter
import org.jetbrains.kotlinx.dataframe.Selector
import org.jetbrains.kotlinx.dataframe.aggregation.Aggregatable
import org.jetbrains.kotlinx.dataframe.aggregation.AggregateBody
import org.jetbrains.kotlinx.dataframe.aggregation.AggregateDsl
import org.jetbrains.kotlinx.dataframe.aggregation.AggregateDslDocs
import org.jetbrains.kotlinx.dataframe.aggregation.AggregateGroupedDsl
import org.jetbrains.kotlinx.dataframe.annotations.AccessApiOverload
import org.jetbrains.kotlinx.dataframe.annotations.Interpretable
import org.jetbrains.kotlinx.dataframe.annotations.Refine
import org.jetbrains.kotlinx.dataframe.annotations.StringApiInterpretable
import org.jetbrains.kotlinx.dataframe.api.GroupByDocs.Grammar
import org.jetbrains.kotlinx.dataframe.api.Select.SelectSelectingOptions
import org.jetbrains.kotlinx.dataframe.columns.ColumnGroup
import org.jetbrains.kotlinx.dataframe.columns.ColumnReference
import org.jetbrains.kotlinx.dataframe.columns.ColumnSet
import org.jetbrains.kotlinx.dataframe.columns.ColumnsResolver
import org.jetbrains.kotlinx.dataframe.columns.FrameColumn
import org.jetbrains.kotlinx.dataframe.columns.toColumnSet
import org.jetbrains.kotlinx.dataframe.documentation.CommonStatisticsDocs
import org.jetbrains.kotlinx.dataframe.documentation.DocumentationUrls
import org.jetbrains.kotlinx.dataframe.documentation.DslGrammarLink
import org.jetbrains.kotlinx.dataframe.documentation.ExcludeFromSources
import org.jetbrains.kotlinx.dataframe.documentation.Indent
import org.jetbrains.kotlinx.dataframe.documentation.LineBreak
import org.jetbrains.kotlinx.dataframe.documentation.SelectingColumns
import org.jetbrains.kotlinx.dataframe.documentation.SelectingColumns.CSDslLink
import org.jetbrains.kotlinx.dataframe.impl.aggregation.PivotGroupByImpl
import org.jetbrains.kotlinx.dataframe.impl.aggregation.PivotImpl
import org.jetbrains.kotlinx.dataframe.impl.aggregation.PivotInAggregateImpl
import org.jetbrains.kotlinx.dataframe.impl.api.PivotChainColumnSet
import org.jetbrains.kotlinx.dataframe.util.DEPRECATED_ACCESS_API
import kotlin.reflect.KProperty

/**
 * Splits the rows of this [DataFrame] and groups them horizontally
 * into new columns based on values from one or several provided [\columns] of the original [DataFrame].
 *
 * Returns a [Pivot] — a dataframe-like structure that contains all unique combinations of key values
 * as columns (or [column groups][ColumnGroup] for multiple keys) with a single row
 * with the corresponding groups for each key combination (each represented as a [DataFrame]).
 *
 * Works like [DataFrame.groupBy] but groups rows horizontally.
 *
 * A [Pivot] can then be:
 * * [reduced][Reducing] into a [DataRow], where each group is collapsed into a single representative row;
 * * [aggregated][Aggregation] into a [DataRow], where each group is transformed into a new row of derived values;
 * * [grouped][Grouping] into a [PivotGroupBy] structure, which combines [pivot] and [groupBy] operations
 *   and then reduced or aggregated into a [DataFrame].
 *
 * @include [PivotedColumnsInline]
 *
 * Check out [Grammar].
 *
 * @include [SelectingColumns.ColumnGroupsAndNestedColumnsSnippet]
 *
 * See [Selecting Columns][SelectingColumns].
 *
 * For more information: {@include [DocumentationUrls.Pivot]}
 */
internal interface PivotDocs {

    /**
     * ## [pivot][pivot] Operation Grammar
     * {@include [LineBreak]}
     * {@include [DslGrammarLink]}
     * {@include [LineBreak]}
     *
     * ### Create [Pivot]
     *
     * [**`pivot`**][pivot]**`(`**`inward: `[`Boolean`][Boolean]**` = true) {  `**`pivotColumns: `[`PivotColumnsSelector`][PivotColumnsSelector]**` }`**
     *
     * ### Reduce [Pivot] into [DataRow]
     *
     * [Pivot][Pivot]`.`[**`minBy`**][Pivot.minBy]**`  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`maxBy`**][Pivot.maxBy]**`  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`first`**][Pivot.first]`  \[ `**` {  `**`rowCondition: `[`RowFilter`][RowFilter]**`  }  `**`]`
     *
     * {@include [Indent]}
     * `| `__`.`__[**`last`**][Pivot.last]`  \[ `**`{  `**`rowCondition: `[`RowFilter`][RowFilter]**`  }  `**`]`
     *
     * {@include [Indent]}
     * `| `__`.`__[**`medianBy`**][Pivot.medianBy]**`  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`percentileBy`**][Pivot.percentileBy]**`(`**`percentile: `[`Double`][Double]**`)  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * __`.`__[**`with`**][ReducedPivot.with]**`  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`values`**][ReducedPivot.values]**`  {  `**`valueColumns: `[`ColumnsSelector`][ColumnsSelector]**` }`**
     *
     * ### Aggregate [Pivot] into [DataRow]
     *
     * [Pivot][Pivot]`.`[**`count`**][Pivot.count]**`()`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`frames`**][Pivot.frames]**`()`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`with`**][Pivot.with]**`  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`values`**][Pivot.values]**`  {  `**`valueColumns: `[`ColumnsSelector`][ColumnsSelector]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`aggregate`**][Pivot.aggregate]**`  {  `**`aggregations: `[`AggregateDsl`][AggregateDsl]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[<aggregation_statistic>][PivotDocs.AggregationStatistics]
     *
     * ### Group [Pivot] into [PivotGroupBy] and reduce / aggregate it
     *
     * [Pivot][Pivot]`.`[**`groupBy`**][Pivot.groupBy]**`  {  `**`columns: `[`ColumnsSelector`][ColumnsSelector]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`groupByOther`**][Pivot.groupByOther]**`()`**
     *
     * {@include [Indent]}
     * `\[ `__`.`__[**`default`**][PivotGroupBy.default]**`(`**`defaultValue`**`) `**`]`
     *
     * {@include [Indent]}
     * `| `__`.`__[<pivot_groupBy_reducer>][PivotGroupByDocs.Reducing]
     *
     * {@include [Indent]}
     * `| `__`.`__[<pivot_groupBy_aggregator>][PivotGroupByDocs.Aggregation]
     *
     * Check out [PivotGroupBy Grammar][PivotGroupByDocs.Grammar] for more information.
     */
    typealias Grammar = Nothing

    /**
     * ### [Pivot] reducing
     *
     * Each [Pivot] group can be collapsed into a single row and then concatenated
     * into a new [DataRow] with these row values (or their derived representation)
     * with [pivot] keys as top-level columns or as [column groups][ColumnGroup].
     *
     * Reducing is a specific case of [aggregation][Aggregation].
     *
     * First, choose a [Pivot] reducing method:
     * * [first][Pivot.first], [last][Pivot.last] — take the first or last row
     *   (optionally, the first or last one that satisfies a predicate) of each group;
     * * [minBy][Pivot.minBy] / [maxBy][Pivot.maxBy] — take the row with the minimum or maximum value
     *   of the given [RowExpression] evaluated on rows within each group;
     * * [medianBy][Pivot.medianBy] / [percentileBy][Pivot.percentileBy] — take the row at the position closest
     *   to the estimated median/percentile index of the [RowExpression]'s results calculated on rows within each group.
     *
     * These functions return a [ReducedPivot], which can then be transformed into a new [DataFrame]
     * containing a single combined row (either using the original reduced rows or their transformed versions)
     * through one of the following methods:
     * * [values][ReducedPivot.values] — creates a new row containing the values
     *   from the reduced rows in the selected columns and produces a [DataRow] of
     *   these values;
     * * [with][ReducedPivot.with] — computes a new value for each reduced row using a [RowExpression],
     *   and produces a [DataRow] containing these computed values.
     *
     * Each method returns a new [DataRow] with [pivot] keys as top-level columns
     * (or as [column groups][ColumnGroup]) and values composed of the reduced results from each group.
     *
     * Check out [`Pivot grammar`][Grammar].
     *
     * For more information: {@include [DocumentationUrls.PivotReducing]}
     */
    typealias Reducing = Nothing

    /**
     * {@comment Note about the [ReducedPivot] methods being the final step of [Reducing]. KDoc-snippet.}
     *
     * This is the final step of [Pivot reducing][Reducing].
     * A [ReducedPivot] is created by a reducing method, like [first][Pivot.first], [last][Pivot.last],
     * [minBy][Pivot.minBy], [maxBy][Pivot.maxBy], [medianBy][Pivot.medianBy], or
     * [percentileBy][Pivot.percentileBy], which selects at most one row in each [pivot] group.
     *
     * If no row is selected in a group (for example, if no row of the group satisfies
     * the predicate of [first][Pivot.first]), the [pivot] key of this group is still present
     * in the resulting [DataRow], but all the values under it are `null`.
     *
     * Check out [`Pivot grammar`][PivotDocs.Grammar].
     */
    @ExcludeFromSources
    typealias ReducedPivotFinalStepSnippet = Nothing

    /**
     * {@comment Note about the structure of the [ReducedPivot.values] result. KDoc-snippet.}
     *
     * If a single column is taken, its value is stored directly under the [pivot] key.
     * If several columns are taken and `separate` is `false` (the default), the value of each [pivot] key
     * is a row with the values of these columns; if `separate` is `true`, the results are grouped
     * by the names of these columns first, and by the [pivot] keys second.
     */
    @ExcludeFromSources
    typealias ReducedPivotValuesStructureSnippet = Nothing

    /**
     * ### [Pivot] aggregation
     *
     * Each [Pivot] group can be aggregated — that is, transformed into a new value, [DataRow], or [DataFrame] —
     * and then concatenated into a single [DataRow] composed of these aggregated results,
     * with [pivot] keys as top-level columns or as [column groups][ColumnGroup].
     *
     * The following aggregation methods are available:
     * * [frames][Pivot.frames] — returns this [Pivot] as a [DataRow] with pivot keys as columns
     *   (or [column groups][ColumnGroup]) and corresponding groups stored as [FrameColumn]s;
     * * [values][Pivot.values] — creates a [DataRow] containing values collected into a single [List]
     *   from all rows of each group for the selected columns
     *   (values from [column groups][ColumnGroup] are collected into a [DataFrame]);
     * * [count][Pivot.count] — creates a [DataRow] containing the pivot key columns and an additional column
     *   with the number of rows in each corresponding group;
     * * [with][Pivot.with] — creates a [DataRow] containing values computed using a [RowExpression]
     *   across all rows of each group.
     *   Values of the [DataRow] type are collected into a [DataFrame], and the resulting column is a [FrameColumn].
     *   Values of other types are collected into a [List], and the resulting column is a [DataColumn] of [List];
     * * [aggregate][Pivot.aggregate] — performs a set of custom aggregations using [AggregateDsl],
     *   allowing computation of one or more derived values per group;
     * * [Various aggregation statistics][AggregationStatistics] — predefined shortcuts
     *   for common statistical aggregations such as [sum][Pivot.sum], [mean][Pivot.mean],
     *   [median][Pivot.median], and others.
     *
     * Each of these methods returns a new [DataRow] with [pivot] keys as top-level columns
     * (or as [column groups][ColumnGroup]) and values representing the aggregated results of each group.
     *
     * Check out [`Pivot grammar`][Grammar].
     *
     * For more information: {@include [DocumentationUrls.PivotAggregation]}
     */
    typealias Aggregation = Nothing

    /**
     * ### [Pivot] grouping
     *
     * [Pivot] can be grouped with [groupBy][Pivot.groupBy] method. It will produce a [PivotGroupBy].
     *
     * @include [PivotGroupByDocs.CommonDescription]
     */
    typealias Grouping = Nothing

    /**
     * ### [Pivot] aggregation statistics
     *
     * Provides predefined shortcuts for the most common statistical aggregation operations
     * that can be applied to each group within a [Pivot].
     *
     * Each function computes a statistic across the rows of a group and returns the result as
     * a new row of computed values in the resulting [DataFrame].
     *
     * * [count][Pivot.count] — calculate the number of rows in each group
     *   (optionally counting only rows that satisfy the given predicate);
     * * [max][Pivot.max] / [maxOf][Pivot.maxOf] / [maxFor][Pivot.maxFor] —
     *   calculate the maximum of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [min][Pivot.min] / [minOf][Pivot.minOf] / [minFor][Pivot.minFor] —
     *   calculate the minimum of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [sum][Pivot.sum] / [sumOf][Pivot.sumOf] / [sumFor][Pivot.sumFor] —
     *   calculate the sum of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [mean][Pivot.mean] / [meanOf][Pivot.meanOf] / [meanFor][Pivot.meanFor] —
     *   calculate the mean (average) of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [std][Pivot.std] / [stdOf][Pivot.stdOf] / [stdFor][Pivot.stdFor] —
     *   calculate the standard deviation of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [median][Pivot.median] / [medianOf][Pivot.medianOf] / [medianFor][Pivot.medianFor] —
     *   calculate the median of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [percentile][Pivot.percentile] / [percentileOf][Pivot.percentileOf] / [percentileFor][Pivot.percentileFor] —
     *   calculate a specified percentile of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group.
     *
     * For more information: {@include [DocumentationUrls.PivotStatistics]}
     */
    typealias AggregationStatistics = Nothing

    /**
     * Pivoted columns can also be created inline
     * (e.g. by creating a new column using [expr] or simply renaming the old one
     * using [named]):
     * ```kotlin
     * // Create a new column "newName" based on existing "oldName" values
     * // and pivot it:
     * df.pivot { expr("newName") { oldName.drop(5) } }
     * ```
     */
    @ExcludeFromSources
    typealias PivotedColumnsInline = Nothing

    /**
     * @param [\inward] Defines whether the generated columns are nested under a supercolumn:
     *   - `true` — pivot key columns are nested under a supercolumn named after
     *     the original pivoted column (independently for multiple pivoted columns);
     *   - `false` — pivot key columns are not nested (i.e., placed at the top level);
     *   - `null` (default) — inferred automatically: `true` for multiple pivoted columns
     *     or when the [Pivot] has been grouped; `false` otherwise.
     */
    @ExcludeFromSources
    typealias InwardKDocs = Nothing

    /**
     * @param [\inward] Defines whether the generated columns are nested under a supercolumn:
     *   - `true` (default) — pivot key columns are nested under a supercolumn named after
     *     the original pivoted column (independently for multiple pivoted columns);
     *   - `false` — pivot key columns are not nested (i.e., placed at the top level);
     */
    @ExcludeFromSources
    typealias InwardKDocsForGrouped = Nothing
}

/** {@set [SelectingColumns.OPERATION] [pivot][pivot]} */
@ExcludeFromSources
private typealias SetPivotOperationArg = Nothing

/**
 * A specialized [ColumnsSelectionDsl] that allows specifying [pivot] key ordering
 * using the [then] function.
 *
 * @include [PivotDslDocs]
 */
public interface PivotDsl<out T> : ColumnsSelectionDsl<T> {

    /**
     * @include [ThenDocs]
     */
    @Interpretable("PivotThenColumnsResolver")
    public infix fun <C> ColumnsResolver<C>.then(other: ColumnsResolver<C>): ColumnSet<C> =
        PivotChainColumnSet(this, other)

    /**
     * @include [ThenDocs]
     */
    public infix fun <C> String.then(other: ColumnsResolver<C>): ColumnSet<C> = toColumnOf<C>() then other

    /**
     * @include [ThenDocs]
     */
    public infix fun <C> ColumnsResolver<C>.then(other: String): ColumnSet<C> = this then other.toColumnOf()

    /**
     * @include [ThenDocs]
     */
    public infix fun String.then(other: String): ColumnSet<Any?> = toColumnAccessor() then other.toColumnAccessor()

    /**
     * Specifies the ordering of the [pivot] key columns.
     *
     * In the resulting [Pivot], the receiver column (or columns) will appear
     * one level above the keys from columns provided by [\other].
     *
     * For more information: {@include [DocumentationUrls.Pivot]}
     *
     * @receiver pivot key column(s) that appear **above** in the hierarchy.
     * @param [\other] pivot key column(s) that appear **below** (as child keys of the receiver
     * columns keys) in the hierarchy.
     * @return A special [ColumnSet] representing the hierarchical pivot key ordering.
     */
    @ExcludeFromSources
    private typealias ThenDocs = Nothing

    @Deprecated(DEPRECATED_ACCESS_API)
    @AccessApiOverload
    public infix fun <C> KProperty<C>.then(other: ColumnsResolver<C>): ColumnSet<C> = toColumnAccessor() then other

    @Deprecated(DEPRECATED_ACCESS_API)
    @AccessApiOverload
    public infix fun <C> ColumnsResolver<C>.then(other: KProperty<C>): ColumnSet<C> = this then other.toColumnAccessor()

    @Deprecated(DEPRECATED_ACCESS_API)
    @AccessApiOverload
    public infix fun <C> KProperty<C>.then(other: KProperty<C>): ColumnSet<C> =
        toColumnAccessor() then other.toColumnAccessor()

    @Deprecated(DEPRECATED_ACCESS_API)
    @AccessApiOverload
    public infix fun <C> KProperty<C>.then(other: String): ColumnSet<C> = toColumnAccessor() then other.toColumnOf()

    @Deprecated(DEPRECATED_ACCESS_API)
    @AccessApiOverload
    public infix fun <C> String.then(other: KProperty<C>): ColumnSet<C> = toColumnOf<C>() then other.toColumnAccessor()
}

/**
 * [PivotDsl] defines how key columns are selected and structured in a [pivot]:
 * * [pivot] with a single key column produces a [Pivot] containing one column for each unique key
 *   (i.e., key column unique values) with the corresponding group;
 * * [pivot] with multiple keys combined using [and] produces a [Pivot]
 *   with independent [column groups][ColumnGroup] for each key column, each having subcolumns
 *   with the keys corresponding to their unique values;
 * * [pivot] with multiple keys ordered using [then] produces a [Pivot]
 *   with nested [column groups][ColumnGroup], representing a hierarchical structure of
 *   keys combinations from the pivoted columns — i.e., one group per unique key combination.
 *
 * See {@include [CSDslLink]}.
 *
 * ### Examples
 * ```kotlin
 * // Pivot by the "city" column
 * df.pivot { city }
 *
 * // Independent pivot by "city" and "lastName" (from the "name" column group)
 * df.pivot { city and name.lastName }
 *
 * // Hierarchical pivot by two columns with composite ("city", "lastName") keys
 * df.pivot { city then name.lastName }
 * ```
 */
@ExcludeFromSources
private typealias PivotDslDocs = Nothing
// region DataFrame

/**
 * {@include [PivotDocs]}
 * ### This `pivot` Overload
 */
@ExcludeFromSources
private typealias CommonPivotDocs = Nothing
// region pivot

/**
 * @include [CommonPivotDocs]
 * Select or express pivot columns using the [PivotDsl].
 *
 * @include [PivotDslDocs]
 * @include [PivotDocs.InwardKDocs]
 * @param columns The [Pivot Columns Selector][PivotColumnsSelector] that defines which columns are used
 * as keys for pivoting and in which order.
 * @return A new [Pivot] containing the unique values of the selected column as new columns
 * (or as [column groups][ColumnGroup] for multiple key columns),
 * with their corresponding groups of rows represented as [DataFrame]s.
 */
@Interpretable("DataFramePivot")
public fun <T> DataFrame<T>.pivot(inward: Boolean? = null, columns: PivotColumnsSelector<T, *>): Pivot<T> =
    PivotImpl(this, columns, inward)

/**
 * @include [CommonPivotDocs]
 * @include [SelectingColumns.ColumnNamesApi]
 * * [pivot] with a single key column produces a [Pivot] containing one column for each unique key
 *   (i.e., key column unique values) with the corresponding group;
 * * [pivot] with multiple keys combined using [and] produces a [Pivot]
 *   with independent [column groups][ColumnGroup] for each key column, each having subcolumns
 *   with the keys corresponding to their unique values;
 *
 * For pivoting by multiple keys combinations from different columns, use the [pivot] overload with [PivotDsl].
 * ### Examples
 * ```kotlin
 * // Pivot by the "city" column
 * df.pivot("city")
 *
 * // Independent pivot by "city" and "lastName"
 * df.pivot("city", "lastName")
 * ```
 * @include [PivotDocs.InwardKDocs]
 * @param columns The [Column Names][String] that define which columns are used
 * as keys for pivoting.
 * @return A new [Pivot] containing the unique values of the selected column as new columns
 * (or as [column groups][ColumnGroup] for multiple key columns),
 * with their corresponding groups of rows represented as [DataFrame]s.
 */
@StringApiInterpretable(interpreter = "DataFramePivot", stringArgument = "columns", targetArgument = "columns")
public fun <T> DataFrame<T>.pivot(vararg columns: String, inward: Boolean? = null): Pivot<T> =
    pivot(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> DataFrame<T>.pivot(vararg columns: ColumnReference<*>, inward: Boolean? = null): Pivot<T> =
    pivot(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> DataFrame<T>.pivot(vararg columns: KProperty<*>, inward: Boolean? = null): Pivot<T> =
    pivot(inward) { columns.toColumnSet() }

// endregion

// region pivotMatches

/**
 * Computes a **presence matrix**
 * (similar to [one-hot encoding](https://en.wikipedia.org/wiki/One-hot#Machine_learning_and_statistics))
 * for the values in the
 * specified [\columns] of this [DataFrame], returning a new [DataFrame] where:
 */
@ExcludeFromSources
internal typealias PivotMatchesCommonDescription = Nothing

/**
 * * **Cells** contain a [Boolean] value indicating whether a row with the corresponding
 *   combination of values (horizontal and vertical) exists in the [DataFrame].
 */
@ExcludeFromSources
internal typealias PivotMatchesResultCellDescription = Nothing

/**
 * {@include [PivotMatchesCommonDescription]}
 * @include [PivotGroupByDocs.ResultingMatrixShortcutDescription] {@set [PivotGroupByDocs.GROUPING_COLUMNS] remaining}
 * @include [PivotMatchesResultCellDescription]
 *
 * This function combines [pivot][DataFrame.pivot], [groupByOther][Pivot.groupByOther],
 * and [matches][PivotGroupBy.matches] operations into a single call.
 *
 * @include [SelectingColumns.ColumnGroupsAndNestedColumnsSnippet]
 *
 * See [Selecting Columns][SelectSelectingOptions].
 *
 * For more information: {@include [DocumentationUrls.PivotMatches]}
 *
 * See also:
 * * [pivotCounts], which performs a similar operation
 *   but counts the number of matching rows instead of checking for their presence
 *   to produce a count matrix.
 *
 * ### This `pivotMatches` Overload
 */
@ExcludeFromSources
internal typealias DataFramePivotMatchesCommonDocs = Nothing

/**
 * @include [DataFramePivotMatchesCommonDocs]
 * Select or express pivot columns using the [PivotDsl].
 *
 * @include [PivotDslDocs]
 * ### Example
 * ```kotlin
 * // Compute whether matching rows exist for all unique values of "city"
 * // and "name" (independently) across all possible combinations
 * // of values in the remaining columns.
 * df.pivotMatches { city and name }
 * ```
 *
 * @param [inward] If `true` (default), the generated pivoted columns are nested inside the original column;
 *               if `false`, they are placed at the top level.
 * @param [columns] The [Pivot Columns Selector][PivotColumnsSelector] that defines which columns are used as [pivot] keys for the operation.
 * @return A new [DataFrame] representing a [Boolean] presence matrix — with grouping key columns as rows,
 *         pivot key values as columns, and `true`/`false` cells indicating existing combinations.
 */
@Refine
@Interpretable("DataFramePivotMatches")
public fun <T> DataFrame<T>.pivotMatches(inward: Boolean = true, columns: PivotColumnsSelector<T, *>): DataFrame<*> =
    pivot(inward, columns).groupByOther().matches()

/**
 * @include [DataFramePivotMatchesCommonDocs]
 * @include [SelectingColumns.ColumnNamesApi]
 *
 * ### Example
 * ```kotlin
 * // Compute whether matching rows exist for all unique values of "city"
 * // and "name" (independently) across all possible combinations
 * // of values in the remaining columns.
 * df.pivotMatches("city", "name")
 * ```
 *
 * @include [PivotDocs.InwardKDocs]
 * @param [columns] The [Column Names][String] that define which columns are used as [pivot] keys for the operation.
 * @return A new [DataFrame] representing a Boolean presence matrix — with grouping key columns as rows,
 *         pivot key values as columns, and `true`/`false` cells indicating existing combinations.
 */
@Refine
@StringApiInterpretable(interpreter = "DataFramePivotMatches", stringArgument = "columns", targetArgument = "columns")
public fun <T> DataFrame<T>.pivotMatches(vararg columns: String, inward: Boolean = true): DataFrame<*> =
    pivotMatches(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> DataFrame<T>.pivotMatches(vararg columns: ColumnReference<*>, inward: Boolean = true): DataFrame<*> =
    pivotMatches(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> DataFrame<T>.pivotMatches(vararg columns: KProperty<*>, inward: Boolean = true): DataFrame<*> =
    pivotMatches(inward) { columns.toColumnSet() }

// endregion

// region pivotCounts

/**
 * Computes a **count matrix** (similar to frequency encoding) for the values in the
 * specified [\columns] of this [DataFrame], returning a new [DataFrame] where:
 */
@ExcludeFromSources
internal typealias PivotCountsCommonDescription = Nothing

/**
 * * **Cells** contain an [Int] value indicating how many rows with the corresponding
 *   combination of values (horizontal and vertical) exist in the [DataFrame].
 */
@ExcludeFromSources
internal typealias PivotCountsResultCellDescription = Nothing

/**
 * {@include [PivotCountsCommonDescription]}
 * @include [PivotGroupByDocs.ResultingMatrixShortcutDescription] {@set [PivotGroupByDocs.GROUPING_COLUMNS] remaining}
 * @include [PivotCountsResultCellDescription]
 *
 * This function combines [pivot][DataFrame.pivot], [groupByOther][Pivot.groupByOther],
 * and [count][PivotGroupBy.count] operations into a single call.
 *
 * @include [SelectingColumns.ColumnGroupsAndNestedColumnsSnippet]
 *
 * See [Selecting Columns][SelectSelectingOptions].
 *
 * For more information: {@include [DocumentationUrls.PivotCounts]}
 *
 * See also: [pivotMatches], which performs a similar operation
 * but checks if there is any matching row instead of counting them
 * to produce a [Boolean] matrix.
 *
 * ### This `pivotCounts` Overload
 */
@ExcludeFromSources
internal typealias DataFramePivotCountsCommonDocs = Nothing

/**
 * @include [DataFramePivotCountsCommonDocs]
 * Select or express pivot columns using the [PivotDsl].
 *
 * @include [PivotDslDocs]
 *
 * ### Example
 * ```kotlin
 * // Compute number of matching rows for all unique values of "city"
 * // and "name" (independently) across all possible combinations
 * // of values in the remaining columns.
 * df.pivotCounts { city and name }
 * ```
 *
 * @include [PivotDocs.InwardKDocs]
 * @param [columns] The [Pivot Columns Selector][PivotColumnsSelector] that defines which columns are used as [pivot] keys for the operation.
 * @return A new [DataFrame] representing a counting matrix — with grouping key columns as rows,
 *         pivot key values as columns, and the number of rows with the corresponding combinations in the cells.
 */
@Refine
@Interpretable("DataFramePivotCounts")
public fun <T> DataFrame<T>.pivotCounts(inward: Boolean = true, columns: PivotColumnsSelector<T, *>): DataFrame<*> =
    pivot(inward, columns).groupByOther().count()

/**
 * @include [DataFramePivotCountsCommonDocs]
 * @include [SelectingColumns.ColumnNamesApi]
 *
 * ### Example
 * ```kotlin
 * // Compute number of matching rows for all unique values of "city"
 * // and "name" (independently) across all possible combinations
 * // of values in the remaining columns.
 * df.pivotCounts("city", "name")
 * ```
 *
 * @include [PivotDocs.InwardKDocs]
 * @param [columns] The [Column Names][String] that define which columns are used as [pivot] keys for the operation.
 * @return A new [DataFrame] representing a counting matrix — with grouping key columns as rows,
 *         pivot key values as columns, and the number of rows with the corresponding combinations in the cells.
 */
@Refine
@StringApiInterpretable(interpreter = "DataFramePivotCounts", stringArgument = "columns", targetArgument = "columns")
public fun <T> DataFrame<T>.pivotCounts(vararg columns: String, inward: Boolean = true): DataFrame<*> =
    pivotCounts(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> DataFrame<T>.pivotCounts(vararg columns: ColumnReference<*>, inward: Boolean = true): DataFrame<*> =
    pivotCounts(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> DataFrame<T>.pivotCounts(vararg columns: KProperty<*>, inward: Boolean = true): DataFrame<*> =
    pivotCounts(inward) { columns.toColumnSet() }

// endregion

// endregion

// region GroupBy

// region pivot

/**
 * Pivots the selected [\columns] of this [GroupBy] groups.
 * Returns a [PivotGroupBy].
 *
 * @include [PivotGroupByDocs.CommonDescription]
 *
 * @include [PivotDocs.PivotedColumnsInline]
 */
@ExcludeFromSources
private typealias PivotForGroupByDocs = Nothing

/**
 * {@include [PivotForGroupByDocs]}
 * ### This `pivot` Overload
 */
@ExcludeFromSources
private typealias CommonPivotForGroupByDocs = Nothing

/**
 * @include [CommonPivotForGroupByDocs]
 * @include [SelectingColumns.ColumnsSelectionDsl.ColumnsSelectionDslWithExample] {@include [SetPivotOperationArg] {@set [SelectingColumns.RECEIVER] <code>`gb`</code>}}
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param [columns] The [Pivot Columns Selector][PivotColumnsSelector] that defines which columns are pivoted.
 * @return A new [PivotGroupBy] that preserves the original [groupBy] key columns
 * and pivots the provided columns.
 */
@Interpretable("GroupByPivot")
public fun <G> GroupBy<*, G>.pivot(inward: Boolean = true, columns: PivotColumnsSelector<G, *>): PivotGroupBy<G> =
    PivotGroupByImpl(this, columns, inward)

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <G> GroupBy<*, G>.pivot(vararg columns: ColumnReference<*>, inward: Boolean = true): PivotGroupBy<G> =
    pivot(inward) { columns.toColumnSet() }

/**
 * @include [CommonPivotForGroupByDocs]
 * @include [SelectingColumns.ColumnsSelectionDsl.ColumnsSelectionDslWithExample] {@include [SetPivotOperationArg] {@set [SelectingColumns.RECEIVER] <code>`gb`</code>}}
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param [columns] The [Column names][String] that define which columns are pivoted.
 * @return A new [PivotGroupBy] that preserves the original [groupBy] key columns
 * and pivots the provided columns.
 */
@StringApiInterpretable(interpreter = "GroupByPivot", stringArgument = "columns", targetArgument = "columns")
public fun <G> GroupBy<*, G>.pivot(vararg columns: String, inward: Boolean = true): PivotGroupBy<G> =
    pivot(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <G> GroupBy<*, G>.pivot(vararg columns: KProperty<*>, inward: Boolean = true): PivotGroupBy<G> =
    pivot(inward) { columns.toColumnSet() }

// endregion

// region pivotMatches

/**
 * Computes a **presence matrix**
 * (similar to [one-hot encoding](https://en.wikipedia.org/wiki/One-hot#Machine_learning_and_statistics))
 * for the values in the
 * specified [\columns] within each group of this [GroupBy], returning a new [DataFrame] where:
 * @include [PivotGroupByDocs.ResultingMatrixShortcutDescription]
 * @include [PivotMatchesResultCellDescription]
 *
 * This function combines [pivot][GroupBy.pivot]
 * and [matches][PivotGroupBy.matches] operations into a single call.
 *
 * @include [SelectingColumns.ColumnGroupsAndNestedColumnsSnippet]
 *
 * See [Selecting Columns][SelectSelectingOptions].
 *
 * For more information: {@include [DocumentationUrls.PivotMatches]}
 *
 * See also: [pivotCounts][GroupBy.pivotCounts], which performs a similar operation
 * but counts the number of matching rows instead of checking for their presence.
 *
 * ### This `pivotMatches` Overload
 */
@ExcludeFromSources
internal typealias GroupByPivotMatchesCommonDocs = Nothing

/**
 * @include [GroupByPivotMatchesCommonDocs]
 * Select or express pivot columns using the [PivotDsl].
 *
 * @include [PivotDslDocs]
 *
 * ### Example
 * ```kotlin
 * // Compute whether matching rows exist for all unique values of "city"
 * // and "name" (independently) across all grouping key combinations
 * gb.pivotMatches { city and name }
 * ```
 *
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param [columns] The [Pivot Columns Selector][PivotColumnsSelector] that defines which columns are used as [pivot] keys for the operation.
 * @return A new [DataFrame] representing a Boolean presence matrix — with grouping key columns as rows,
 *         pivot key values as columns, and `true`/`false` cells indicating existing combinations.
 */
@Refine
@Interpretable("GroupByPivotMatches")
public fun <G> GroupBy<*, G>.pivotMatches(inward: Boolean = true, columns: PivotColumnsSelector<G, *>): DataFrame<*> =
    pivot(inward, columns).matches()

/**
 * @include [GroupByPivotMatchesCommonDocs]
 * @include [SelectingColumns.ColumnNamesApi]
 *
 * ### Example
 * ```kotlin
 * // Compute whether matching rows exist for all unique values of "city"
 * // and "name" (independently) across all grouping key combinations
 * df.pivotMatches("city", "name")
 * ```
 *
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param [columns] The [Column Names][String] that define which columns are used as [pivot] keys for the operation.
 * @return A new [DataFrame] representing a Boolean presence matrix — with grouping key columns as rows,
 *         pivot key values as columns, and `true`/`false` cells indicating existing combinations.
 */
@Refine
@StringApiInterpretable(interpreter = "GroupByPivotMatches", stringArgument = "columns", targetArgument = "columns")
public fun <G> GroupBy<*, G>.pivotMatches(vararg columns: String, inward: Boolean = true): DataFrame<*> =
    pivotMatches(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <G> GroupBy<*, G>.pivotMatches(vararg columns: ColumnReference<*>, inward: Boolean = true): DataFrame<*> =
    pivotMatches(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <G> GroupBy<*, G>.pivotMatches(vararg columns: KProperty<*>, inward: Boolean = true): DataFrame<*> =
    pivotMatches(inward) { columns.toColumnSet() }

// endregion

// region pivotCounts

/**
 * Computes a **count matrix** (similar to frequency encoding) for the values in the
 * specified [\columns] within each group of this [GroupBy], returning a new [DataFrame] where:
 * @include [PivotGroupByDocs.ResultingMatrixShortcutDescription]
 * @include [PivotCountsResultCellDescription]
 *
 * This function combines [pivot][GroupBy.pivot]
 * and [count][PivotGroupBy.count] operations into a single call.
 *
 * @include [SelectingColumns.ColumnGroupsAndNestedColumnsSnippet]
 *
 * See [Selecting Columns][SelectSelectingOptions].
 *
 * For more information: {@include [DocumentationUrls.PivotCounts]}
 *
 * See also: [pivotMatches][GroupBy.pivotMatches], which performs a similar operation
 * but checks if there is any matching row instead of counting them.
 *
 * ### This `pivotCounts` Overload
 */
@ExcludeFromSources
internal typealias GroupByPivotCountsCommonDocs = Nothing

/**
 * @include [GroupByPivotCountsCommonDocs]
 * Select or express pivot columns using the [PivotDsl].
 *
 * @include [PivotDslDocs]
 *
 * ### Example
 * ```kotlin
 * // Compute number of matching rows for all unique values of "city"
 * // and "name" (independently) across all grouping key combinations.
 * df.pivotCounts { city and name }
 * ```
 *
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param [columns] The [Pivot Columns Selector][PivotColumnsSelector] that defines which columns are used as [pivot] keys for the operation.
 * @return A new [DataFrame] representing a counting matrix — with grouping key columns as rows,
 *         pivot key values as columns, and the number of rows with the corresponding combinations in the cells.
 */
@Refine
@Interpretable("GroupByPivotCounts")
public fun <G> GroupBy<*, G>.pivotCounts(inward: Boolean = true, columns: PivotColumnsSelector<G, *>): DataFrame<*> =
    pivot(inward, columns).count()

/**
 * @include [GroupByPivotCountsCommonDocs]
 * @include [SelectingColumns.ColumnNamesApi]
 *
 * ### Example
 * ```kotlin
 * // Compute number of matching rows for all unique values of "city"
 * // and "name" (independently) across all grouping key combinations.
 * df.pivotCounts("city", "name")
 * ```
 *
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param [columns] The [Column Names][String] that define which columns are used as [pivot] keys for the operation.
 * @return A new [DataFrame] representing a counting matrix — with grouping key columns as rows,
 *         pivot key values as columns, and the number of rows with the corresponding combinations in the cells.
 */
@Refine
@StringApiInterpretable(interpreter = "GroupByPivotCounts", stringArgument = "columns", targetArgument = "columns")
public fun <G> GroupBy<*, G>.pivotCounts(vararg columns: String, inward: Boolean = true): DataFrame<*> =
    pivotCounts(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <G> GroupBy<*, G>.pivotCounts(vararg columns: ColumnReference<*>, inward: Boolean = true): DataFrame<*> =
    pivotCounts(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <G> GroupBy<*, G>.pivotCounts(vararg columns: KProperty<*>, inward: Boolean = true): DataFrame<*> =
    pivotCounts(inward) { columns.toColumnSet() }

// endregion

// endregion

// region GroupBy.aggregate

// region pivot

/**
 * Pivots the selected [\columns] within each group for further
 * [pivot aggregations][PivotGroupByDocs.Aggregation].
 *
 * This function itself does not directly modify the result of [aggregate][Grouped.aggregate],
 * but instead creates an intermediate [PivotGroupBy].
 * The resulting [DataFrame] columns produced by its [aggregations][PivotGroupByDocs.Aggregation] are then
 * inserted into the final [DataFrame] returned by [aggregate][Grouped.aggregate]
 * when those aggregation functions are executed (as usual aggregations).
 * Their structure depends on the specific
 * [PivotGroupBy aggregations][PivotGroupByDocs.Aggregation] used.
 *
 * See [GroupBy.pivot] and [PivotGroupByDocs.Aggregation] for more information.
 *
 * For more information: {@include [DocumentationUrls.PivotInsideAggregate]}
 *
 * Check out [`PivotGroupBy` Grammar][PivotGroupByDocs.Grammar].
 *
 * See also [pivotMatches][AggregateGroupedDsl.pivotMatches]
 * and [pivotCounts][AggregateGroupedDsl.pivotCounts] shortcuts.
 *
 * ### This `pivot` overload
 */
@ExcludeFromSources
internal typealias AggregateGroupedDslPivotDocs = Nothing

/**
 * @include [AggregateGroupedDslPivotDocs]
 * Select or express pivot columns using the [PivotDsl].
 * ### Example
 * ```kotlin
 * df.groupBy { name.firstName }.aggregate {
 *     // Pivot the "city" column within each group,
 *     // creating a PivotGroupBy with "firstName" as grouping keys
 *     // and "city" as pivoted columns
 *     pivot { city }.aggregate {
 *         // Aggregate the mean of "age" column values for each
 *         // groupBy × pivot combination group into the "meanAge" column
 *         mean { age } into "meanAge"
 *
 *         // Aggregate the size of each `PivotGroupBy` group
 *         // into the "count" column
 *         count() into "count"
 *     }
 *
 *     // Shortcut for `count` aggregation in "firstName" × "lastName" groups
 *     // into "namesCount" column
 *     pivot { name.lastName }.count() into "namesCount"
 *
 *     // Common `count` aggregation
 *     // into "total" column
 *     count() into "total"
 * }
 * ```
 *
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param [columns] The [Pivot Columns Selector][PivotColumnsSelector] that defines which columns are used
 * as keys for pivoting and in which order.
 * @return A [PivotGroupBy] for further [aggregations][PivotGroupByDocs.Aggregation].
 */
public fun <T> AggregateGroupedDsl<T>.pivot(
    inward: Boolean = true,
    columns: PivotColumnsSelector<T, *>,
): PivotGroupBy<T> = PivotInAggregateImpl(this, columns, inward)

/**
 * @include [AggregateGroupedDslPivotDocs]
 * @include [SelectingColumns.ColumnNamesApi]
 * ### Example
 * ```kotlin
 * df.groupBy("firstName").aggregate {
 *     // Pivot the "city" column within each group,
 *     // creating a PivotGroupBy with "firstName" as grouping keys
 *     // and "city" as pivoted columns
 *     pivot("city").aggregate {
 *         // Aggregate the mean of "age" column values for each
 *         // groupBy × pivot combination group into the "meanAge" column
 *         mean("age") into "meanAge"
 *
 *         // Aggregate the size of each `PivotGroupBy` group
 *         // into the "count" column
 *         count() into "count"
 *     }
 *
 *     // Shortcut for `count` aggregation in "firstName" × "lastName" groups
 *     // into "namesCount" column
 *     pivot("lastName").count() into "namesCount"
 *
 *     // Common `count` aggregation
 *     // into "total" column
 *     count() into "total"
 * }
 * ```
 *
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param [columns] The [Column Names][String] that define which columns are used as [pivot] keys for the operation.
 * @return A [PivotGroupBy] for further [aggregations][PivotGroupByDocs.Aggregation].
 */
public fun <T> AggregateGroupedDsl<T>.pivot(vararg columns: String, inward: Boolean = true): PivotGroupBy<T> =
    pivot(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> AggregateGroupedDsl<T>.pivot(
    vararg columns: ColumnReference<*>,
    inward: Boolean = true,
): PivotGroupBy<T> = pivot(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> AggregateGroupedDsl<T>.pivot(vararg columns: KProperty<*>, inward: Boolean = true): PivotGroupBy<T> =
    pivot(inward) { columns.toColumnSet() }

// endregion

// region pivotMatches

/**
 * Computes the [pivotMatches][DataFrame.pivotMatches] statistic for the selected [\columns]
 * within each group and adds it to the [aggregate][Grouped.aggregate] result.
 *
 * This is a shortcut for combining [pivot][AggregateGroupedDsl.pivot]
 * and [matches][PivotGroupBy.matches].
 *
 * The resulting [DataFrame] columns are inserted into the final [DataFrame]
 * returned by [aggregate][Grouped.aggregate].
 * The resulting column name can be specified using [into].
 *
 * See [GroupBy.pivotMatches] for more details.
 *
 * For more information: {@include [DocumentationUrls.PivotMatches]}
 *
 * See also: [pivot][AggregateGroupedDsl.pivot], [pivotCounts][AggregateGroupedDsl.pivotCounts].
 *
 * ### This `pivotMatches` overload
 */
@ExcludeFromSources
internal typealias AggregateGroupedDslPivotMatchesDocs = Nothing

/**
 * @include [AggregateGroupedDslPivotMatchesDocs]
 * Select or express pivot columns using the [PivotDsl].
 *
 * @include [PivotDslDocs]
 * ### Example
 * ```kotlin
 * df.groupBy { name.firstName }.aggregate {
 *     // Compute whether matching rows exist for all unique values of "city"
 *     // across all "name.firstName" key values and adds it to the aggregation result
 *     pivotMatches { city }
 * }
 * ```
 *
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param columns The [Pivot Columns Selector][PivotColumnsSelector] that defines which columns are used
 * as keys for pivoting and in which order.
 * @return A new [DataFrame] representing a Boolean presence matrix — with grouping key columns as rows,
 * pivot key values as columns, and `true`/`false` cells indicating existing combinations.
 * This [DataFrame] is added to the [aggregate][Grouped.aggregate] result.
 */
public fun <T> AggregateGroupedDsl<T>.pivotMatches(
    inward: Boolean = true,
    columns: PivotColumnsSelector<T, *>,
): DataFrame<*> = pivot(inward, columns).matches()

/**
 * @include [AggregateGroupedDslPivotMatchesDocs]
 * @include [SelectingColumns.ColumnNamesApi]
 * ### Example
 * ```kotlin
 * df.groupBy("firstName").aggregate {
 *     // Compute whether matching rows exist for all unique values of "city"
 *     // across all "firstName" key values and adds it to the aggregation result
 *     pivotMatches("city")
 * }
 * ```
 *
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param columns The [Column Names][String] that define which columns are used
 * as keys for pivoting and in which order.
 * @return A new [DataFrame] representing a Boolean presence matrix — with grouping key columns as rows,
 * pivot key values as columns, and `true`/`false` cells indicating existing combinations.
 * This [DataFrame] is added to the [aggregate][Grouped.aggregate] result.
 */
public fun <T> AggregateGroupedDsl<T>.pivotMatches(vararg columns: String, inward: Boolean = true): DataFrame<*> =
    pivotMatches(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> AggregateGroupedDsl<T>.pivotMatches(
    vararg columns: ColumnReference<*>,
    inward: Boolean = true,
): DataFrame<*> = pivotMatches(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> AggregateGroupedDsl<T>.pivotMatches(vararg columns: KProperty<*>, inward: Boolean = true): DataFrame<*> =
    pivotMatches(inward) { columns.toColumnSet() }

// endregion

// region pivotCounts

/**
 * Computes the [pivotCounts][DataFrame.pivotCounts] statistic for the selected [\columns]
 * within each group and adds it to the [aggregate][Grouped.aggregate] result.
 *
 * This is a shortcut for combining [pivot][AggregateGroupedDsl.pivot]
 * and [count][PivotGroupBy.count].
 *
 * The resulting [DataFrame] columns are inserted into the final [DataFrame]
 * returned by [aggregate][Grouped.aggregate].
 * The resulting column name can be specified using [into].
 *
 * See [GroupBy.pivotCounts] for more details.
 *
 * For more information: {@include [DocumentationUrls.PivotCounts]}
 *
 * See also: [pivot][AggregateGroupedDsl.pivot], [pivotMatches][AggregateGroupedDsl.pivotMatches].
 *
 * ### This `pivotCounts` overload
 */
@ExcludeFromSources
internal typealias AggregateGroupedDslPivotCountsDocs = Nothing

/**
 * @include [AggregateGroupedDslPivotCountsDocs]
 * Select or express pivot columns using the [PivotDsl].
 *
 * @include [PivotDslDocs]
 * ### Example
 * ```kotlin
 * df.groupBy { name.firstName }.aggregate {
 *     // Compute number of matching rows for all unique values of "city"
 *     // across all "name.firstName" key values and adds it to the aggregation result
 *     pivotCounts { city }
 * }
 * ```
 *
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param columns The [Pivot Columns Selector][PivotColumnsSelector] that defines which columns are used
 * as keys for pivoting and in which order.
 * @return A new [DataFrame] representing a counting matrix — with grouping key columns as rows,
 * pivot key values as columns, and the number of rows with the corresponding combinations in the cells.
 * This [DataFrame] is added to the [aggregate][Grouped.aggregate] result.
 */
public fun <T> AggregateGroupedDsl<T>.pivotCounts(
    inward: Boolean = true,
    columns: PivotColumnsSelector<T, *>,
): DataFrame<*> = pivot(inward, columns).count()

/**
 * @include [AggregateGroupedDslPivotCountsDocs]
 * @include [SelectingColumns.ColumnNamesApi]
 * ### Example
 * ```kotlin
 * df.groupBy("firstName").aggregate {
 *     // Compute number of matching rows for all unique values of "city"
 *     // across all "firstName" key values and adds it to the aggregation result
 *     pivotCounts("city")
 * }
 * ```
 *
 * @include [PivotDocs.InwardKDocsForGrouped]
 * @param columns The [Column Names][String] that define which columns are used
 * as keys for pivoting and in which order.
 * @return A new [DataFrame] representing a counting matrix — with grouping key columns as rows,
 * pivot key values as columns, and the number of rows with the corresponding combinations in the cells.
 * This [DataFrame] is added to the [aggregate][Grouped.aggregate] result.
 */
public fun <T> AggregateGroupedDsl<T>.pivotCounts(vararg columns: String, inward: Boolean = true): DataFrame<*> =
    pivotCounts(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> AggregateGroupedDsl<T>.pivotCounts(
    vararg columns: ColumnReference<*>,
    inward: Boolean = true,
): DataFrame<*> = pivotCounts(inward) { columns.toColumnSet() }

@Deprecated(DEPRECATED_ACCESS_API)
@AccessApiOverload
public fun <T> AggregateGroupedDsl<T>.pivotCounts(vararg columns: KProperty<*>, inward: Boolean = true): DataFrame<*> =
    pivotCounts(inward) { columns.toColumnSet() }

// endregion

// endregion

/**
 * A dataframe-like structure that contains all unique combinations of key values
 * as columns (or [column groups][ColumnGroup] for multiple keys) with a single row
 * with the corresponding groups for each key combination (each represented as a [DataFrame]).
 *
 * Similar to [GroupBy] but contains horizontal groups.
 *
 * A [Pivot] can be:
 * * [reduced][PivotDocs.Reducing] into a [DataRow], where each group is collapsed into a single representative row;
 * * [aggregated][PivotDocs.Aggregation] into a [DataRow], where each group is transformed into a new row of derived values;
 * * [grouped][PivotDocs.Grouping] into a [PivotGroupBy] structure, which combines [pivot] and [groupBy] operations
 *   and then reduced or aggregated into a [DataFrame].
 *
 * Check out [`Pivot` Grammar][PivotDocs.Grammar].
 *
 * For more information: {@include [DocumentationUrls.Pivot]}
 */
public interface Pivot<T> : Aggregatable<T>

/**
 * A specialized [ColumnsSelector] used for selecting columns in a [pivot] operation.
 *
 * Provides [PivotDsl] both as the receiver and the lambda parameter, and expects
 * a [ColumnsResolver] as the return value.
 *
 * Enables defining the hierarchy of pivot columns using [then][PivotDsl.then].
 */
public typealias PivotColumnsSelector<T, C> = Selector<PivotDsl<T>, ColumnsResolver<C>>

/**
 * An intermediate class used in [`Pivot` reducing][PivotDocs.Reducing] operations.
 *
 * Serves as a transitional step between performing a reduction on pivot groups
 * and specifying how the resulting reduced rows should be represented
 * in a resulting [DataRow].
 *
 * Available transformation methods:
 * * [values][ReducedPivot.values] — creates a new row containing the values
 *   from the reduced rows in the selected columns and produces a [DataRow] of
 *   these values;
 * * [with][ReducedPivot.with] — computes a new value for each reduced row using a [RowExpression],
 *   and produces a [DataRow] containing these computed values.
 *
 * Each method returns a new [DataRow] with [pivot] keys as top-level columns
 * (or as [column groups][ColumnGroup]) and values composed of the reduced results from each group.
 *
 * Check out [`Pivot grammar`][Grammar].
 *
 * For more information, refer to: {@include [DocumentationUrls.PivotReducing]}
 */
public class ReducedPivot<T>(
    @PublishedApi internal val pivot: Pivot<T>,
    @PublishedApi internal val reducer: Selector<DataFrame<T>, DataRow<T>?>,
) {
    override fun toString(): String = "ReducedPivot(pivot=$pivot, reducer=$reducer)"
}

@PublishedApi
internal fun <T> Pivot<T>.reduce(reducer: Selector<DataFrame<T>, DataRow<T>?>): ReducedPivot<T> =
    ReducedPivot(this, reducer)

@PublishedApi
internal inline fun <T> Pivot<T>.delegate(crossinline body: PivotGroupBy<T>.() -> DataFrame<*>): DataRow<*> =
    body(groupBy { none() })[0]

/**
 * KDoc-helpers for the [PivotGroupBy] structure, its [reducers][Reducing] and [aggregations][Aggregation].
 */
internal interface PivotGroupByDocs {

    // The key for a `@set`/`@get` that defines which kind of columns the rows of the resulting matrix
    // correspond to: "grouping" by default, "remaining" when the rows are grouped by all other columns.
    typealias GROUPING_COLUMNS = Nothing

    /**
     * * **Columns** represent all unique values from the selected [\columns]
     *   (they become [column groups][ColumnGroup]
     *   corresponding to value combinations when using [then][PivotDsl.then],
     *   similar to [pivot]);
     * * **Rows** correspond to all unique combinations of values from the {@get [GROUPING_COLUMNS] grouping} columns;
     *   each combination is represented in dedicated key columns that store
     *   a distinct set of values for each row
     *   (similar to [keys][GroupBy.keys] in [GroupBy]).
     */
    typealias ResultingMatrixShortcutDescription = Nothing

    /**
     * [PivotGroupBy] is a dataframe-like structure that combines [Pivot] and [GroupBy],
     * representing a matrix table with vertical [Pivot] groups (as columns)
     * and horizontal [GroupBy] groups (as rows),
     * where each cell represents a group corresponding
     * to both the [GroupBy] and [Pivot] key.
     *
     * Reversed order of `pivot` and `groupBy`
     * (i.e., [DataFrame.pivot] + [Pivot.groupBy] or [DataFrame.groupBy] + [GroupBy.pivot])
     * will produce the same result.
     *
     * [PivotGroupBy] can be [reduced][PivotGroupByDocs.Reducing]
     * or [aggregated][PivotGroupByDocs.Aggregation] into a [DataFrame].
     *
     * Check out [PivotGroupBy Grammar][PivotGroupByDocs.Grammar].
     *
     * For more information: {@include [DocumentationUrls.PivotGroupBy]}
     */
    @ExcludeFromSources
    typealias CommonDescription = Nothing

    /**
     * ## [PivotGroupBy] Operation Grammar
     * {@include [LineBreak]}
     * {@include [DslGrammarLink]}
     * {@include [LineBreak]}
     *
     * ### Create [PivotGroupBy]
     *
     * [**`Pivot.groupBy`**][Pivot.groupBy]**`  {  `**`columns: `[`ColumnsSelector`][ColumnsSelector]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`groupByOther`**][Pivot.groupByOther]**`()`**
     *
     * on a [Pivot] created by [pivot], or
     *
     * [**`GroupBy.pivot`**][GroupBy.pivot]**`  {  `**`pivotColumns: `[`PivotColumnsSelector`][PivotColumnsSelector]**` }`**
     *
     * on a [GroupBy] created by [groupBy].
     * Both orders produce the same result.
     *
     * A [PivotGroupBy] can also be created inside [aggregate][Grouped.aggregate]
     * with [pivot][AggregateGroupedDsl.pivot];
     * its aggregated columns are then inserted into the outer [aggregate][Grouped.aggregate] result.
     *
     * {@include [Indent]}
     * `\[ `__`.`__[**`default`**][PivotGroupBy.default]**`(`**`defaultValue`**`) `**`]`
     *
     * ### Reduce [PivotGroupBy] into [DataFrame]
     *
     * [PivotGroupBy][PivotGroupBy]`.`[**`first`**][PivotGroupBy.first]`  \[ `**` { `**`rowCondition: `[`RowFilter`][RowFilter]**`  }  `**`]`
     *
     * {@include [Indent]}
     * `| `__`.`__[**`last`**][PivotGroupBy.last]`  \[ `**` { `**`rowCondition: `[`RowFilter`][RowFilter]**`  }  `**`]`
     *
     * {@include [Indent]}
     * `| `__`.`__[**`minBy`**][PivotGroupBy.minBy]**`  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`maxBy`**][PivotGroupBy.maxBy]**`  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`medianBy`**][PivotGroupBy.medianBy]**`  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`percentileBy`**][PivotGroupBy.percentileBy]**`(`**`percentile: `[`Double`][Double]**`)  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * __`.`__[**`with`**][ReducedPivotGroupBy.with]**`  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`values`**][ReducedPivotGroupBy.values]`  \[ `**` { `**`valueColumns: `[`ColumnsSelector`][ColumnsSelector]**`  }  `**`]`
     *
     * See [PivotGroupBy Reducing][Reducing].
     *
     * ### Aggregate [PivotGroupBy] into [DataFrame]
     *
     * [PivotGroupBy][PivotGroupBy]`.`[**`frames`**][PivotGroupBy.frames]**`()`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`matches`**][PivotGroupBy.matches]`  \[ `**`(`**`yes: `[`Any`][Any]**`, `**`no: `[`Any`][Any]**`) `**`]`
     *
     * {@include [Indent]}
     * `| `__`.`__[**`count`**][PivotGroupBy.count]`  \[ `**` { `**`rowCondition: `[`RowFilter`][RowFilter]**`  }  `**`]`
     *
     * {@include [Indent]}
     * `| `__`.`__[**`values`**][PivotGroupBy.values]`  \[ `**` { `**`valueColumns: `[`ColumnsSelector`][ColumnsSelector]**`  }  `**`]`
     *
     * {@include [Indent]}
     * `| `__`.`__[**`with`**][PivotGroupBy.with]**`  {  `**`rowExpression: `[`RowExpression`][RowExpression]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`aggregate`**][PivotGroupBy.aggregate]**`  {  `**`aggregations: `[`AggregateDsl`][AggregateDsl]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[<aggregation_statistic>][AggregationStatistics]
     *
     * See [PivotGroupBy Aggregations][Aggregation].
     *
     * Check out [`Pivot` Grammar][PivotDocs.Grammar] for more information.
     */
    typealias Grammar = Nothing

    /**
     * ### [PivotGroupBy] aggregation statistics
     *
     * Provides predefined shortcuts for the most common statistical aggregation operations
     * that can be applied to each group within a [PivotGroupBy].
     *
     * Each function computes a statistic across the rows of each group — the rows that share
     * both a [pivot] key and a [groupBy] key — and stores the result in the corresponding cell
     * of the resulting [DataFrame], which has one row per [groupBy] key combination.
     *
     * * [count][PivotGroupBy.count] — calculate the number of rows in each group
     *   (optionally counting only rows that satisfy the given predicate);
     * * [max][PivotGroupBy.max] / [maxOf][PivotGroupBy.maxOf] / [maxFor][PivotGroupBy.maxFor] —
     *   calculate the maximum of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [min][PivotGroupBy.min] / [minOf][PivotGroupBy.minOf] / [minFor][PivotGroupBy.minFor] —
     *   calculate the minimum of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [sum][PivotGroupBy.sum] / [sumOf][PivotGroupBy.sumOf] / [sumFor][PivotGroupBy.sumFor] —
     *   calculate the sum of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [mean][PivotGroupBy.mean] / [meanOf][PivotGroupBy.meanOf] / [meanFor][PivotGroupBy.meanFor] —
     *   calculate the mean (average) of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [std][PivotGroupBy.std] / [stdOf][PivotGroupBy.stdOf] / [stdFor][PivotGroupBy.stdFor] —
     *   calculate the standard deviation of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [median][PivotGroupBy.median] / [medianOf][PivotGroupBy.medianOf] / [medianFor][PivotGroupBy.medianFor] —
     *   calculate the median of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group;
     * * [percentile][PivotGroupBy.percentile] / [percentileOf][PivotGroupBy.percentileOf] / [percentileFor][PivotGroupBy.percentileFor] —
     *   calculate a specified percentile of all values on the selected columns / by a row expression /
     *   for each of the selected columns within each group.
     *
     * @include [CommonStatisticsDocs.EmptyPivotIntersectionSnippet]
     * The exception is [count][PivotGroupBy.count]: it always produces `0` for the empty pivot intersections.
     *
     * For more information: {@include [DocumentationUrls.PivotAggregationStatistics]} {@include [DocumentationUrls.PivotStatistics]}
     */
    typealias AggregationStatistics = Nothing

    /**
     * ### [PivotGroupBy] reducing
     *
     * Each group of a [PivotGroupBy] — the rows that share both a [groupBy] key
     * and a [pivot] key — can be collapsed into a single row,
     * and then these rows are combined into a new [DataFrame] with one row per [groupBy] key combination.
     *
     * Reducing is a specific case of [aggregation][Aggregation].
     *
     * First, choose a [PivotGroupBy] reducing method:
     * * [first][PivotGroupBy.first], [last][PivotGroupBy.last] — take the first or last row
     *   (optionally, the first or last one that satisfies a predicate) of each group;
     * * [minBy][PivotGroupBy.minBy] / [maxBy][PivotGroupBy.maxBy] — take the row with the minimum or maximum value
     *   of the given [RowExpression] evaluated on rows within each group;
     * * [medianBy][PivotGroupBy.medianBy] / [percentileBy][PivotGroupBy.percentileBy] — take the row at the position closest
     *   to the estimated median/percentile index of the [RowExpression]'s results calculated on rows within each group.
     *
     * These functions return a [ReducedPivotGroupBy], which can then be transformed into a new [DataFrame]
     * containing the reduced rows (either original or transformed) using one of the following methods:
     * * [values][ReducedPivotGroupBy.values] — creates a [DataFrame] containing the values
     *   from the reduced rows in the selected columns;
     * * [with][ReducedPivotGroupBy.with] — computes a new value for each reduced row using a [RowExpression],
     *   and produces a [DataFrame] containing these computed values.
     *
     * Each method returns a new [DataFrame] that includes the [groupBy] key columns,
     * one row per [groupBy] key combination, and the [pivot] keys as top-level columns
     * (or as [column groups][ColumnGroup]) containing the reduced results from each group.
     *
     * Check out [`PivotGroupBy` Grammar][Grammar].
     *
     * For more information: {@include [DocumentationUrls.PivotReducing]} {@include [DocumentationUrls.PivotGroupBy]}
     */
    typealias Reducing = Nothing

    /**
     * ### [PivotGroupBy] aggregation
     *
     * Each group of a [PivotGroupBy] — the rows that share both a [groupBy] key
     * and a [pivot] key — can be aggregated — that is, transformed into a new value, [DataRow],
     * or [DataFrame] — and then combined into a new [DataFrame] with one row per [groupBy] key combination.
     *
     * Aggregation is a generalization of [reducing][Reducing].
     *
     * The following aggregation methods are available:
     * * [frames][PivotGroupBy.frames] — returns this [PivotGroupBy] as a [DataFrame] with one row
     *   per [groupBy] key combination and the corresponding groups stored as [FrameColumn]s
     *   under their [pivot] keys;
     * * [values][PivotGroupBy.values] — creates a [DataFrame] in which every cell holds
     *   the values collected from all rows of the corresponding group for the selected columns:
     *   {@include [ValuesInAggregationDocs.OneOrManyCellSnippet]}
     * * [count][PivotGroupBy.count] — creates a [DataFrame] containing the [groupBy] key columns and, under each
     *   [pivot] key, a column with the number of rows in the corresponding group;
     * * [matches][PivotGroupBy.matches] — creates a presence matrix containing, under each [pivot] key,
     *   a column indicating whether the corresponding group contains any rows;
     * * [with][PivotGroupBy.with] — creates a [DataFrame] containing values computed using a [RowExpression]
     *   across all rows of each group;
     * * [aggregate][PivotGroupBy.aggregate] — performs a set of custom aggregations using [AggregateDsl],
     *   allowing computation of one or more derived values per group;
     * * [Various aggregation statistics][AggregationStatistics] — predefined shortcuts
     *   for common statistical aggregations such as [sum][PivotGroupBy.sum], [mean][PivotGroupBy.mean],
     *   [median][PivotGroupBy.median], and others.
     *
     * Each of these methods returns a new [DataFrame] that includes the [groupBy] key columns
     * and the aggregated results of each group under the [pivot] keys
     * (as top-level columns or as [column groups][ColumnGroup]).
     *
     * For the empty pivot intersections — the matrix cells for which the [pivot] and [groupBy] key
     * combination has no rows — [frames][PivotGroupBy.frames], [count][PivotGroupBy.count] and
     * [matches][PivotGroupBy.matches] produce their own fallbacks
     * (an empty [DataFrame], `0`, and the [no][PivotGroupBy.matches] marker respectively).
     * The other aggregations produce `null` there, or the value set with
     * [default][PivotGroupBy.default]; a [default][AggregateDsl.default] applied to a single
     * aggregation inside [aggregate][PivotGroupBy.aggregate] takes priority over it.
     *
     * Check out [`PivotGroupBy` Grammar][Grammar].
     *
     * For more information: {@include [DocumentationUrls.PivotAggregation]} {@include [DocumentationUrls.PivotGroupBy]}
     */
    typealias Aggregation = Nothing
}

/** @include [PivotGroupByDocs.CommonDescription] */
public interface PivotGroupBy<out T> : Aggregatable<T> {

    /**
     * Aggregates this [PivotGroupBy] using the provided statistics
     * inside the [AggregateDsl].
     *
     * Returns a new [DataFrame] with the [groupBy] key columns
     * and the [pivot] keys as top-level columns,
     * and the corresponding aggregated values in new nested columns.
     *
     * @include [AggregateDslDocs]
     * {@set [AggregateDslDocs.AGGREGATE_DSL_TYPE] [AggregateDsl]}
     * {@set [AggregateDslDocs.RECEIVER] [PivotGroupBy]}
     * {@set [AggregateDslDocs.APPLY_NOTE] The given [expression][body] is applied to each group independently.}
     * {@set [AggregateDslDocs.RESULT_TYPE] [DataFrame]}
     * {@set [AggregateDslDocs.OPERATING_COLUMNS] columns within groups in [PivotGroupBy]}
     *
     * @include [CommonStatisticsDocs.EmptyPivotIntersectionSnippet]
     *
     * Check out [`PivotGroupBy` Grammar][PivotGroupByDocs.Grammar] for more information.
     *
     * For more information: {@include [DocumentationUrls.Pivot]} {@include [DocumentationUrls.PivotGroupBy]}
     *
     * ### Examples
     *
     * @sample [org.jetbrains.kotlinx.dataframe.samples.api.PivotSamples.aggregateOnPivotGroupBy]
     *
     * @include [CommonStatisticsDocs.SeparateParam]
     * @param [body] The aggregation logic defined using [AggregateDsl].
     * @return A new [DataFrame] with the results of the aggregation applied to each group.
     */
    @Refine
    @Interpretable("PivotGroupByAggregate")
    public fun <R> aggregate(separate: Boolean = false, body: AggregateBody<T, R>): DataFrame<*>

    /**
     * Sets the default [value] for the empty groups in the results of subsequent
     * [reducing][PivotGroupByDocs.Reducing] and [aggregation][PivotGroupByDocs.Aggregation]
     * operations on this [PivotGroupBy].
     *
     * By default, a cell of the resulting matrix for which the [pivot] and [groupBy] key combination
     * has no rows contains `null`. After [default] is called, such cells contain [value] instead.
     * The [value] also replaces the `null` results of the aggregations over non-empty groups.
     *
     * [value] only applies to the aggregations that set no default of their own:
     * [count][PivotGroupBy.count] always produces `0` for the empty groups,
     * [matches][PivotGroupBy.matches] produces its [no][PivotGroupBy.matches] marker,
     * and [frames][PivotGroupBy.frames] produces an empty [DataFrame].
     * A [default][AggregateDsl.default] applied to a single aggregation inside
     * [aggregate][PivotGroupBy.aggregate] takes priority over [value] as well.
     *
     * Check out [`PivotGroupBy` Grammar][PivotGroupByDocs.Grammar].
     *
     * For more information: {@include [DocumentationUrls.PivotGroupBy]}
     *
     * ### Examples
     *
     * @sample [org.jetbrains.kotlinx.dataframe.samples.api.PivotSamples.pivotDefaultDirect_properties]
     *
     * @param [value] The value to use for the empty groups instead of `null`.
     * @return A new [PivotGroupBy] with [value] as the default for the empty groups.
     */
    @Interpretable("PivotGroupByDefault")
    public fun default(value: Any?): PivotGroupBy<T>
}

/**
 * An intermediate class used in [`PivotGroupBy` reducing][PivotGroupByDocs.Reducing] operations.
 *
 * Serves as a transitional step between performing a reduction on pivot groups
 * and specifying how the resulting reduced rows should be represented
 * in a resulting [DataFrame].
 *
 * Available transformation methods:
 * * [values][ReducedPivotGroupBy.values] — creates a new [DataFrame] containing the values
 *   from the reduced rows in the selected columns;
 * * [with][ReducedPivotGroupBy.with] — computes a new value for each reduced row using a [RowExpression],
 *   and produces a [DataFrame] containing these computed values.
 *
 * Each method returns a new [DataFrame] with the [groupBy] key columns, one row per [groupBy] key combination,
 * and the [pivot] keys as top-level columns (or as [column groups][ColumnGroup])
 * containing the reduced results from each group.
 *
 * Check out [`PivotGroupBy` grammar][PivotGroupByDocs.Grammar].
 *
 * For more information: {@include [DocumentationUrls.PivotReducing]} {@include [DocumentationUrls.PivotGroupBy]}
 */
public class ReducedPivotGroupBy<T>(
    @PublishedApi internal val pivot: PivotGroupBy<T>,
    @PublishedApi internal val reducer: Selector<DataFrame<T>, DataRow<T>?>,
) {
    override fun toString(): String = "ReducedPivotGroupBy(pivot=$pivot, reducer=$reducer)"
}

/** Reduces each group of this [PivotGroupBy] to at most one row with the given [reducer]. */
@PublishedApi
internal fun <T> PivotGroupBy<T>.reduce(reducer: Selector<DataFrame<T>, DataRow<T>?>): ReducedPivotGroupBy<T> =
    ReducedPivotGroupBy(this, reducer)
