# Validating the "Coming from Pandas" guide

Two pages are checked: the tour (`docs/StardustDocs/topics/guides/migratingFromPandas.md`) and the reference
(`docs/StardustDocs/topics/guides/pandasToKotlinDataFrameReference.md`). Everything is checked against the **same data**:
`samples/src/test/resources/sales.csv`, six rows.

| What | Kotlin DataFrame half | Pandas half |
|---|---|---|
| **Tour**: every task is shown twice (a Pandas tab and a Kotlin tab) | `guides/MigratingFromPandas.kt`: JUnit tests; Korro injects the code and the result tables into the page | `validate_pandas.py` runs **every ```` ```python ```` block of the page** and checks the numbers |
| **Reference**, Kotlin cells: does every cell of every table compile? | `guides/PandasReferenceCells.kt` is compiled; `guides/PandasReferenceGuardTest.kt` fails when a cell of the page is not a statement of that file | - |
| **Reference**, results: does a row do what it says, in both libraries? | `guides/PandasReferenceCasesTest.kt`: one test per case of `src/test/resources/pandas-reference-cases.json` | `validate_pandas.py` runs the same cases |
| **Reference**, claims about Kotlin DataFrame alone | `guides/PandasReferenceClaimsTest.kt`: one test per sentence | - |

A number is checked on both sides on purpose. If either library changes behaviour, one half goes red.
Rows where the two libraries give **different** results have `expectKotlin` and a `note` in the cases file; those
differences are described on the pages.

What nothing checks: the `Notes` column of the reference tables, its prose and its "Rules" section, the *Pandas* column
of its tables (only the cases of the JSON file are executed), and the left column of the table of names that do not
exist. Those are read by a person.

The Kotlin half is part of the normal `:samples:test`. The Pandas half is **not**: it needs Docker or Python with
pandas, which a Kotlin CI agent may not have, so it is a separate Gradle task, `:samples:runPandasValidation`, that
nothing else depends on. Where neither is available the task fails (it never skips silently). **No CI job runs either
half yet**: one would need Docker or Python, and pinned Pandas versions.

Shared files, all in `samples/src/test/resources/`: `sales.csv` (the table), `sales-pandas.parquet` (the same table,
**written by Pandas** because Kotlin DataFrame cannot write Parquet; regenerate it with
`pd.read_csv("sales.csv").to_parquet("sales-pandas.parquet", index=False)`) and `pandas-reference-cases.json`.

## For a human

**Run the Pandas side.** The last line says `every page block runs, every check and every case holds`; exit code 0
means everything holds. There are two ways: with Docker, which needs no Python on your machine, or with your own Python.

*With Docker.* The Docker engine has to be running; nothing else is installed.

```text
./gradlew :samples:runPandasValidation -PpandasDocker                          # the newest Pandas
./gradlew :samples:runPandasValidation -PpandasDocker -PpandasVersion=2.3.3    # this Pandas
```

The task starts a `python:3.12-slim` container that sees the repository read-only, installs the packages of
`requirements.txt` in it (with pandas pinned to `-PpandasVersion` when that is given), runs the script and removes the
container. The packages are downloaded on every run. `-PpandasImage=python:3.11-slim` takes another Python.
`-PpandasVersion` pins pandas only: the other packages come in their newest versions, which an old Pandas may not work
with; for such a version use your own Python. In Windows PowerShell call `.\gradlew.bat` and put a property that has a
dot in quotes: `'-PpandasVersion=2.3.3'`.

*With your own Python.* Keep the virtual environment outside the repository. Install the packages of `requirements.txt`
(pandas, openpyxl for Excel, pyarrow for Parquet). The script runs on whatever Python your Pandas supports: 3.7+ for
pandas 1.x, 3.9+ for 2.2 and later 2.x, 3.11+ for 3.x. It was checked this way on pandas 1.3.5, 2.3.3 and 3.1.1.

```text
python3 -m venv /tmp/pandas-venv
/tmp/pandas-venv/bin/pip install -r samples/pandas-validation/requirements.txt     # or add "pandas<3" to stay on 2.x
./gradlew :samples:runPandasValidation -PpandasPython=/tmp/pandas-venv/bin/python
```

Without `-PpandasPython` the task uses the `PANDAS_PYTHON` environment variable, then `python3` (`python` on Windows).
The script can also be run directly: `/tmp/pandas-venv/bin/python samples/pandas-validation/validate_pandas.py`.

Run it on every Pandas version you want the guide to be true for. Only one thing differs between versions today: the
text type of a column is `object` up to Pandas 2.x and `str` since 3.0. Pandas moves: pin the versions where you run this
task, otherwise a new Pandas release can turn it red with no change here.

**Run the Kotlin side:**

```text
./gradlew :samples:test --tests "*guides.MigratingFromPandas*" --tests "*PandasReference*" -Pkotlin.dataframe.debug=true
```

Expect 91 tests and 0 failures: 21 in `MigratingFromPandas`, 62 in `PandasReferenceCasesTest` (one per case), 7 in
`PandasReferenceClaimsTest` and 1 in `PandasReferenceGuardTest`. One test is skipped: `pandasReadCsv` is `@Ignore`d on
purpose, it is the line shown on the page (a path in the reader's own project); the real read is `pandasReadCsvResource`.
`:samples:test` declares the reference page as an input, so editing only that page re-runs `PandasReferenceGuardTest`.
Compile with warnings visible too: the files of this guide must give **no** deprecation warning (`w:` lines), and a green
build does not say so.

**Refresh the page after changing a sample.** This is the procedure of `docs/StardustDocs/AGENTS.md`, restricted to
this guide's tests so that the other pages are not rewritten:

```text
git status --porcelain > /tmp/before.txt
rm -rf docs/StardustDocs/resources/guides/migratingFromPandas
./gradlew :samples:clean :samples:test --tests "*guides.MigratingFromPandas*" --tests "*PandasReference*"
./gradlew :samples:korro
git status --porcelain | diff /tmp/before.txt -     # only your page and your iframes may change
```

Run `./gradlew :samples:updateShadowResources` only if you added or renamed a sample that saves a table. It rewrites
`docs/StardustDocs/topics/_shadow_resources.md` with unrelated lines from your local `resources/` folder: copy the file
aside, `git checkout --` it, and insert only the `<resource>` lines of your own iframes at the position the generator
gave them (this guide's go right before `quickstart.ipynb`). Read Korro's own output for `Cannot resolve FUN` lines
naming your samples: with `ignoreMissing` they do not fail the build.

**Add an example to the tour**

1. Add a `@Test` to `MigratingFromPandas.kt`. Put the shown code between `// SampleStart` and `// SampleEnd`,
   chain the assertion and `.saveDfHtmlSample()` after `// SampleEnd` (it runs, Korro does not inject it).
   One asserted statement per sample, with literal values.
