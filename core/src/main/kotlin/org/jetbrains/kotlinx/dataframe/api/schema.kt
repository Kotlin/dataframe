package org.jetbrains.kotlinx.dataframe.api

import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.DataRow
import org.jetbrains.kotlinx.dataframe.annotations.DataSchema
import org.jetbrains.kotlinx.dataframe.annotations.RequiredByIntellijPlugin
import org.jetbrains.kotlinx.dataframe.columns.ColumnGroup
import org.jetbrains.kotlinx.dataframe.columns.FrameColumn
import org.jetbrains.kotlinx.dataframe.documentation.DocumentationUrls
import org.jetbrains.kotlinx.dataframe.documentation.ExcludeFromSources
import org.jetbrains.kotlinx.dataframe.impl.api.compileTimeSchemaImpl
import org.jetbrains.kotlinx.dataframe.impl.owner
import org.jetbrains.kotlinx.dataframe.impl.schema.extractSchema
import org.jetbrains.kotlinx.dataframe.schema.DataFrameSchema

@ExcludeFromSources
internal interface SchemaDocs {

    /**
     * A [DataFrame] has two schemas that do not have to agree:
     * the **runtime** one, read from the columns it holds, and the **compile-time** one,
     * read from the type argument `T` of `DataFrame<T>`.
     * They differ when the type does not fit the columns, for example after a [cast]
     * to a schema the data does not have; comparing them is how you notice.
     *
     * Use [print][DataFrameSchema.print] to write a schema out as a tree,
     * and [compare][DataFrameSchema.compare] to relate two schemas to each other.
     */
    @ExcludeFromSources
    typealias SchemaSourcesSnippet = Nothing

    /**
     * {@comment The input of the `schema` examples below. KDoc-snippet.
     *    Every output that follows it is an expected value in `SchemaKDocExampleTests`.}
     * The examples below use the same [DataFrame] as the
     * [`schema` page on the documentation website]({@include [DocumentationUrls.Url]}/schema.html):
     * a `name` [column group][ColumnGroup] holding `firstName` and `lastName`,
     * and the columns `age`, `city`, `weight` and `isHappy`.
     */
    @ExcludeFromSources
    typealias ExampleDataSnippet = Nothing
}

// region DataRow

/**
 * Returns the runtime [DataFrameSchema] of the [DataFrame] this row is part of.
 *
 * The result describes all columns of that [DataFrame], not just the values of this one row,
 * so every row of the same [DataFrame] gives the same schema.
 * For a row taken out of a [column group][ColumnGroup], it is the schema of that group.
 *
 * @include [SchemaDocs.SchemaSourcesSnippet]
 *
 * For more information: {@include [DocumentationUrls.Schema]}
 *
 * ### Example
 * @include [SchemaDocs.ExampleDataSnippet]
 *
 * ```kotlin
 * // the columns of df, not the values of the single row
 * df.first().schema().columns.keys // [name, age, city, weight, isHappy]
 * ```
 *
 * @return The [DataFrameSchema] of the [DataFrame] this row is part of.
 * @see [DataFrame.schema]
 * @see [DataFrame.compileTimeSchema]
 */
public fun DataRow<*>.schema(): DataFrameSchema = owner.schema()

// endregion

// region DataFrame

/**
 * Returns the runtime [DataFrameSchema] of this [DataFrame], read from the columns it holds.
 *
 * Because it comes from the columns and not from the type argument of this [DataFrame],
 * it always fits the data.
 * A [column group][ColumnGroup] contributes the schema of its nested columns;
 * a [frame column][FrameColumn] contributes only the columns that all of its
 * non-empty dataframes have.
 *
 * @include [SchemaDocs.SchemaSourcesSnippet]
 *
 * For more information: {@include [DocumentationUrls.Schema]}
 *
 * ### Example
 * @include [SchemaDocs.ExampleDataSnippet]
 *
 * ```kotlin
 * df.schema()
 * ```
 *
 * Written out, a [column group][ColumnGroup] is shown by indentation:
 *
 * ```text
 * name:
 *     firstName: String
 *     lastName: String
 * age: Int
 * city: String?
 * weight: Int?
 * isHappy: Boolean
 * ```
 *
 * A [frame column][FrameColumn] is shown by `*`, with the columns its dataframes share
 * indented under it:
 *
 * ```kotlin
 * val nested = dataFrameOf("g")(
 *     dataFrameOf("a", "b")(1, 2),
 *     dataFrameOf("a", "b")(3, 4),
 * )
 * nested.schema()
 * ```
 *
 * ```text
 * g: *
 *     a: Int
 *     b: Int
 * ```
 *
 * @return The [DataFrameSchema] of this [DataFrame].
 * @see [DataFrame.compileTimeSchema]
 * @see [DataRow.schema]
 * @see [GroupBy.schema]
 */
