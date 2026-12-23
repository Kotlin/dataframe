[//]: # (title: DataColumn)

[`DataColumn`](DataColumn.md) represents a column of values.
It can store objects of primitive or reference types, 
or other [`DataFrame`](DataFrame.md) objects.

See [how to create columns](createColumn.md) or explore the [`DataColumn` Dokka API](https://kotlin.github.io/dataframe/api-docs/core/org.jetbrains.kotlinx.dataframe/-data-column/index.html).

### Properties
* `name: String` — name of the column; should be unique within the containing dataframe
* `path: ColumnPath` — path to the column; depends on the way the column was retrieved from the dataframe
* `type: KType` — type of elements in the column
* `hasNulls: Boolean` — flag indicating whether the column contains `null` values
* `values: Iterable<T>` — column data
* `size: Int` — number of elements in the column

### Column kinds
[`DataColumn`](DataColumn.md) instances can be one of three subtypes: `ValueColumn`, [`ColumnGroup`](DataColumn.md#columngroup) or [`FrameColumn`](DataColumn.md#framecolumn)

#### ValueColumn

Represents a sequence of values. 

It can store values of primitive (integers, strings, decimals, etc.) or reference types.
It stores its values in [Immutable Arrays](https://github.com/daniel-rusu/pods4k/tree/main/immutable-arrays):
values of primitive types (`Int`, `Long`, `Double`, `Boolean`, etc.) are kept in primitive arrays without boxing,
also when they are nullable (`Int?`, ...), with one bit per value marking the `null` values.
All other values are kept in an array of references.
A column of a primitive type, nullable or not, always has this primitive storage, however it was created,
as long as its values really are of that type.
The values are copied into this storage when the column is created,
so changing the list a column was created from doesn't affect the column.
`values` returns a read-only [`List`](https://kotlinlang.org/api/latest/jvm/stdlib/kotlin.collections/-list/) view
of the storage that cannot be modified, not even after a cast to `MutableList`.

> Creating a `ValueColumn` of `DataFrame` is not allowed. Create a `FrameColumn` instead.
> One exception: `ValueColumn<DataFrame<*>?>` is allowed, since `FrameColumn`s cannot contain `null`s.
>
> {style="warning"}

#### ColumnGroup

Container for nested columns. Used to create column hierarchy.

You can create column groups using the group operation or by splitting inward — see [group](group.md) and [split](split.md) for details.

#### FrameColumn

Special kind of [`DataColumn`](DataColumn.md) that stores other [`DataFrame`](DataFrame.md) objects as elements. 

[`DataFrame`](DataFrame.md) stored in [`FrameColumn`](DataColumn.md#framecolumn) may have different schemas. 

[`FrameColumn`](DataColumn.md#framecolumn) may appear after [reading](read.md) from JSON or other hierarchical data structures, or after grouping operations such as [groupBy](groupBy.md) or [pivot](pivot.md).

> A `FrameColumn` cannot contain `null` values. Use empty [`DataFrames`](DataFrame.md) inside a `FrameColumn` or
> create a `ValueColumn<DataFrame<*>?>` instead.
>
> {style="warning"}
