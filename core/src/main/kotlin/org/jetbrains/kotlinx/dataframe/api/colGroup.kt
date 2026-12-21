package org.jetbrains.kotlinx.dataframe.api

import org.jetbrains.kotlinx.dataframe.ColumnGroupReference
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.DataRow
import org.jetbrains.kotlinx.dataframe.annotations.AccessApiOverload
import org.jetbrains.kotlinx.dataframe.columns.ColumnAccessor
import org.jetbrains.kotlinx.dataframe.columns.ColumnGroup
import org.jetbrains.kotlinx.dataframe.columns.ColumnPath
import org.jetbrains.kotlinx.dataframe.columns.ColumnSet
import org.jetbrains.kotlinx.dataframe.columns.ColumnWithPath
import org.jetbrains.kotlinx.dataframe.columns.SingleColumn
import org.jetbrains.kotlinx.dataframe.documentation.AccessApiLink
import org.jetbrains.kotlinx.dataframe.documentation.DocumentationUrls
import org.jetbrains.kotlinx.dataframe.documentation.DslGrammarTemplateColumnsSelectionDsl.DslGrammarTemplate
import org.jetbrains.kotlinx.dataframe.documentation.ExcludeFromSources
import org.jetbrains.kotlinx.dataframe.documentation.Indent
import org.jetbrains.kotlinx.dataframe.documentation.Issues
import org.jetbrains.kotlinx.dataframe.documentation.LineBreak
import org.jetbrains.kotlinx.dataframe.impl.columns.getAt
import org.jetbrains.kotlinx.dataframe.impl.columns.onResolve
import org.jetbrains.kotlinx.dataframe.impl.columns.singleImpl
import org.jetbrains.kotlinx.dataframe.impl.columns.transformSingle
import org.jetbrains.kotlinx.dataframe.util.DEPRECATED_ACCESS_API
import kotlin.reflect.KProperty

// region ColumnsSelectionDsl

/**
 * ## Column Group {@include [ColumnsSelectionDslLink]}
 *
 * See [Grammar] for all functions in this interface.
 * @param _UNUSED {@include [Issues.ConflictingOverloadsK2Link]}
 */
public interface ColGroupColumnsSelectionDsl<out _UNUSED> {

    /**
     * ## Col Group Grammar
     *
     * @include [DslGrammarTemplate]
     * {@set [DslGrammarTemplate.DEFINITIONS]
     *  {@include [DslGrammarTemplate.ColumnSetDef]}
     *  {@include [LineBreak]}
     *  {@include [DslGrammarTemplate.ColumnGroupDef]}
     *  {@include [LineBreak]}
     *  {@include [DslGrammarTemplate.ColumnDef]}
     *  {@include [LineBreak]}
     *  {@include [DslGrammarTemplate.IndexDef]}
     *  {@include [LineBreak]}
     *  {@include [DslGrammarTemplate.ColumnTypeDef]}
     * }
     *
     * {@set [DslGrammarTemplate.PLAIN_DSL_FUNCTIONS]
     *  {@include [PlainDslName]}`[`**`<`**{@include [DslGrammarTemplate.ColumnTypeRef]}**`>`**`]`**`(`**{@include [DslGrammarTemplate.ColumnRef]}`  |  `{@include [DslGrammarTemplate.IndexRef]}**`)`**
     * }
     *
     * {@set [DslGrammarTemplate.COLUMN_SET_FUNCTIONS]
     *  {@include [Indent]}{@include [ColumnSetName]}**`(`**{@include [DslGrammarTemplate.IndexRef]}**`)`**
     * }
     *
     * {@set [DslGrammarTemplate.COLUMN_GROUP_FUNCTIONS]
     *  {@include [Indent]}{@include [ColumnGroupName]}`[`**`<`**{@include [DslGrammarTemplate.ColumnTypeRef]}**`>`**`]`**`(`**{@include [DslGrammarTemplate.ColumnRef]}`  |  `{@include [DslGrammarTemplate.IndexRef]}**`)`**
     * }
     */
    public interface Grammar {

