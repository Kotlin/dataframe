package org.jetbrains.kotlinx.dataframe.api

import org.jetbrains.kotlinx.dataframe.ColumnExpression
import org.jetbrains.kotlinx.dataframe.ColumnsSelector
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.DataFrameExpression
import org.jetbrains.kotlinx.dataframe.DataRow
import org.jetbrains.kotlinx.dataframe.RowColumnExpression
import org.jetbrains.kotlinx.dataframe.RowValueFilter
import org.jetbrains.kotlinx.dataframe.annotations.AccessApiOverload
import org.jetbrains.kotlinx.dataframe.annotations.Interpretable
import org.jetbrains.kotlinx.dataframe.annotations.Refine
import org.jetbrains.kotlinx.dataframe.annotations.StringApiInterpretable
import org.jetbrains.kotlinx.dataframe.columns.ColumnGroup
import org.jetbrains.kotlinx.dataframe.columns.ColumnReference
import org.jetbrains.kotlinx.dataframe.columns.toColumnSet
import org.jetbrains.kotlinx.dataframe.documentation.DocumentationUrls
import org.jetbrains.kotlinx.dataframe.documentation.DslGrammarLink
import org.jetbrains.kotlinx.dataframe.documentation.ExcludeFromSources
import org.jetbrains.kotlinx.dataframe.documentation.ExpressionsGivenColumn
import org.jetbrains.kotlinx.dataframe.documentation.ExpressionsGivenDataFrame
import org.jetbrains.kotlinx.dataframe.documentation.ExpressionsGivenRow
import org.jetbrains.kotlinx.dataframe.documentation.ExpressionsGivenRowAndColumn
import org.jetbrains.kotlinx.dataframe.documentation.Indent
import org.jetbrains.kotlinx.dataframe.documentation.LineBreak
import org.jetbrains.kotlinx.dataframe.documentation.SelectingColumns
import org.jetbrains.kotlinx.dataframe.documentation.SelectingRows
import org.jetbrains.kotlinx.dataframe.impl.api.asFrameImpl
import org.jetbrains.kotlinx.dataframe.impl.api.updateImpl
import org.jetbrains.kotlinx.dataframe.impl.api.updateWithValuePerColumnImpl
import org.jetbrains.kotlinx.dataframe.impl.headPlusArray
import org.jetbrains.kotlinx.dataframe.index
import org.jetbrains.kotlinx.dataframe.util.DEPRECATED_ACCESS_API
import kotlin.reflect.KProperty

/**
 * ## The Update Operation
 *
 * Returns the [DataFrame] with changed values in some cells
 * (column types cannot be changed).
 *
 * ### Check out: [Grammar]
 *
 * For more information: {@include [DocumentationUrls.Update]}
 */
