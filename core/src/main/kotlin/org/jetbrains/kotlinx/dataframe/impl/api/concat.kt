package org.jetbrains.kotlinx.dataframe.impl.api

import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.DataRow
import org.jetbrains.kotlinx.dataframe.api.asColumnGroup
import org.jetbrains.kotlinx.dataframe.api.asDataColumn
import org.jetbrains.kotlinx.dataframe.api.cast
import org.jetbrains.kotlinx.dataframe.api.castUnchecked
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.isColumnGroup
import org.jetbrains.kotlinx.dataframe.columns.TypeSuggestion
import org.jetbrains.kotlinx.dataframe.hasNulls
import org.jetbrains.kotlinx.dataframe.impl.columns.BooleanColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.ByteColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.CharColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorageBuilder
import org.jetbrains.kotlinx.dataframe.impl.columns.DoubleColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.FloatColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.IntColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.LongColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.PrimitiveColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.ShortColumnStorage
import org.jetbrains.kotlinx.dataframe.impl.columns.ValueColumnImpl
import org.jetbrains.kotlinx.dataframe.impl.columns.createColumnGuessingType
import org.jetbrains.kotlinx.dataframe.impl.commonType
import org.jetbrains.kotlinx.dataframe.impl.getListType
import org.jetbrains.kotlinx.dataframe.impl.guessValueType
import org.jetbrains.kotlinx.dataframe.nrow
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability

internal fun <T> concatImpl(name: String, columns: List<DataColumn<T>>): DataColumn<T> =
    concatImpl(name, columns, columns.map { it.size() })

internal fun <T> concatImpl(name: String, columns: List<DataColumn<T>?>, columnSizes: List<Int>): DataColumn<T> {
    when (columns.size) {
        0 -> return DataColumn.empty(name).cast()
        1 -> return columns.single() ?: DataColumn.empty(name).cast()
    }

    if (columns.all { it == null || it.isColumnGroup() }) {
        val frames = columns.mapIndexed { index, col ->
            col?.asColumnGroup() ?: DataFrame.empty(columnSizes[index])
        }
        val merged = concatImpl(frames)
        return DataColumn.createColumnGroup(name, merged).asDataColumn().cast()
    } else {
        concatColumnsOfSameType(name, columns)?.let { return it }
        var nulls = false
        val types = mutableSetOf<KType>()
        var listOfNullable = false
        val defaultValue = columns.firstNotNullResult { it?.defaultValue() }
        var hasList = false
        val list = columns.flatMapIndexed { index, col ->
            if (col != null) {
                val type = col.type()
                if (type.classifier == List::class) {
                    val typeArgument = type.arguments[0].type
                    if (typeArgument != null) {
                        types.add(typeArgument)
                        if (!listOfNullable) listOfNullable = typeArgument.isMarkedNullable
                        hasList = true
                    }
                } else {
                    types.add(type)
                    if (!nulls) nulls = col.hasNulls
                }
                col.toList()
            } else {
                val nrow = columnSizes[index]
                if (!nulls && nrow > 0 && defaultValue == null) {
                    nulls = true
                } else if (defaultValue != null) {
                    types.add(
                        guessValueType(sequenceOf(defaultValue)),
                    )
                }
                List(nrow) { defaultValue }
            }
        }

        val guessType = types.size > 1
        val baseType = types.commonType()
        val tartypeOf = if (guessType || !hasList) {
            baseType.withNullability(nulls)
        } else {
            getListType(baseType.withNullability(listOfNullable))
        }
        return createColumnGuessingType(
            name = name,
            values = list,
            suggestedType = TypeSuggestion.create(tartypeOf, guessType),
            defaultValue = defaultValue,
        ).cast()
    }
}

/**
 * Concatenates [columns] straight into new storage, without a list of their values in between and without boxing
 * primitives, if they all have the same type that the general case uses as is:
 * the same column as the general case gives, which infers whether it's nullable from the values.
 */
private fun <T> concatColumnsOfSameType(name: String, columns: List<DataColumn<T>?>): DataColumn<T>? {
    val type = columns.first()?.type() ?: return null
    // the general case turns these into other kinds of columns, or the type of their elements
    if (type.classifier !is KClass<*> || type.classifier in listOf(List::class, DataFrame::class, DataRow::class)) {
        return null
    }
    if (columns.any { it == null || it.type() != type }) return null
    val builder = ColumnStorageBuilder<T>(columns.sumOf { it!!.size() })
    for (column in columns) {
        val storage = column!!.values()
        if (storage is PrimitiveColumnStorage<*>) {
            builder.addUnboxed(storage)
        } else {
            for (value in storage) builder.add(value)
        }
    }
    val values = builder.build()
    return ValueColumnImpl(
        values = values,
        name = name,
        type = type.withNullability(values.hasNulls()),
        defaultValue = columns.firstNotNullResult { it?.defaultValue() },
    )
}

/** Adds the values of [storage], without boxing them if they're of the class of the values added before. */
private fun ColumnStorageBuilder<*>.addUnboxed(storage: PrimitiveColumnStorage<*>) {
    when (storage) {
        is IntColumnStorage -> storage.array.let { values -> addEach(storage) { addInt(values[it]) } }
        is LongColumnStorage -> storage.array.let { values -> addEach(storage) { addLong(values[it]) } }
        is DoubleColumnStorage -> storage.array.let { values -> addEach(storage) { addDouble(values[it]) } }
        is FloatColumnStorage -> storage.array.let { values -> addEach(storage) { addFloat(values[it]) } }
        is ShortColumnStorage -> storage.array.let { values -> addEach(storage) { addShort(values[it]) } }
        is ByteColumnStorage -> storage.array.let { values -> addEach(storage) { addByte(values[it]) } }
        is CharColumnStorage -> storage.array.let { values -> addEach(storage) { addChar(values[it]) } }
        is BooleanColumnStorage -> storage.array.let { values -> addEach(storage) { addBoolean(values[it]) } }
    }
}

private inline fun ColumnStorageBuilder<*>.addEach(storage: PrimitiveColumnStorage<*>, add: (index: Int) -> Unit) {
    for (index in storage.indices) {
        if (storage.isNull(index)) {
            addNull()
        } else {
            add(index)
        }
    }
}

internal fun <T> concatImpl(dataFrames: List<DataFrame<T>>): DataFrame<T> {
    when (dataFrames.size) {
        0 -> return DataFrame.empty().castUnchecked()
        1 -> return dataFrames[0]
    }

    // collect column names preserving original order
    val columnNames = dataFrames
        .fold(emptyList<String>()) { acc, df -> acc + (df.columnNames() - acc) }

    val sizes = dataFrames.map { it.nrow }
    val columns = columnNames.map { name ->
        concatImpl(name, dataFrames.map { it.getColumnOrNull(name) }, sizes)
    }
    return if (columns.isEmpty()) {
        // make sure the number of rows translates correctly if there are no columns
        DataFrame.empty(nrow = sizes.sum())
    } else {
        dataFrameOf(columns)
    }.castUnchecked()
}

private inline fun <T, R : Any> Iterable<T>.firstNotNullResult(transform: (T) -> R?): R? {
    for (element in this) {
        val result = transform(element)
        if (result != null) return result
    }
    return null
}
