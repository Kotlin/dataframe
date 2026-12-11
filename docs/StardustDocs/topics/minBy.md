[//]: # (title: minBy)

Returns the first [row](DataRow.md) that has the smallest value in the given column, or throws an exception 
if [`DataFrame`](DataFrame.md) is empty.

For `Double`/`Float` values, `NaN` is propagated like in [`min / max`](minmax.md): the first row with `NaN` is
returned, unless `skipNaN = true`, which ignores `NaN` values, also when the column is given by name.

**API reference**: [`minBy`](https://kotlin.github.io/dataframe/api-docs/core/org.jetbrains.kotlinx.dataframe.api/min-by.html)

## minByOrNull

Returns the first [row](DataRow.md) that has the smallest value in the given column, 
or `null` if [`DataFrame`](DataFrame.md) is empty.