public class Update<T, C>(
    internal val df: DataFrame<T>,
    internal val filter: RowValueFilter<T, C>?,
    internal val columns: ColumnsSelector<T, C>,
) {
    public fun <R : C> cast(): Update<T, R> =
        Update(df, filter as RowValueFilter<T, R>?, columns as ColumnsSelector<T, R>)

    override fun toString(): String = "Update(df=$df, filter=$filter, columns=$columns)"

    // region KDoc declarations

    /*
     * This argument provides the (clickable) name of the update-like function.
     * Note: If clickable, make sure to [alias][your type].
     */
    @ExcludeFromSources
    @Suppress("ClassName")
    internal typealias UPDATE_OPERATION = Nothing

    /**
     * ## {@get [UPDATE_OPERATION]} Operation Grammar
     * {@include [LineBreak]}
     * {@include [DslGrammarLink]}
     * {@include [LineBreak]}
     *
     * {@get [UPDATE_OPERATION]}**`  {  `**[`columns`][SelectingColumns]**` }`**
     *
     * {@include [Indent]}
     * `\[ `__`.`__[**`where`**][Update.where]**`  {  `**[`rowValueCondition`][SelectingRows.RowValueCondition.WithExample]**`  }  `**`]`
     *
     * {@include [Indent]}
     * `\[ `__`.`__[**`at`**][Update.at]**`(`**[`rowIndices`][CommonUpdateAtFunctionDoc.RowIndicesParam]**`)`**` ]`
     *
     * {@include [Indent]}
     * `\[ `__`.`__[**`notNull`**][Update.notNull]**`()`**` ]`
     *
     * {@include [Indent]}
     * __`.`__[**`with`**][Update.with]**`  {  `**[`rowExpression`][ExpressionsGivenRow.RowValueExpression.WithExample]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`notNull`**][Update.notNull]**`  {  `**[`rowExpression`][ExpressionsGivenRow.RowValueExpression.WithExample]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`perCol`**][Update.perCol]**`  {  `**[`colExpression`][ExpressionsGivenColumn.ColumnExpression.WithExample]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`perRowCol`**][Update.perRowCol]**`  {  `**[`rowColExpression`][ExpressionsGivenRowAndColumn.RowColumnExpression.WithExample]**` }`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`withNull`**][Update.withNull]**`()`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`withZero`**][Update.withZero]**`()`**
     *
     * {@include [Indent]}
     * `| `__`.`__[**`asFrame`**][Update.asFrame]**`  {  `**[`dataFrameExpression`][ExpressionsGivenDataFrame.DataFrameExpression.WithExample]**` }`**
     *
     * {@set [UPDATE_OPERATION] [**`update`**][update]}{@comment The default name of the `update` operation function name.}
     */
    public typealias Grammar = Nothing

    /**
     * The columns to update need to be selected. See {@get [Columns.SELECTING_COLUMNS]}
     * for all the selecting options. {@set [Columns.SELECTING_COLUMNS] [Selecting Columns][UpdateSelectingOptions]}
     */
    public interface Columns {

        // Optional argument that can be set to redirect where the [Selecting Columns] link points to
        @Suppress("ClassName")
        public typealias SELECTING_COLUMNS = Nothing
    }

    /**
     * {@comment Version of [SelectingColumns] with correctly filled in examples}
     * @include [SelectingColumns] {@include [SetSelectingColumnsOperationArg]}
     */
    public typealias UpdateSelectingOptions = Nothing

    /** @param [columns\] The [Columns Selector][ColumnsSelector] used to select the columns of this [DataFrame] to update. */
    @ExcludeFromSources
    internal typealias DslParam = Nothing

    /** @param [columns\] The [Column References][ColumnReference] of this [DataFrame] to update. */
    @ExcludeFromSources
    internal typealias ColumnAccessorsParam = Nothing

    /** @param [columns\] The [KProperties][KProperty] corresponding to columns of this [DataFrame] to update. */
    @ExcludeFromSources
    internal typealias KPropertiesParam = Nothing

    /** @param [columns\] The [Strings][String] corresponding to the names of columns belonging to this [DataFrame] to update. */
    @ExcludeFromSources
    internal typealias ColumnNamesParam = Nothing
    // endregion
}

// region update

/** {@set [SelectingColumns.OPERATION] [update][update]} */
@ExcludeFromSources
private typealias SetSelectingColumnsOperationArg = Nothing

/**
 * @include [Update] {@comment Description of the update operation.}
 * @include [LineBreak]
 * @include [Update.Columns] {@comment Description of what this function expects the user to do: select columns}
 * ### This Update Overload
 */
@ExcludeFromSources
private typealias CommonUpdateFunctionDoc = Nothing

/**
 * ## Optional
 * Combine `df.`[update][update]`(...).`[with][Update.with]` { ... }`
 * into `df.`[update][update]`(...) { ... }`
 */
@ExcludeFromSources
private typealias UpdateWithNote = Nothing

/**
 * @include [CommonUpdateFunctionDoc]
 * @include [SelectingColumns.ColumnsSelectionDsl.ColumnsSelectionDslWithExample] {@include [SetSelectingColumnsOperationArg]}
 * @include [Update.DslParam]
 */
@Interpretable("Update0")
public fun <T, C> DataFrame<T>.update(columns: ColumnsSelector<T, C>): Update<T, C> = Update(this, null, columns)

/**
 * @include [CommonUpdateFunctionDoc]
 * @include [SelectingColumns.ColumnNamesApi.ColumnNamesApiWithExample] {@include [SetSelectingColumnsOperationArg]}
 * @include [UpdateWithNote]
 * @include [Update.ColumnNamesParam]
 */