        /** [**`colGroup`**][ColumnsSelectionDsl.colGroup] */
        @ExcludeFromSources
        public typealias PlainDslName = Nothing

        /** __`.`__[**`colGroup`**][ColumnsSelectionDsl.colGroup] */
        @ExcludeFromSources
        public typealias ColumnSetName = Nothing

        /** __`.`__[**`colGroup`**][ColumnsSelectionDsl.colGroup] */
        @ExcludeFromSources
        public typealias ColumnGroupName = Nothing
    }

    /**
     * ## Col Group
     *
     * Creates a [ColumnAccessor] (or [SingleColumn]) for a column group with the given argument which can be either
     * an index ([Int]) or a reference to a column
     * ([String], [ColumnPath], [KProperty], or [ColumnAccessor]; any {@include [AccessApiLink]}).
     *
     * This is a DSL-shorthand for [columnGroup] and can be both typed and untyped (in case you're supplying
     * a column name, -path, or index). In addition, extra runtime checks are in place to ensure that the column
     * you specify is actually a column group.
     * The function can also be called on [ColumnGroups][ColumnGroupReference] to create
     * an accessor for a column group inside a [ColumnGroup].
     * {@include [LineBreak]}
     * $[CommonColGroupDocs.NOTE]
     *
     * For more information: {@include [DocumentationUrls.ColGroup]}
     *
     * ### Check out: [Grammar]
     *
     * #### For example:
     *
     * `df.`[select][DataFrame.select]`  {  `[colGroup][colGroup]`<`[String][String]`>("colGroupA") }`
     *
     * `df.`[select][DataFrame.select]`  {  `[colGroup][colGroup]`(SomeType::colGroupB) }`
     *
     * `df.`[select][DataFrame.select]` { myColumnGroup.`[colGroup][colGroup]`(1) }`
     *
     * #### Examples for this overload:
     *
     * $[CommonColGroupDocs.EXAMPLE]
     *
     * To create a [ColumnAccessor] for another kind of column, take a look at the functions
     * [col][ColumnsSelectionDsl.col],
     * [valueCol][ColumnsSelectionDsl.valueCol],
     * and [frameCol][ColumnsSelectionDsl.frameCol].
     *
     * @return A [ColumnAccessor] for the column group with the given argument if possible, else a [SingleColumn].
     * @throws [IllegalStateException\] if the column with the given argument does not exist.
     * @throws [IllegalArgumentException\] if the column with the given argument is not a column group.
     *
     * @see [columnGroup\]
     * @see [ColumnsSelectionDsl.frameCol\]
     * @see [ColumnsSelectionDsl.valueCol\]
     * @see [ColumnsSelectionDsl.col\]
     * {@set [CommonColGroupDocs.NOTE]}
     */
    @ExcludeFromSources
    private interface CommonColGroupDocs {

        // Example argument, can be either {@include [SingleExample]} or {@include [DoubleExample]}
        typealias EXAMPLE = Nothing

        /**
         * `df.`[select][DataFrame.select]` { $[CommonColGroupDocs.RECEIVER]`[colGroup][colGroup]`($[CommonColGroupDocs.ARG]) \}`
         */
        typealias SingleExample = Nothing

        /**
         * `df.`[select][DataFrame.select]` { $[CommonColGroupDocs.RECEIVER]`[colGroup][colGroup]`($[CommonColGroupDocs.ARG]) \}`
         *
         * `df.`[select][DataFrame.select]` { $[CommonColGroupDocs.RECEIVER]`[colGroup][colGroup]`<`[String][String]`>($[CommonColGroupDocs.ARG]) \}`
         */
        typealias DoubleExample = Nothing

        // Receiver argument for the example(s)
        typealias RECEIVER = Nothing

        // Argument for the example(s)
        typealias ARG = Nothing

        // Optional note
        typealias NOTE = Nothing

        /** @param [C\] The type of the column group. */
        typealias ColumnGroupTypeParam = Nothing
    }

