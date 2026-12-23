# AGENTS.md — core

Guidance for this module. See the root `AGENTS.md` for repo-wide build/style/KoDEx rules; only module-specific
details are here. `core` is the base module (artifact `dataframe-core`) — it has no dependency on any other
`dataframe-*` module; everything else depends on it.

Paths below abbreviate `core/src/main/kotlin/org/jetbrains/kotlinx/dataframe/` as `…/`.

## Central types & the column model

Top-level public interfaces, each in its own file at `…/`:

- **`DataFrame<out T>`** (`DataFrame.kt`) — immutable, ordered list of columns (distinct non-empty names, equal
  sizes). `T` is a **schema marker** (covariant), not stored data — it resolves the generated typesafe extension
  properties (see Codegen). Impl in `impl/DataFrameImpl.kt`.
- **`DataColumn<out T>`** (`DataColumn.kt`) — named, typed column; its companion is the main factory
  (`createValueColumn`, `createColumnGroup`, `createFrameColumn`, `createByInference`).
  `columnOf`/`dataFrameOf` infer a column's runtime type from its values (`createColumnGuessingType`,
  the explicit generic is only an upper bound) — a runtime type check sees the inferred type, not the
  static Kotlin type.
- **`DataRow<out T>`** (`DataRow.kt`) — a single row (`index()`, `df()`, cell getters). Impl `impl/DataRowImpl.kt`.
- Access hierarchy: **`ColumnsScope`** (`ColumnsScope.kt`, minimal `get(name)`) ⊃ **`ColumnsContainer`**
  (`ColumnsContainer.kt`) ⊃ `DataFrame`. Generated extension properties hang off `ColumnsScope<Schema>`.

**Column kinds** (`columns/ColumnKind.kt`: `Value`/`Group`/`Frame`) are what make schemas *hierarchical*:

- `ValueColumn<T>` (`columns/ValueColumn.kt`) — plain values.
- `ColumnGroup<T>` (`columns/ColumnGroup.kt`) — a nested set of columns; behaves as both a column **and** a
  `DataFrame`. This is how nested/JSON-like structures are represented.
- `FrameColumn<T>` (`columns/FrameColumn.kt`) — each cell is itself a `DataFrame` (produced by `groupBy`).