@StringApiInterpretable(interpreter = "Update0", stringArgument = "columns", targetArgument = "columns")
public fun <T> DataFrame<T>.update(vararg columns: String): Update<T, Any?> = update { columns.toColumnSet() }

/**
 * @include [CommonUpdateFunctionDoc]
 *
 * @include [UpdateWithNote]
 * @include [Update.KPropertiesParam]
 */
@AccessApiOverload
@Deprecated(DEPRECATED_ACCESS_API)
public fun <T, C> DataFrame<T>.update(vararg columns: KProperty<C>): Update<T, C> = update { columns.toColumnSet() }

/**
 * @include [CommonUpdateFunctionDoc]
 *
 * @include [UpdateWithNote]
 * @include [Update.ColumnAccessorsParam]
 */
@AccessApiOverload
@Deprecated(DEPRECATED_ACCESS_API)
public fun <T, C> DataFrame<T>.update(vararg columns: ColumnReference<C>): Update<T, C> =
    update { columns.toColumnSet() }

// endregion

/**
 * ## Where
 * @include [SelectingRows.RowValueCondition.WithExample]
 * {@set [SelectingRows.FIRST_OPERATION] [update][update]}
 * {@set [SelectingRows.SECOND_OPERATION] [where][where]}
 *
 * For more information: {@include [DocumentationUrls.Update]}
 *
 * @param [predicate] The [row value filter][RowValueFilter] to select the rows to update.
 */
@Interpretable("UpdateWhere")
public fun <T, C> Update<T, C>.where(predicate: RowValueFilter<T, C>): Update<T, C> =
    Update(df = df, filter = filter and predicate, columns = columns)

/**
 * ## At
 * Only update the columns at certain given [row indices][CommonUpdateAtFunctionDoc.RowIndicesParam]:
 *
 * Either a [Collection]<[Int]>, an [IntRange], or just `vararg` indices.
 *
 * For example:
 *
 * `df.`[update][update]` { city }.`[at][at]`(5..10).`[with][with]` { "Paris" }`
 *
 * `df.`[update][update]` { name }.`[at][at]`(1, 2, 3, 4).`[with][with]` { "Empty" }`
 *
 * For more information: {@include [DocumentationUrls.Update]}
 *
 * ### This At Overload
 */
private interface CommonUpdateAtFunctionDoc {

    /** The indices of the rows to update. Either a [Collection]<[Int]>, an [IntRange], or just `vararg` indices. */
    typealias RowIndicesParam = Nothing
}

/**
 * @include [CommonUpdateAtFunctionDoc]
 *
 * Provide a [Collection]<[Int]> of row indices to update.
 *
 * @param [rowIndices] {@include [CommonUpdateAtFunctionDoc.RowIndicesParam]}
 */
@Interpretable("UpdateAt")
public fun <T, C> Update<T, C>.at(rowIndices: Collection<Int>): Update<T, C> = where { index in rowIndices }

/**
 * @include [CommonUpdateAtFunctionDoc]
 *
 * Provide a `vararg` of [Ints][Int] of row indices to update.
 *
 * @param [rowIndices] {@include [CommonUpdateAtFunctionDoc.RowIndicesParam]}
 */
@Interpretable("UpdateAt")
public fun <T, C> Update<T, C>.at(vararg rowIndices: Int): Update<T, C> = at(rowIndices.toSet())

/**
 * @include [CommonUpdateAtFunctionDoc]
 *
 * Provide an [IntRange] of row indices to update.
 *
 * @param [rowRange] {@include [CommonUpdateAtFunctionDoc.RowIndicesParam]}
 */
@Interpretable("UpdateAt")
public fun <T, C> Update<T, C>.at(rowRange: IntRange): Update<T, C> = where { index in rowRange }

/**
 * ## Per Row Col
 * @include [ExpressionsGivenRowAndColumn.RowColumnExpression.WithExample]
 * {@set [ExpressionsGivenRowAndColumn.OPERATION] [update][update]` { age \}.`[perRowCol][perRowCol]}
 *
 * For more information: {@include [DocumentationUrls.Update]}
 *
 * ## See Also
 *  - {@include [SeeAlsoUpdateWith]}
 *  - {@include [SeeAlsoUpdatePerCol]}
 * @param [expression] The {@include [ExpressionsGivenRowAndColumn.RowColumnExpressionLink]} to provide a new value for every selected cell giving its row and column.
 */
