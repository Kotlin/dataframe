# SQL

<web-summary>
Work with SQL databases in Kotlin using DataFrame and JDBC — read tables and queries with ease.
</web-summary>

<card-summary>
Connect to PostgreSQL, MySQL, SQLite, and other SQL databases using Kotlin DataFrame's JDBC support.
</card-summary>

<link-summary>
Load data from SQL databases into Kotlin DataFrame using JDBC and built-in reading functions.
</link-summary>

Kotlin DataFrame supports reading from SQL databases using JDBC.

**API reference**: [`readSqlTable`](https://kotlin.github.io/dataframe/api-docs/dataframe-jdbc/org.jetbrains.kotlinx.dataframe.io/read-sql-table.html), [`readSqlQuery`](https://kotlin.github.io/dataframe/api-docs/dataframe-jdbc/org.jetbrains.kotlinx.dataframe.io/read-sql-query.html), [`DbType`](https://kotlin.github.io/dataframe/api-docs/dataframe-jdbc/org.jetbrains.kotlinx.dataframe.io.db/-db-type/index.html), [dataframe-jdbc module](https://kotlin.github.io/dataframe/api-docs/dataframe-jdbc/index.html)

Requires the [`dataframe-jdbc` module](Modules.md#dataframe-jdbc),
which is included by default in the general [`dataframe` artifact](Modules.md#dataframe-general)
and in [`%use dataframe`](SetupKotlinNotebook.md#integrate-kotlin-dataframe) for Kotlin Notebook.
You’ll also need a JDBC driver for the specific database.

## Supported databases

Kotlin DataFrame provides out-of-the-box support for the most common SQL databases:

- [PostgreSQL](PostgreSQL.md)
- [MySQL](MySQL.md)
- [Microsoft SQL Server](Microsoft-SQL-Server.md)
- [SQLite](SQLite.md)
- [H2](H2.md)
- [MariaDB](MariaDB.md)
- [DuckDB](DuckDB.md)

You can also define a [Custom SQL Source](Custom-SQL-Source.md)
to work with any other JDBC-compatible database.

## Read

[`DataFrame`](DataFrame.md) can be loaded from a database in several ways: 
a user can read data from a SQL table by a given name ([`DataFrame.readSqlTable()`](readSqlDatabases.md)), 
as a result of a user-defined SQL query ([`DataFrame.readSqlQuery()`](readSqlDatabases.md)), 
or from a given `ResultSet` ([`DataFrame.readResultSet()`](readSqlDatabases.md)). 
It is also possible to load all data from non-system tables, each into a separate `DataFrame`
([`DataFrame.readAllSqlTables()`](readSqlDatabases.md)).

A `String` column whose values repeat, like categories or names, keeps a single instance of each distinct value:
equal strings are read as the same `String`, which takes less memory and makes grouping by them faster.
Strings are deduplicated like this until a column has more than 10,000 distinct values.

See [](readSqlDatabases.md) for more details.