@RequiredByIntellijPlugin
public fun DataFrame<*>.schema(): DataFrameSchema = extractSchema()

// endregion

// region GroupBy

/**
 * Returns the runtime [DataFrameSchema] of this [GroupBy] seen as a [DataFrame]:
 * the key columns, followed by a [frame column][FrameColumn] holding the groups.
 *
 * This is the schema of [toDataFrame][GroupBy.toDataFrame], so the group column carries its
 * default name `group` here — unless a key column is already called `group`, in which case
 * the groups get the next free name, `group1`.
 *
 * @include [SchemaDocs.SchemaSourcesSnippet]
 *
 * For more information: {@include [DocumentationUrls.Schema]}
 *
 * ### Example
 * @include [SchemaDocs.ExampleDataSnippet]
 *
 * ```kotlin
 * df.groupBy { city }.schema()
 * ```
 *
 * The key column comes first, and the groups keep every column of `df`:
 *
 * ```text
 * city: String?
 * group: *
 *     name:
 *         firstName: String
 *         lastName: String
 *     age: Int
 *     city: String?
 *     weight: Int?
 *     isHappy: Boolean
 * ```
 *
 * @return The [DataFrameSchema] of this [GroupBy] as a [DataFrame].
 * @see [GroupBy.toDataFrame]
 * @see [DataFrame.schema]
 */
public fun GroupBy<*, *>.schema(): DataFrameSchema = toDataFrame().schema()

// endregion

// region compileTimeSchema

/**
 * Returns the compile-time [DataFrameSchema] of this [DataFrame]:
 * the schema that follows from its type argument [T], not from the columns it holds.
 *
 * [T] is a schema marker — a [DataSchema] declaration you wrote yourself,
 * or the one the compiler plugin produced for the result of an operation.
 * The columns are the properties of [T], whether or not it carries the [DataSchema]
 * annotation. A type with no properties therefore gives a schema with no columns —
 * as does `DataFrame<*>`, where [T] is `Any?`.
 *
 * @include [SchemaDocs.SchemaSourcesSnippet]
 *
 * For more information: {@include [DocumentationUrls.Schema]}
 *
 * On schema markers and the plugin that writes them: {@include [DocumentationUrls.CompilerPlugin]}
 *
 * ### Example
 * {@comment Both outputs below are expected values in `SchemaTests` — not in
 *    `SchemaKDocExampleTests`, which cannot declare its own `Person` marker.}
 * ```kotlin
 * @DataSchema
 * interface Person {
 *     val name: String
 *     val age: Int
 * }
 *
 * val df = dataFrameOf("name", "age")("Alice", 15).cast<Person>()
 *
 * // name: String, age: Int — sorted like the columns of df
 * df.compileTimeSchema()
 *
 * // age: Int, name: String — `Person` is an interface and has no constructor to take an order
 * // from, so this is the reflection order, neither the declaration order nor the order of df
 * df.compileTimeSchema(ordered = false)
 * ```
 *
 * @param [ordered] If `true` (the default), the columns are sorted to match the order of the
 *   [runtime schema][DataFrame.schema], so that the two schemas are easy to compare;
 *   a column the runtime schema does not have comes first.
 *   If `false`, the columns are ordered as they are represented in the compiler plugin:
 *   when [T] has a primary constructor, or a single constructor, its parameter order wins.
 *   That holds for any class with such a constructor, `data` or not; a Java record is the one
 *   exception, its constructor cannot be read.
 *   Without such a constructor — for an interface marker, for instance — the order is the one
 *   reflection reports the properties of [T] in, which could be neither their declaration order
 *   nor the order of the columns, depending on your Kotlin version.
 * @return The [DataFrameSchema] that follows from the type argument [T] of this [DataFrame].
 * @see [DataFrame.schema]
 */
public inline fun <reified T> DataFrame<T>.compileTimeSchema(ordered: Boolean = true): DataFrameSchema =
    compileTimeSchemaImpl(if (ordered) schema() else null, T::class)

// endregion