    // region reference

    /**
     * @include [CommonColGroupDocs]
     * {@set [CommonColGroupDocs.ARG] columnGroupA}
     * {@set [CommonColGroupDocs.EXAMPLE] {@include [CommonColGroupDocs.SingleExample]}}
     * @param [colGroup\] The [ColumnAccessor] pointing to the column group.
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    @ExcludeFromSources
    private typealias ColGroupReferenceDocs = Nothing

    /**
     * @include [ColGroupReferenceDocs] {@set [CommonColGroupDocs.RECEIVER]}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> colGroup(colGroup: ColumnAccessor<DataRow<C>>): ColumnAccessor<DataRow<C>> =
        colGroup.ensureIsColumnGroup()

    /**
     * @include [ColGroupReferenceDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> SingleColumn<DataRow<*>>.colGroup(colGroup: ColumnAccessor<DataRow<C>>): SingleColumn<DataRow<C>> =
        this.ensureIsColumnGroup().transformSingle {
            val child = it.getCol(colGroup)
                ?: throw IllegalStateException(
                    "ColumnGroup '${colGroup.path()}' not found in column group '${it.path}'",
                )
            listOf(child.ensureIsColumnGroup())
        }.singleImpl()

    /**
     * @include [ColGroupReferenceDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> ColumnAccessor<DataRow<*>>.colGroup(
        colGroup: ColumnAccessor<DataRow<C>>,
    ): ColumnAccessor<DataRow<C>> = this.ensureIsColumnGroup().columnGroup<C>(colGroup.path()).ensureIsColumnGroup()

    /**
     * @include [ColGroupReferenceDocs] {@set [CommonColGroupDocs.RECEIVER] "myColumnGroup".}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> String.colGroup(colGroup: ColumnAccessor<DataRow<C>>): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup<C>(colGroup.path()).ensureIsColumnGroup()

    /**
     * @include [ColGroupReferenceDocs] {@set [CommonColGroupDocs.RECEIVER] Type::myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> KProperty<*>.colGroup(colGroup: ColumnAccessor<DataRow<C>>): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup<C>(colGroup.path()).ensureIsColumnGroup()

    /**
     * @include [ColGroupReferenceDocs] {@set [CommonColGroupDocs.RECEIVER] "pathTo"["myColumnGroup"].}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> ColumnPath.colGroup(colGroup: ColumnAccessor<DataRow<C>>): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup<C>(colGroup.path()).ensureIsColumnGroup()

    // endregion

    // region name

    /**
     * @include [CommonColGroupDocs]
     * {@set [CommonColGroupDocs.ARG] "columnGroupName"}
     * {@set [CommonColGroupDocs.EXAMPLE] {@include [CommonColGroupDocs.DoubleExample]}}
     * @param [name\] The name of the column group.
     */
    @ExcludeFromSources
    private typealias ColGroupNameDocs = Nothing

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER]}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun colGroup(name: String): ColumnAccessor<DataRow<*>> = columnGroup<Any?>(name).ensureIsColumnGroup()

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER]}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> colGroup(name: String): ColumnAccessor<DataRow<C>> = columnGroup<C>(name).ensureIsColumnGroup()

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun SingleColumn<DataRow<*>>.colGroup(name: String): SingleColumn<DataRow<*>> = colGroup<Any?>(name)

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> SingleColumn<DataRow<*>>.colGroup(name: String): SingleColumn<DataRow<C>> =
        this.ensureIsColumnGroup().transformSingle {
            val child = it.getCol(name)?.cast<DataRow<C>>()
                ?: throw IllegalStateException("Column group '$name' not found in column group '${it.path}'")
            listOf(child.ensureIsColumnGroup())
        }.singleImpl()

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun ColumnAccessor<DataRow<*>>.colGroup(name: String): ColumnAccessor<DataRow<*>> = colGroup<Any?>(name)

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> ColumnAccessor<DataRow<*>>.colGroup(name: String): ColumnAccessor<DataRow<C>> =
        this.ensureIsColumnGroup().columnGroup<C>(name).ensureIsColumnGroup()

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER] "myColumnGroup".}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun String.colGroup(name: String): ColumnAccessor<DataRow<*>> = colGroup<Any?>(name)

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER] "myColumnGroup".}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> String.colGroup(name: String): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup<C>(name).ensureIsColumnGroup()

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER] Type::myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun KProperty<*>.colGroup(name: String): ColumnAccessor<DataRow<*>> = colGroup<Any?>(name)

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER] Type::myColumnGroup.}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> KProperty<*>.colGroup(name: String): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup<C>(name).ensureIsColumnGroup()

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER] "pathTo"["myColumnGroup"].}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun ColumnPath.colGroup(name: String): ColumnAccessor<DataRow<*>> = colGroup<Any?>(name)

    /**
     * @include [ColGroupNameDocs] {@set [CommonColGroupDocs.RECEIVER] "pathTo"["myColumnGroup"].}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> ColumnPath.colGroup(name: String): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup<C>(name).ensureIsColumnGroup()

    // endregion

    // region path

    /**
     * @include [CommonColGroupDocs]
     * {@set [CommonColGroupDocs.ARG] "pathTo"["columnGroupName"\] }
     * {@set [CommonColGroupDocs.EXAMPLE] {@include [CommonColGroupDocs.DoubleExample]}}
     * @param [path\] The path to the column group.
     */
    @ExcludeFromSources
    private typealias ColGroupPathDocs = Nothing

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER]}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun colGroup(path: ColumnPath): ColumnAccessor<DataRow<*>> = columnGroup<Any?>(path).ensureIsColumnGroup()

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER]}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> colGroup(path: ColumnPath): ColumnAccessor<DataRow<C>> = columnGroup<C>(path).ensureIsColumnGroup()

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun SingleColumn<DataRow<*>>.colGroup(path: ColumnPath): SingleColumn<DataRow<*>> = colGroup<Any?>(path)

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> SingleColumn<DataRow<*>>.colGroup(path: ColumnPath): SingleColumn<DataRow<C>> =
        this.ensureIsColumnGroup()
            .transformSingle {
                val child = it.getCol(path)?.cast<DataRow<C>>()
                    ?: throw IllegalStateException("Column group '$path' not found in column group '${it.path}'")
                listOf(child.ensureIsColumnGroup())
            }.singleImpl()

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun ColumnAccessor<DataRow<*>>.colGroup(path: ColumnPath): ColumnAccessor<DataRow<*>> = colGroup<Any?>(path)

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> ColumnAccessor<DataRow<*>>.colGroup(path: ColumnPath): ColumnAccessor<DataRow<C>> =
        this.ensureIsColumnGroup().columnGroup<C>(path).ensureIsColumnGroup()

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER] "myColumnGroup".}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun String.colGroup(path: ColumnPath): ColumnAccessor<DataRow<*>> = colGroup<Any?>(path)

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER] "myColumnGroup".}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> String.colGroup(path: ColumnPath): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup<C>(path).ensureIsColumnGroup()

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER] Type::myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun KProperty<*>.colGroup(path: ColumnPath): ColumnAccessor<DataRow<*>> = colGroup<Any?>(path)

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER] Type::myColumnGroup.}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> KProperty<*>.colGroup(path: ColumnPath): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup<C>(path).ensureIsColumnGroup()

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER] "pathTo"["myColumnGroup"].}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun ColumnPath.colGroup(path: ColumnPath): ColumnAccessor<DataRow<*>> = colGroup<Any?>(path)

    /**
     * @include [ColGroupPathDocs] {@set [CommonColGroupDocs.RECEIVER] "pathTo"["myColumnGroup"].}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> ColumnPath.colGroup(path: ColumnPath): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup<C>(path).ensureIsColumnGroup()

    // endregion

    // region property

    /**
     * @include [CommonColGroupDocs]
     * {@set [CommonColGroupDocs.ARG] Type::columnGroupA}
     * {@set [CommonColGroupDocs.EXAMPLE] {@include [CommonColGroupDocs.SingleExample]}}
     * @param [property\] The [KProperty] reference to the column group.
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    @ExcludeFromSources
    private typealias ColGroupKPropertyDocs = Nothing

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER]}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    @JvmName("colGroupDataRowKProperty")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun <C> colGroup(property: KProperty<DataRow<C>>): SingleColumn<DataRow<C>> =
        columnGroup(property).ensureIsColumnGroup()

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER]}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> colGroup(property: KProperty<C>): SingleColumn<DataRow<C>> =
        columnGroup(property).ensureIsColumnGroup()

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    @JvmName("colGroupDataRowKProperty")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun <C> SingleColumn<DataRow<*>>.colGroup(property: KProperty<DataRow<C>>): SingleColumn<DataRow<C>> =
        colGroup<C>(property.name)

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> SingleColumn<DataRow<*>>.colGroup(property: KProperty<C>): SingleColumn<DataRow<C>> =
        colGroup<C>(property.name)

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    @JvmName("colGroupDataRowKProperty")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun <C> ColumnAccessor<DataRow<*>>.colGroup(property: KProperty<DataRow<C>>): ColumnAccessor<DataRow<C>> =
        this.ensureIsColumnGroup().columnGroup(property).ensureIsColumnGroup()

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> ColumnAccessor<DataRow<*>>.colGroup(property: KProperty<C>): ColumnAccessor<DataRow<C>> =
        this.ensureIsColumnGroup().columnGroup(property).ensureIsColumnGroup()

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER] "myColumnGroup".}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    @JvmName("colGroupDataRowKProperty")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun <C> String.colGroup(property: KProperty<DataRow<C>>): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup(property).ensureIsColumnGroup()

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER] "myColumnGroup".}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> String.colGroup(property: KProperty<C>): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup(property).ensureIsColumnGroup()

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER] Type::myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    @JvmName("colGroupDataRowKProperty")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun <C> KProperty<*>.colGroup(property: KProperty<DataRow<C>>): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup(property).ensureIsColumnGroup()

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER] Type::myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> KProperty<*>.colGroup(property: KProperty<C>): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup(property).ensureIsColumnGroup()

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER] "pathTo"["myColumnGroup"].}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    @JvmName("colGroupDataRowKProperty")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun <C> ColumnPath.colGroup(property: KProperty<DataRow<C>>): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup(property).ensureIsColumnGroup()

    /**
     * @include [ColGroupKPropertyDocs] {@set [CommonColGroupDocs.RECEIVER] "pathTo"["myColumnGroup"].}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> ColumnPath.colGroup(property: KProperty<C>): ColumnAccessor<DataRow<C>> =
        columnGroup(this).ensureIsColumnGroup().columnGroup(property).ensureIsColumnGroup()

    // endregion

    // region index

    /**
     * @include [CommonColGroupDocs]
     * {@set [CommonColGroupDocs.ARG] 0}
     * {@set [CommonColGroupDocs.EXAMPLE] {@include [CommonColGroupDocs.DoubleExample]}}
     * @param [index\] The index of the column group.
     * @throws [IndexOutOfBoundsException\] if the index is out of bounds.
     */
    @ExcludeFromSources
    private typealias ColGroupIndexDocs = Nothing

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER] `[colsOf][ColumnsSelectionDsl.colsOf]`<`[Int][Int]`>().}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     * {@set [CommonColGroupDocs.EXAMPLE] {@include [CommonColGroupDocs.SingleExample]}}
     */
    @JvmName("ColumnSetDataRowColGroupIndex")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun <C> ColumnSet<DataRow<C>>.colGroup(index: Int): SingleColumn<DataRow<C>> =
        getAt(index).ensureIsColumnGroup()

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER] `[colsOf][ColumnsSelectionDsl.colsOf]`<`[Int][Int]`>().}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     * {@set [CommonColGroupDocs.EXAMPLE] {@include [CommonColGroupDocs.SingleExample]}}
     */
    public fun ColumnSet<*>.colGroup(index: Int): SingleColumn<DataRow<*>> =
        getAt(index).cast<DataRow<*>>().ensureIsColumnGroup()

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER]}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun ColumnsSelectionDsl<*>.colGroup(index: Int): SingleColumn<DataRow<*>> = colGroup<Any?>(index)

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER]}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> ColumnsSelectionDsl<*>.colGroup(index: Int): SingleColumn<DataRow<C>> =
        asSingleColumn().colGroup<C>(index)

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun SingleColumn<DataRow<*>>.colGroup(index: Int): SingleColumn<DataRow<*>> = colGroup<Any?>(index)

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER] myColumnGroup.}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> SingleColumn<DataRow<*>>.colGroup(index: Int): SingleColumn<DataRow<C>> =
        this.ensureIsColumnGroup()
            .allColumnsInternal()
            .getAt(index)
            .cast<DataRow<C>>()
            .ensureIsColumnGroup()

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER] "myColumnGroup".}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun String.colGroup(index: Int): SingleColumn<DataRow<*>> = colGroup<Any?>(index)

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER] "myColumnGroup".}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> String.colGroup(index: Int): SingleColumn<DataRow<C>> = columnGroup(this).colGroup<C>(index)

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER] Type::myColumnGroup.}
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun KProperty<*>.colGroup(index: Int): SingleColumn<DataRow<*>> = colGroup<Any?>(index)

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER] Type::myColumnGroup.}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    @AccessApiOverload
    @Deprecated(DEPRECATED_ACCESS_API)
    public fun <C> KProperty<*>.colGroup(index: Int): SingleColumn<DataRow<C>> = columnGroup(this).colGroup<C>(index)

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER] "pathTo"["myColumnGroup"].}
     */
    @JvmName("colGroupUnTyped")
    @Suppress("INAPPLICABLE_JVM_NAME")
    public fun ColumnPath.colGroup(index: Int): SingleColumn<DataRow<*>> = colGroup<Any?>(index)

    /**
     * @include [ColGroupIndexDocs] {@set [CommonColGroupDocs.RECEIVER] "pathTo"["myColumnGroup"].}
     * @include [CommonColGroupDocs.ColumnGroupTypeParam]
     */
    public fun <C> ColumnPath.colGroup(index: Int): SingleColumn<DataRow<C>> = columnGroup(this).colGroup<C>(index)

    // endregion
}

