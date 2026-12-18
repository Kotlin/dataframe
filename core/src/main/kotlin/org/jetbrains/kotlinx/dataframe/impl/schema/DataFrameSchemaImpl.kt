package org.jetbrains.kotlinx.dataframe.impl.schema

import org.jetbrains.kotlinx.dataframe.impl.renderType
import org.jetbrains.kotlinx.dataframe.schema.ColumnSchema
import org.jetbrains.kotlinx.dataframe.schema.CompareResult
import org.jetbrains.kotlinx.dataframe.schema.CompareResult.IsDerived
import org.jetbrains.kotlinx.dataframe.schema.CompareResult.IsSuper
import org.jetbrains.kotlinx.dataframe.schema.CompareResult.Matches
import org.jetbrains.kotlinx.dataframe.schema.CompareResult.None
import org.jetbrains.kotlinx.dataframe.schema.ComparisonMode
import org.jetbrains.kotlinx.dataframe.schema.ComparisonMode.STRICT
import org.jetbrains.kotlinx.dataframe.schema.ComparisonMode.STRICT_FOR_NESTED_SCHEMAS
import org.jetbrains.kotlinx.dataframe.schema.DataFrameSchema
import org.jetbrains.kotlinx.dataframe.schema.DataFrameSchemaDoc
import org.jetbrains.kotlinx.dataframe.schema.plus

/**
 * [DataFrameSchema] implementation.
 *
 * @include [DataFrameSchemaDoc]
 */
public class DataFrameSchemaImpl(override val columns: Map<String, ColumnSchema>) : DataFrameSchema {

    override fun compare(other: DataFrameSchema, comparisonMode: ComparisonMode): CompareResult {
        require(other is DataFrameSchemaImpl)
        if (this === other) return Matches

        var result: CompareResult = Matches

        // check for each column in this schema if there is a column with the same name in the other schema
        // - if so, check those schemas for equality, taking comparisonMode into account
        // - if not, consider the other schema derived from this (or unrelated (None) if comparisonMode == STRICT)
        this.columns.forEach { (val thisColName = key, val thisSchema = value) ->
            val otherSchema = other.columns[thisColName]
            result += when {
                otherSchema != null -> {
                    // increase comparisonMode strictness when dealing with nested schemas of FrameColumns or ColumnGroups
                    val newComparisonMode =
                        if (comparisonMode == STRICT_FOR_NESTED_SCHEMAS && thisSchema !is ColumnSchema.Value) {
                            STRICT
                        } else {
                            comparisonMode
                        }

                    thisSchema.compare(other = otherSchema, comparisonMode = newComparisonMode)
                }

                else -> if (comparisonMode == STRICT) None else IsDerived
            }
            if (result == None) return None
        }
        // then check for each column in the other schema if there is a column with the same name in this schema
        // if not, consider the other schema as super to this (or unrelated (None) if comparisonMode == STRICT)
        other.columns.forEach { (val otherColName = key) ->
            if (this.columns[otherColName] != null) return@forEach
            result += if (comparisonMode == STRICT) None else IsSuper
            if (result == None) return None
        }
        return result
    }

    /**
     * Returns `true` if, and only if,
     * this schema has the same columns **in the same order** as the [other schema][other].
     * The types must also match exactly.
     *
     * Each column is compared by [ColumnSchema.equals], so nested schemas of
     * [column group schemas][ColumnSchema.Group] and [frame column schemas][ColumnSchema.Frame]
     * are compared by these same rules, recursively.
     *
     * Note that [equals] and [compare][DataFrameSchema.compare] behave differently:
     * [equals] requires schemas to match exactly, including column order,
     * while [compare][DataFrameSchema.compare] ignores column order and provides additional comparison options
     * (see [ComparisonMode]).
     *
     * Use [compare][DataFrameSchema.compare] when column order does not matter or
     * when you need additional [comparison options][ComparisonMode].
     *
     * @see [DataFrameSchema.compare]
     * @see [CompareResult.matches]
     */
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DataFrameSchema) return false
        if (columns.size != other.columns.size) return false

        val otherColumnsIterator = other.columns.entries.iterator()

        return columns.all { (val name = key, val schema = value) ->
            (val otherName = key, val otherSchema = value) = otherColumnsIterator.next()
            name == otherName && schema == otherSchema
        }
    }

    override fun toString(): String = render()

    override fun hashCode(): Int = columns.toList().hashCode()
}

internal fun DataFrameSchemaImpl.render(): String {
    val sb = StringBuilder()
    val indentSequence = "    "
    columns.render(0, sb, indentSequence)
    return sb.toString()
}

internal fun Map<String, ColumnSchema>.render(indent: Int, sb: StringBuilder, indentSequence: String): String {
    entries.forEachIndexed { i, (val name = key, val columnSchema = value) ->
        sb.append(indentSequence.repeat(indent))
        sb.append("$name:")
        when (columnSchema) {
            is ColumnSchema.Group -> if (columnSchema.schema.columns.isNotEmpty()) {
                sb.appendLine()
                columnSchema.schema.columns.render(indent + 1, sb, indentSequence)
            }

            is ColumnSchema.Frame -> {
                sb.append(" *")
                if (columnSchema.schema.columns.isNotEmpty()) {
                    sb.appendLine()
                    columnSchema.schema.columns.render(indent + 1, sb, indentSequence)
                }
            }

            is ColumnSchema.Value -> sb.append(" ${renderType(columnSchema.type)}")
        }
        // the newline goes between entries; the last entry of a map never ends with one
        if (i != size - 1) sb.appendLine()
    }
    return sb.toString()
}