@Interpretable("UpdatePerRowCol")
@Refine
public inline fun <T, C> Update<T, C>.perRowCol(crossinline expression: RowColumnExpression<T, C, C>): DataFrame<T> =
    updateImpl { row, column, _ -> expression(row, column) }

/** [Update per row col][Update.perRowCol] to provide a new value for every selected cell giving its row and column. */
@ExcludeFromSources
private typealias SeeAlsoUpdatePerRowCol = Nothing

/**
 * ## Update Expression
 * @see ExpressionsGivenRow.RowValueExpression.WithExample
 * @see ExpressionsGivenRow.AddDataRowNote
 */
public typealias UpdateExpression<T, C, R> = AddDataRow<T>.(C) -> R

/**
 * ## With
 * {@include [ExpressionsGivenRow.RowValueExpression.WithExample]}
 * {@set [ExpressionsGivenRow.OPERATION] [update][update]` { city \}.`[with][with]}
 *
 * ## Note
 * @include [ExpressionsGivenRow.AddDataRowNote]
 *
 * For more information: {@include [DocumentationUrls.Update]}
 *
 * ## See Also
 * - {@include [SeeAlsoUpdatePerCol]}
 * - {@include [SeeAlsoUpdatePerRowCol]}
 * @param [expression] The {@include [ExpressionsGivenRow.RowValueExpressionLink]} to update the rows with.
 */
@Interpretable("UpdateWith0")
@Refine
public inline fun <T, C, R : C?> Update<T, C>.with(crossinline expression: UpdateExpression<T, C, R>): DataFrame<T> =
    updateImpl { row, _, value ->
        expression(row, value)
    }

/**
 * [Update with][Update.with] to provide a new value for every selected cell giving its row
 * and its previous value.
 */
@ExcludeFromSources
private typealias SeeAlsoUpdateWith = Nothing

/**
 * ## As Frame
 *
 * Updates selected [column group][ColumnGroup] as a [DataFrame] with the given [expression].
 *
 * {@include [ExpressionsGivenDataFrame.DataFrameExpression.WithExample]}
 * {@set [ExpressionsGivenDataFrame.OPERATION] `df.`[update][update]` { name \}.`[asFrame][asFrame]}
 *
 * For more information: {@include [DocumentationUrls.Update]}
 *
 * @param [expression] The {@include [ExpressionsGivenDataFrame.DataFrameExpressionLink]} to replace the selected column group with.
 */
@Interpretable("UpdateAsFrame")
@Refine
public fun <T, C, R> Update<T, DataRow<C>>.asFrame(expression: DataFrameExpression<C, DataFrame<R>>): DataFrame<T> =
    asFrameImpl(expression)

/**
 * ## Per Col
 *
 * Per Col can be used for two different types of operations:
 *  - {@include [ExpressionsGivenColumn.ColumnExpression]}
 *  - {@include [UpdatePerColMap]}
 *
 * For more information: {@include [DocumentationUrls.Update]}
 *
 * ### See Also
 *  - {@include [SeeAlsoUpdateWith]}
 *  - {@include [SeeAlsoUpdatePerRowCol]}
 * ### This Per Col Overload
 */
@ExcludeFromSources
private typealias CommonUpdatePerColDoc = Nothing

/**
 * Provide a new value for every selected cell per column using a [Map][Map]`<`[colName: String][String]`, value: C>`
 *  or [DataRow][DataRow] as Map.
 */
@ExcludeFromSources
private typealias UpdatePerColMap = Nothing

/**
 * @include [CommonUpdatePerColDoc]
 * @include [UpdatePerColMap]
 *
 * For example:
 *
 * `val defaults = {@get [CommonUpdatePerColMapDoc]}`
 *
 * `df.`[update][update]` { name and age }.`[where][Update.where]` { ... }.`[perCol][perCol]`(defaults)`
 *
 * @throws [IllegalArgumentException] if a value for a selected cell's column is not defined in [values\].
 */
@ExcludeFromSources
private typealias CommonUpdatePerColMapDoc = Nothing