/**
 * Checks the validity of this [SingleColumn],
 * by adding a check to see if it's a [ColumnGroup] (so, a [SingleColumn]<*>)
 * and throwing an [IllegalArgumentException] if it's not.
 */
@PublishedApi
internal fun <C> SingleColumn<DataRow<C>>.ensureIsColumnGroup(): SingleColumn<DataRow<C>> =
    onResolve { col: ColumnWithPath<*>? ->
        require(col?.isColumnGroup() != false) {
            "Column at '${col?.path?.joinToString()}' is not a ColumnGroup, but a ${col?.kind()}."
        }
    }

/** @include [SingleColumn.ensureIsColumnGroup] */
internal fun <C> ColumnAccessor<DataRow<C>>.ensureIsColumnGroup(): ColumnAccessor<DataRow<C>> =
    onResolve { col: ColumnWithPath<*>? ->
        require(col?.isColumnGroup() != false) {
            "Column at '${col?.path?.joinToString()}' is not a ColumnGroup, but a ${col?.kind()}."
        }
    }

/** @include [SingleColumn.ensureIsColumnGroup] */
@IgnorableReturnValue
internal fun <C> ColumnWithPath<DataRow<C>>.ensureIsColumnGroup(): ColumnWithPath<DataRow<C>> =
    also { col: ColumnWithPath<*>? ->
        require(col?.isColumnGroup() != false) {
            "Column at '${col?.path?.joinToString()}' is not a ColumnGroup, but a ${col?.kind()}."
        }
    }

// endregion