2. Prefix the function with `pandas`: iframe files are found by file name only, a duplicate shows the wrong table.
3. In the page add `<!---FUN name-->` and `<!---END-->` inside the Kotlin `<tab>`; never type a `kotlin` block.
4. Write the Pandas block in the same section as a `python` block that **assigns its result to a variable**, and add a
   `check(...)` for it in `validate_pandas.py` with the same number the Kotlin test asserts.

**Add or change a row of the reference**

1. Write the Kotlin cell in the table, in a column headed `Kotlin DataFrame...` or `Write instead`. The columns the
   tables use (`a`, `b`, `s`, `y`, `r`, `p`, `rev`, `cost`, `v`, `revenue`, `d`, `l`) are the fields of `RefRow` in
   `PandasReferenceCells.kt`.
2. Copy the cell, verbatim, as one statement of `PandasReferenceCells.kt` (spacing does not matter; the whole statement
   has to match). A cell with `...` is a template and is skipped.
3. If the row's *result* is easy to get wrong, add a case to `pandas-reference-cases.json` (`id`, a `pandas` expression,
   `expect`) **and** the Kotlin counterpart in `PandasReferenceKotlinSide.kt`. If the libraries differ, add
   `expectKotlin` and a `note`, and describe the difference on the page. A `pandas` expression may use `pd`, `df`
   (the table), `managers`, `RES` (the resources folder, for the Parquet file) and `excel_roundtrip(frame)`; a missing
   value (`NaN`) is compared as `null`. Expressions that depend on randomness are checked by their size only.
   A claim about Kotlin DataFrame alone gets a test in `PandasReferenceClaimsTest.kt` instead.