/**
 * @include [CommonUpdatePerColMapDoc]
 * {@set [CommonUpdatePerColMapDoc] `[mapOf][mapOf]`("name" to "Empty", "age" to 0)}
 *
 * @param [values] The [Map]<[String], Value> to provide a new value for every selected cell.
 *   For each selected column, there must be a value in the map with the same name.
 */
@Interpretable("UpdatePerColMap")
@Refine
public fun <T, C> Update<T, C>.perCol(values: Map<String, C>): DataFrame<T> =
    updateWithValuePerColumnImpl {
        values[it.name()] ?: throw IllegalArgumentException("Update value for column ${it.name()} is not defined")
    }

/**
 * {@include [CommonUpdatePerColMapDoc]}
 * {@set [CommonUpdatePerColMapDoc] df.`[getRows][DataFrame.getRows]`(`[listOf][listOf]`(0))`
 *
 * {@include [Indent]}`.`[update][update]` { name \}.`[with][Update.with]` { "Empty" \}`
 *
 * {@include [Indent]}`.`[update][update]` { age \}.`[with][Update.with]` { 0 \}`
 *
 * {@include [Indent]}`.first()}
 *
 * @param [values] The [DataRow] to provide a new value for every selected cell.
 */
@Interpretable("UpdatePerColRow")
@Refine
public fun <T, C> Update<T, C>.perCol(values: DataRow<*>): DataFrame<T> = perCol(values.toMap() as Map<String, C>)

/**
 * @include [CommonUpdatePerColDoc]
 * @include [ExpressionsGivenColumn.ColumnExpression.WithExample]
 * {@set [ExpressionsGivenColumn.OPERATION] [update][update]` { age \}.`[perCol][perCol]}
 *
 * @param [valueSelector] The {@include [ExpressionsGivenColumn.ColumnExpressionLink]} to provide a new value for every selected cell giving its column.
 */
@Interpretable("UpdatePerCol")
@Refine
public fun <T, C> Update<T, C>.perCol(valueSelector: ColumnExpression<C, C>): DataFrame<T> =
    updateWithValuePerColumnImpl(valueSelector)

/** [Update per col][Update.perCol] to provide a new value for every selected cell giving its column. */
@ExcludeFromSources
private typealias SeeAlsoUpdatePerCol = Nothing

/** Chains up two row value filters together. */
internal infix fun <T, C> RowValueFilter<T, C>?.and(other: RowValueFilter<T, C>): RowValueFilter<T, C> {
    if (this == null) return other
    val thisExp = this
    return { thisExp(this, it) && other(this, it) }
}

/**
 * ## Not Null
 * Filters the update-selection to only include cells where the value is not null.
 *
 * This is shorthand for `.`[where][Update.where]` { it != null }`.
 *
 * For example:
 *
 * `df.`[update][update]` { `[colsOf][colsOf]`<`[Int][Int]`?>() }.`[notNull][notNull]`().`[perRowCol][Update.perRowCol]` { row, col ->`
 *
 * {@include [Indent]}`row\[col\] / col.`[mean][DataColumn.mean]`(skipNA = true)`
 *
 * `}`
 *
 * For more information: {@include [DocumentationUrls.Update]}
 */
@Interpretable("UpdateNotNullDefault")
@Suppress("UNCHECKED_CAST")
public fun <T, C> Update<T, C?>.notNull(): Update<T, C> = where { it != null } as Update<T, C>

/**
 * ## Not Null
 *
 * Selects only the rows where the values in the selected columns are not null.
 *
 * Shorthand for: [update][update]` { ... }.`[where][Update.where]` { it != null }`
 *
 * For example:
 *
 * `df.`[update][update]`  {  `[colsOf][colsOf]`<`[Number][Number]`?>() }.`[notNull][notNull]`().`[perCol][Update.perCol]`  {  `[mean][mean]`() }`
 *
 * ### Optional
 * Provide an [expression] to update the rows with.
 * This combines [with][Update.with] with [notNull].
 *
 * For example:
 *
 * `df.`[update][update]` { city }.`[notNull][Update.notNull]` { it.`[toUpperCase][String.toUpperCase]`() }`
 *
 * For more information: {@include [DocumentationUrls.Update]}
 * {@comment No brackets around `expression` because this doc is copied to [Update.notNull]}
 * @param expression Optional {@include [ExpressionsGivenRow.RowExpressionLink]} to update the rows with.
 */