Value and frame columns (`impl/columns/DataColumnImpl.kt`) keep their values in **`ColumnStorage`**
(`impl/columns/ColumnStorage.kt`): an immutable `List` view over a pods4k Immutable Array, with primitive arrays
for primitive types; for nullable ones (`Int?`, …) a `NullMask` bitmap marks the `null` values, and storage
without `null` values has no mask. `ColumnStorage.isNull(index)` checks without boxing. A column of a primitive type
(`Int`, `Int?`, …) always has the primitive storage of that type when its values are of that type: `DataColumnImpl`
passes every storage, also shared or lazily computed storage, through `toColumnStorage(type)`, which copies object
storage of such values into a primitive array (including empty and all-`null` storage). Read values unboxed with
`ColumnStorage<Int?>.getInt(index)` & co. (or `DataRow.getInt(path)`), which fall back to casting the boxed value for
any other storage, like that of a column that was only `cast`. On storage of a known kind, the member `getUnboxed`
(e.g. `IntColumnStorage.getUnboxed(index): Int`) reads a value unboxed and throws for `null`, like they do. Fast paths
that skip `null` values themselves read the storage's internal `array` (with placeholders at `null` positions) instead:
checking for `null` twice per value made nullable `sum` 46 % slower, as the JIT doesn't merge the checks.
Lists passed to a column are copied once; existing `ColumnStorage` is shared as is (except for that copy into a
primitive array). When building a column from another column's rows, use
`ColumnStorage.slice` (no intermediate list, no boxing).
When collecting new values, build the storage directly with `ColumnStorageBuilder` (`buildColumnStorage`,
`mapToColumnStorage`), which keeps primitives unboxed, like `map` and `convert` do; `DataColumnImpl` and its subclasses
only accept `ColumnStorage`. To read the values collected so far (like `newValue()` in `add`, `update` and `convert`),
use the builder's live `asList()` view (from then on, it also keeps the values boxed, so the storage's arrays can still
be handed over without a copy); don't `build()` per row, which copies all values each time.
`ColumnStorageBuilder` deduplicates `String` values with `impl/io/StringDeduplicator` (up to 10,000 distinct strings per
column), as readers create a new `String` per value; CSV, which doesn't collect strings with the builder, uses it
directly. Document it on readers with `documentation.DeduplicatedStringsSnippet`.
A column can also be lazy: `DataColumnImpl`/`ValueColumnImpl` take `computeValues` and a `size` instead of values,
and compute the storage the first time it's needed (`groupBy` creates the columns of its groups like this, so an
aggregation only copies the columns it uses out of the grouped frame; whether a group has `null`s is computed up front,
as it decides the column's type). To check whether a type is a `DataFrame` type, use `isSubtypeOfDataFrame()` rather than
kotlin-reflect's `isSubtypeOf(typeOf<AnyFrame>())`, which allocates a lot and runs for every column that is created.
`groupBy` and `join` match rows by key codes (`impl/columns/keyCodes.kt`): each row gets an `Int` code for its keys,
equal codes for equal keys, numbered in the order the keys first occur, so neither boxes primitive keys nor builds a
list of the key values per row. Primitive keys are hashed by their bits (with a separate code for `null`) only when all
key columns being compared store the same class; otherwise the values are compared by `equals`, like before.
Primitive storage is a sealed `PrimitiveColumnStorage` (`compareAt` compares two values without boxing), and number
storage a sealed `NumberColumnStorage`. To compute over number values without boxing, write the operation once on top of
the inline loops in `impl/columns/primitiveLoops.kt` (`forEachDouble`, `forEachLong`, `forEachNonNullIndex`), which hold
the only `when` over the kinds of number storage, and put this fast path next to the regular implementation of its
operation (e.g. `math/mean.kt`, `api/Nulls.kt`). Use `DataColumn.numberStorageOrNull()` (or `primitiveStorageOrNull()`,
which includes `Char`/`Boolean` storage) to get the storage: it's only the storage of a column if its values are of the
column's type, which isn't checked outside debug mode.
An `Aggregator` gets fast paths via `columnFastPath` (one column, used by `aggregateSingleColumn`), `columnsFastPath`
(the flattened values of multiple columns, used by `FlatteningMultipleColumnsHandler`) and `indexOfResultFastPath`
(the index of the selected value in primitive storage, used by `minBy`/`maxBy`, and by `aggregateSingleColumn` of a
selecting aggregator like `min`/`max`). A fast path takes the same options as its regular path, like the
`QuantileEstimationMethod` of `median`/`percentile`. Fast paths must give **exactly** the result of the regular
path (same value, `-0.0`/`NaN` included, and same class), so they do the same arithmetic in the same order:
`ColumnFastPathTest` and `CumSumStorageTest` check that for every number type, and `PrimitiveStorageFastPathTest`
compares other operations on primitive storage with the same values in reference storage.
To select rows, pass `RowIndices` (e.g. from `rowIndicesWhere`, as `filter` and `dropNulls` do) instead of a
`List<Int>`: `ColumnStorage.slice` reads its `IntArray` directly instead of unboxing each index.
The I/O modules (`dataframe-csv`, `-json`, `-excel`, `-arrow`, `-jdbc`) use these internals via `friendPaths` into
`:core`, which also makes `:core`'s other `internal` declarations visible there, so watch for overload ambiguities.

Type aliases in `aliases.kt`: `AnyFrame`/`AnyRow`/`AnyCol` and the DSL lambda aliases `ColumnsSelector<T,C>`,
`ColumnSelector<T,C>`, `RowFilter<T>`, `RowExpression`, etc. The `columns/` package holds the lower-level
abstractions the DSL resolves against: `BaseColumn`, `ColumnReference`, `ColumnAccessor`, `ColumnSet`,
`ColumnsResolver`, `SingleColumn`, `ColumnPath`, `ColumnWithPath`.

## Operations API (`api/`) and the `api → impl` convention

~125 files in `api/`, **one file per operation**, lowercase-named after the operation (`filter.kt`, `select.kt`,
`groupBy.kt`, `convert.kt`, `move.kt`, `pivot.kt`, `join.kt`, `add.kt`, …). PascalCase files hold supporting API
types (`ColumnsSelectionDsl.kt`, `DataFrameGet.kt`, `DataRowApi.kt`, `ParserOptions.kt`, `Defaults.kt`).