4. Take every expected value from a real run of that side. Never copy one side's output into the other.
5. Run both sides. To see that a new guard really guards, break the expectation once, see red, put it back.

**When something fails**

| Symptom | Likely cause |
|---|---|
| `FAIL: page block N raised` | the Pandas code on the page no longer runs on this pandas version |
| `FAIL  <name> -> <value>` / `FAIL  case <id>` | the Pandas result changed; compare with the Kotlin assertion of the same name |
| `... should be empty but has 1 elements, first being: "df...."` in `PandasReferenceGuardTest` | a table cell is not, verbatim, a statement of `PandasReferenceCells.kt` |
| `caseHoldsInKotlinDataFrame[<id>]` red | Kotlin DataFrame now gives another result: fix the page text, not only the number |
| `<id>: there is no Kotlin counterpart for this case` | a case in the JSON file has no entry in `PandasReferenceKotlinSide.kt` |
| a Kotlin test fails after a library change | the page text is probably wrong now: fix the sentence, not only the number |
| the table on the page is empty | the iframe is missing from `_shadow_resources.md`, or its name clashes with another file |

## For an agent

Follow in order. Do not skip a step and do not report a step as passed without its output.

1. Read `AGENTS.md`, `samples/AGENTS.md`, `docs/StardustDocs/AGENTS.md`. Never run `git commit`, `git add`, `push`,
   `reset`, `rebase` unless the user names that action. Files that were dirty before you started are not yours.
2. Snapshot: `git status --porcelain > /tmp/before.txt`.
3. Pandas environment: if `docker info` answers, use Docker and install nothing. Otherwise create a venv **outside**
   the repository and install `requirements.txt` (see above). If neither Docker nor a Python new enough for the Pandas
   you test is available, say so and report the Pandas side as **not run** for that version; do not mark it as passing.
4. Run `./gradlew :samples:runPandasValidation -PpandasDocker -PpandasVersion=<version>`, or the same task with
   `-PpandasPython=<venv>/bin/python`, once for each pandas version you test and quote, for each, the last line of the
   script's output: it names the Pandas version that really ran. The task fails when Docker, Python or a package is
   missing; that is "not run", not "passed".
5. Run the Kotlin side. Quote `tests/skipped/failures` from `samples/build/test-results/test/TEST-*.xml` for the four
   classes, and count the `w:` lines that name the files of this guide: they must be 0.
6. Only if you changed samples or the tour page: follow "Refresh the page" above, including the `rm -rf` of the iframe
   folder and `:samples:clean`. Then `git status --porcelain | diff /tmp/before.txt -` and revert every change that is not
   your page, your sample or your iframes (`git checkout --` for tracked files).
7. After editing a Kotlin file here run `./gradlew :samples:ktlintTestSourceSetCheck`; do **not** run `ktlintFormat`
   on `MigratingFromPandas.kt`: it may rewrite code that the page shows (`samples/AGENTS.md` says the same).
8. Rules that hold for every edit:
   - Kotlin on the tour page comes only from `<!---FUN-->` blocks. Python blocks are hand-written and must assign results.
   - Use no deprecated API: read the `w:` lines of the compile, a green build does not show them.
   - Every Kotlin claim in prose needs a test with literal values; every Pandas claim needs a `check(...)` or a case.
   - A new test must be shown to fail once: break the expectation, see red, put it back.
   - Do not edit `*/generated-sources`, `docs/StardustDocs/resources/snippets/**`, or other topics.
   - Never invent a Kotlin DataFrame function name. If it is not in `pandasToKotlinDataFrameReference.md`, compile it in a
     scratch sample first, then delete the scratch file.
9. Report in the shape: what you ran, what it printed, what you changed, what you did **not** run.
