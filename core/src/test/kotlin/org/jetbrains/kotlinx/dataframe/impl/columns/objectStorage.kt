package org.jetbrains.kotlinx.dataframe.impl.columns

import com.danrusu.pods4k.immutableArrays.ImmutableArray

/**
 * These values in object storage that stays object storage for a column of a primitive type too (see
 * [ObjectColumnStorage.keptForPrimitiveTypes]), to compare the fast paths over primitive storage with the general path.
 */
internal fun <T> List<T>.toObjectStorageForPrimitiveTypes(): ColumnStorage<T> =
    ObjectColumnStorage(ImmutableArray(size) { this[it] }, hasNulls = any { it == null }, keptForPrimitiveTypes = true)