A typical operation file exposes public extension functions on `DataFrame<T>` (plus overloads on `DataColumn`,
`GroupBy`, `ColumnsSelectionDsl`), grouped with `// region …` comments, and usually offers overloads for a
`ColumnsSelector` lambda, `vararg String`, and (deprecated) `KProperty`/`ColumnReference`.

**Delegation convention — follow it when adding/changing operations:** the `api/xxx.kt` function is a thin façade;
the real logic lives in `impl/api/xxxImpl.kt`. `impl/` mirrors the public packages (`impl/api/`, `impl/columns/`,
`impl/aggregation/`, `impl/schema/`, `impl/codeGen/`, `impl/io/`) and holds all concrete classes and helpers
(`DataFrameImpl`, `GroupByImpl`, `TypeUtils`, resolution decorators like `ColumnWithParent`). Keep new internal
logic in `impl/`, not in the public file.

Operations are annotated for the compiler / IntelliJ plugins (`@Refine`, `@Interpretable("…")`, `@AccessApiOverload`,
`@RequiredByIntellijPlugin`, from `annotations/`). Preserve these annotations when editing signatures.

An operation's overloads must agree on non-value columns (column groups, frame columns) — decide the policy once,
checking the nearest sibling operation (`parseImpl`, for instance, recurses into a selected column group) rather
than inventing a per-overload behaviour.

## Column(s) Selection DSL

The receiver of the selector lambdas (`ColumnsSelector`/`ColumnSelector`, defined in `aliases.kt`) is
**`ColumnsSelectionDsl<out T>`** (`api/ColumnsSelectionDsl.kt`) — used by
`select`/`move`/`convert`/`group`/`remove`/`update`/etc. — which inherits the smaller base
**`ColumnSelectionDsl<out T>`** (`api/ColumnSelectionDsl.kt`). Whether a selector resolves to a **single** column or
**multiple** is decided by the lambda's **return type** (`SingleColumn<C>` vs `ColumnsResolver<C>`), not by the
receiver. `ColumnsSelectionDsl` is a large **composite interface**: it inherits one per-feature DSL interface per operation
file (e.g. `all.kt` → `AllColumnsSelectionDsl`, `cols.kt` → `ColsColumnsSelectionDsl`). It carries a `@DslMarker`
to prevent accessor leakage across nested `select`s. Lambdas resolve to a `columns/ColumnsResolver<C>`
(`SingleColumn` or `ColumnSet`) against the frame via `impl/DataFrameReceiver.kt` (`getColumnsImpl`, driven by an
`UnresolvedColumnsPolicy`). When adding an operation usable inside a selector, add its DSL interface in the same
`api/` file and wire it into `ColumnsSelectionDsl`.

## Typesafe access: compiler plugin vs codegen

Extension properties on `ColumnsScope<Schema>` (returning `DataColumn<X>`) and `DataRow<Schema>` (returning `X`),
each with a `@JvmName`, are what make `df.someColumn` type-safe — and why `T` is a schema marker. There are two
ways they get produced, and picking the wrong one is a common mistake:

- **Kotlin compiler plugin — the recommended path.** It generates accessors on-the-fly at compile time (and in the
  IDE) with no `@DataSchema` declaration needed. It lives in the Kotlin repo
  (`github.com/JetBrains/kotlin/tree/master/plugins/kotlin-dataframe`), not here. The operation annotations in this
  module (`@Refine`, `@Interpretable("…")`, `@RequiredByIntellijPlugin`, `@AccessApiOverload`, from `annotations/`)
  exist specifically to drive it, and it consumes `dataframe-compiler-plugin-core` for its interpreters.
- **Runtime `ReplCodeGenerator` — Jupyter/REPL only.** `impl/codeGen/ReplCodeGenerator` emits accessor source as
  strings to be `eval`'d in the next notebook cell (used by the `jupyter/` helpers); it is not a path for ordinary
  compiled projects. The underlying engine `CodeGenerator` (`codeGen/CodeGenerator.kt`, `ExtensionsCodeGenerator.kt`,
  `SchemaProcessor.kt`, `Marker*.kt`, `NameNormalizer.kt`, `DefaultReadDfMethods.kt`; impl is in `impl/codeGen/`)

