package org.jetbrains.kotlinx.dataframe.impl.columns

import org.jetbrains.kotlinx.dataframe.AnyCol

/**
 * The keys of the rows of one or more sides (like the two [DataFrame][org.jetbrains.kotlinx.dataframe.DataFrame]s of
 * a join), numbered `0, 1, 2, …` in the order they first occur, the rows of the first side first.
 *
 * @property codes the code of the key of each row, per side.
 * @property count the number of distinct keys.
 */
internal class KeyCodes(val codes: List<IntArray>, val count: Int)

/**
 * Numbers the keys of the rows of each side (see [KeyCodes]): the key of a row is its values in the [keyColumns] of its
 * side, and two rows (of the same side or not) get the same code if their values are equal column by column,
 * by [equals], like the keys of a [HashMap].
 * That's what a map from the [List] of the values of a row would give, but without creating the lists, and without
 * boxing the values of primitive columns: those are compared by their bits ([Double.toBits] gives all `NaN`s the same
 * bits and `-0.0` other bits than `0.0`, like boxed [Double.equals] compares them).
 *
 * @param keyColumns the key columns per side; each side has the same number of them, and the key columns of a side
 *   have the same size.
 * @param rowCounts the number of rows per side, needed when there are no key columns: then all rows have one key.
 */
internal fun keyCodes(keyColumns: List<List<AnyCol>>, rowCounts: List<Int>): KeyCodes {
    val keyCount = keyColumns.first().size
    if (keyCount == 0) {
        return KeyCodes(rowCounts.map { IntArray(it) }, if (rowCounts.any { it > 0 }) 1 else 0)
    }
    val first = columnCodes(keyColumns.map { it[0] })
    val codes = first.codes
    var count = first.count
    for (keyIndex in 1..<keyCount) {
        val next = columnCodes(keyColumns.map { it[keyIndex] }).codes
        // a code for each distinct pair of the codes so far and the codes of the next column
        val pairs = LongIntHashMap()
        count = 0
        for (side in codes.indices) {
            val sideCodes = codes[side]
            val nextCodes = next[side]
            for (row in sideCodes.indices) {
                val pair = (sideCodes[row].toLong() shl 32) or nextCodes[row].toLong()
                val code = pairs.getOrPut(pair, count)
                if (code == count) count++
                sideCodes[row] = code
            }
        }
    }
    return KeyCodes(codes, count)
}

/** Numbers the values of one key column per side, like [keyCodes]. */
private fun columnCodes(columns: List<AnyCol>): KeyCodes {
    val storages = columns.map { it.primitiveStorageOrNull() }
    val storageClass = storages.first()?.let { it::class }
    return if (storageClass != null && storages.all { it != null && it::class == storageClass }) {
        primitiveCodes(storages.map { it!! })
    } else {
        objectCodes(columns)
    }
}

private fun objectCodes(columns: List<AnyCol>): KeyCodes {
    val codeOfValue = HashMap<Any?, Int>()
    val codes = columns.map { column ->
        IntArray(column.size()) { row -> codeOfValue.getOrPut(column[row]) { codeOfValue.size } }
    }
    return KeyCodes(codes, codeOfValue.size)
}

/** Numbers the values of primitive storages of the same class by their bits, with `null` as a value of its own. */
private fun primitiveCodes(storages: List<PrimitiveColumnStorage<*>>): KeyCodes {
    val codeOfBits = LongIntHashMap()
    var count = 0
    var nullCode = -1
    val codes = storages.map { storage ->
        val codes = IntArray(storage.size)
        storage.forEachBits { row, bits ->
            codes[row] = if (storage.isNull(row)) {
                if (nullCode < 0) nullCode = count++
                nullCode
            } else {
                codeOfBits.getOrPut(bits, count).also { if (it == count) count++ }
            }
        }
        codes
    }
    return KeyCodes(codes, count)
}

/**
 * Calls [action] with the bits of each value (also at `null` positions), such that two values of this storage have
 * the same bits if and only if they are equal when boxed.
 */
private inline fun PrimitiveColumnStorage<*>.forEachBits(action: (row: Int, bits: Long) -> Unit) {
    when (this) {
        is IntColumnStorage -> array.let { values -> for (row in indices) action(row, values[row].toLong()) }
        is LongColumnStorage -> array.let { values -> for (row in indices) action(row, values[row]) }
        is DoubleColumnStorage -> array.let { values -> for (row in indices) action(row, values[row].toBits()) }
        is FloatColumnStorage -> array.let { values -> for (row in indices) action(row, values[row].toBits().toLong()) }
        is ShortColumnStorage -> array.let { values -> for (row in indices) action(row, values[row].toLong()) }
        is ByteColumnStorage -> array.let { values -> for (row in indices) action(row, values[row].toLong()) }
        is CharColumnStorage -> array.let { values -> for (row in indices) action(row, values[row].code.toLong()) }
        is BooleanColumnStorage -> array.let { values -> for (row in indices) action(row, if (values[row]) 1L else 0L) }
    }
}