@Interpretable("UpdateNotNull")
@Refine
public fun <T, C> Update<T, C?>.notNull(expression: UpdateExpression<T, C, C>): DataFrame<T> =
    notNull().with(expression)

/**
 * @include [CommonUpdateFunctionDoc]
 * This overload is a combination of [update] and [with][Update.with].
 *
 * {@include [ExpressionsGivenRow.RowValueExpression.WithExample]}
 * {@set [ExpressionsGivenRow.OPERATION] [update][update]<code>`("city")`</code>}
 *
 * @include [Update.ColumnAccessorsParam]
 * @param [expression] The {@include [ExpressionsGivenRow.RowValueExpressionLink]} to update the rows with.
 */
@AccessApiOverload
@Deprecated(DEPRECATED_ACCESS_API)
public fun <T, C> DataFrame<T>.update(
    firstCol: ColumnReference<C>,
    vararg cols: ColumnReference<C>,
    expression: UpdateExpression<T, C, C>,
): DataFrame<T> = update(*headPlusArray(firstCol, cols)).with(expression)

/**
 * @include [CommonUpdateFunctionDoc]
 * This overload is a combination of [update] and [with][Update.with].
 *
 * {@include [ExpressionsGivenRow.RowValueExpression.WithExample]}
 * {@set [ExpressionsGivenRow.OPERATION] [update][update]<code>`("city")`</code>}
 *
 * @include [Update.KPropertiesParam]
 * @param [expression] The {@include [ExpressionsGivenRow.RowValueExpressionLink]} to update the rows with.
 */
@AccessApiOverload
@Deprecated(DEPRECATED_ACCESS_API)
public fun <T, C> DataFrame<T>.update(
    firstCol: KProperty<C>,
    vararg cols: KProperty<C>,
    expression: UpdateExpression<T, C, C>,
): DataFrame<T> = update(*headPlusArray(firstCol, cols)).with(expression)

/**
 * @include [CommonUpdateFunctionDoc]
 * This overload is a combination of [update] and [with][Update.with].
 *
 * @include [SelectingColumns.ColumnNamesApi]
 *
 * {@include [ExpressionsGivenRow.RowValueExpression.WithExample]}
 * {@set [ExpressionsGivenRow.OPERATION] [update][update]<code>`("city")`</code>}
 *
 * @include [Update.ColumnNamesParam]
 * @param [expression] The {@include [ExpressionsGivenRow.RowValueExpressionLink]} to update the rows with.
 */
public fun <T> DataFrame<T>.update(
    firstCol: String,
    vararg cols: String,
    expression: UpdateExpression<T, Any?, Any?>,
): DataFrame<T> = update(*headPlusArray(firstCol, cols)).with(expression)

/**
 * Specific version of [with] that simply sets the value of each selected row to {@get [FIRST]}.
 *
 * For example:
 *
 * `df.`[update][update]` { id }.`[where][Update.where]` { it < 0 }.`{@get [SECOND]}`
 *
 * For more information: {@include [DocumentationUrls.Update]}
 */
@ExcludeFromSources
private interface CommonSpecificWithDoc {

    /** Arg for the resulting value */
    private typealias FIRST = Nothing

    /** Arg for the function call */
    private typealias SECOND = Nothing
}

/**
 * ## With Null
 * @include [CommonSpecificWithDoc]
 * {@set [CommonSpecificWithDoc.FIRST] `null`}
 * {@set [CommonSpecificWithDoc.SECOND] [withNull][withNull]`()}
 */
@Interpretable("UpdateWithNull")
@Refine
public fun <T, C> Update<T, C>.withNull(): DataFrame<T> = with { null }

/**
 * ## With Zero
 * @include [CommonSpecificWithDoc]
 * {@set [CommonSpecificWithDoc.FIRST] `0`}
 * {@set [CommonSpecificWithDoc.SECOND] [withZero][withZero]`()}
 */
@Interpretable("UpdateWithZero")
@Refine
public fun <T, C> Update<T, C>.withZero(): DataFrame<T> = updateWithValuePerColumnImpl { 0 as C }