The runtime schema model (used for generation and schema comparison) is in `schema/` (`DataFrameSchema.kt`,
`ColumnSchema.kt`, `CompareResult.kt`).

**Checked-in accessors for `:core` itself:** `core/src/generated-dataschema-accessors/{main,test}/…` holds
pre-generated `<SchemaSimpleName>$Extensions.kt` for `:core`'s own internal `@DataSchema` types (e.g.
`ColumnDescription`, `ValueCount`). They are committed **only because `:core` cannot attach the compiler plugin to
itself** — the plugin depends on a subset of `:core`, so doing so would be circular. `core/generated-sources/…` is
the build-time KoDEx output. **Don't hand-edit any of these** — they are generated (the build registers the
accessors dir as a source root in `build.gradle.kts`). In `core/generated-sources/` (358 files) the
**implementation and public API match** `src/main/kotlin/…` (KoDEx only expands the KDoc and strips
`@ExcludeFromSources` doc-only fragments), so don't grep/browse it for implementation — it only bloats context;
work from `src/main/kotlin/…`. The one reason to open a generated file is to read a symbol's **fully-expanded
KDoc** (KoDEx resolves all `{@include …}`/`@set`/`@get` there).

## Other packages (one line each)

- `aggregation/` — DSLs/contracts for reductions (`Aggregatable`, `AggregateDsl`, `NamedValue`), used by
  `aggregate`/`groupBy`/`pivot`.
- `math/` — statistical primitives (`mean`, `median`, `std`, `sum`, `percentile`, `cumsum`, …).
- `dataTypes/` — rich cell value types for rendering (`IMG`, `IFRAME`).
- `jupyter/` — helper utilities (`JupyterConfiguration`, `CellRenderer`, `KotlinNotebookPluginUtils`, …); the
  actual Kotlin Notebook integration lives in `:dataframe-jupyter`.
- `io/` — read/write helpers and the **deprecated** in-core csv/tsv/html integrations (`csv.kt`, `tsv.kt`,
  `html.kt`, `guess.kt`, `Compression.kt`); prefer the dedicated `dataframe-csv`/`dataframe-json` modules.
- `documentation/` — see below. `exceptions/` — custom exceptions. `util/` — deprecation-message constants;
  the `// region` of a constant in `deprecationMessages.kt` decides its migration-guide table (`WARNING in
  1.0, ERROR in 1.1` → the "`WARNING` in 1.0 and `ERROR` in 1.1" table; `keep across releases` → the same
  table, marked "(will remain WARNING)").

## KoDEx documentation-only pattern (core specifics)

The general rule (reuse/`@include` fragments; see `KDOC_GUIDELINES.md` / `KODEX_KDOC_PREPROCESSING.md`) is in the
root `AGENTS.md`. Core-specific: `core` hosts the **shared cross-module KDoc-fragment library** in its
`documentation/` package (`SelectingColumns.kt`, `SelectingRows.kt`, `DocumentationUrls.kt`, `DslGrammar.kt`, …) —
`internal`/`private` interfaces and `typealias … = Nothing` declarations with no runtime behavior, `@include`d into
operation KDoc (also inline in operation files, e.g. `internal interface Select` in `api/select.kt`). Other KoDEx
modules keep their own local fragments (e.g. csv's `documentationCsv/`).

## Build specifics

- Applies `buildConfig`, `kodex`, `keywordsGenerator` convention plugins plus `korro`,
  `binary-compatibility-validator`, and `kotlinx.benchmark`. (For the `apiDump`/`apiCheck` flow, see root `AGENTS.md`.)
- Extra source sets beyond `main`/`test`: **`samples`** (`src/test/kotlin`, compiled with the expressions-converter
  compiler plugin; runs documentation samples via `samplesTest`/`korro` — see root `AGENTS.md`) and **`testJava16`**
  (`src/testJava16/`, compiled at JDK 16 for Java-Records tests).
- Run just this module: `./gradlew core:test` (add `-Pkotlin.dataframe.debug=true` to match CI). The debug checks
  are relevant for **every** module (jupyter/example integration tests, runtime `DataColumn`-vs-`KType` checks in
  jdbc, …), not just `core`.
