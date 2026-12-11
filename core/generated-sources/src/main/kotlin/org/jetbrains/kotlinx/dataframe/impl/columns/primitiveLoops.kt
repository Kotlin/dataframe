package org.jetbrains.kotlinx.dataframe.impl.columns

// Loops over the values of primitive storage without boxing them, for the fast paths of statistics and other
// operations. They are inline, so every call site gets a loop specialized to the kind of storage it reads,
// which the JIT can optimize, unlike a single loop calling the accessor of whichever storage it gets.
// The `when`s below are the only places that list the kinds of number storage:
// operations are written once, on top of these loops.
// The fast path of an operation lives next to its regular implementation (like `math/mean.kt` for `mean`),
// and gives exactly the same result: it does the same arithmetic in the same order,
// e.g. a sum of Floats is accumulated in a Float.

/** Calls [<code>action</code>][action] with the index of every value that is not `null`, in order. */
internal inline fun PrimitiveColumnStorage<*>.forEachNonNullIndex(action: (index: Int) -> Unit) {
    val nulls = nulls
    val size = size
    if (nulls == null) {
        for (i in 0..<size) action(i)
    } else {
        for (i in 0..<size) if (!nulls.isNullUnchecked(i)) action(i)
    }
}

/** Calls [<code>action</code>][action] with every value that is not `null`, converted to [<code>Double</code>][Double], and its index, in order. */
internal inline fun NumberColumnStorage<*>.forEachDouble(action: (index: Int, value: Double) -> Unit) {
    when (this) {
        is DoubleColumnStorage -> forEachNonNullIndex { action(it, getDouble(it)) }
        is FloatColumnStorage -> forEachNonNullIndex { action(it, getFloat(it).toDouble()) }
        is IntColumnStorage -> forEachNonNullIndex { action(it, getInt(it).toDouble()) }
        is LongColumnStorage -> forEachNonNullIndex { action(it, getLong(it).toDouble()) }
        is ShortColumnStorage -> forEachNonNullIndex { action(it, getShort(it).toDouble()) }
        is ByteColumnStorage -> forEachNonNullIndex { action(it, getByte(it).toDouble()) }
    }
}

/**
 * Calls [<code>action</code>][action] with every value of these storages that is not `null`, converted to [<code>Double</code>][Double], in order:
 * as if the values of the storages were flattened.
 */
internal inline fun List<NumberColumnStorage<*>>.forEachDouble(action: (value: Double) -> Unit) {
    for (storage in this) storage.forEachDouble { _, value -> action(value) }
}

/**
 * Calls [<code>action</code>][action] with every value that is not `null`, converted to [<code>Long</code>][Long], and its index, in order.
 * Only for integers: fails for [<code>isFloatingPoint</code>][isFloatingPoint] storage.
 */
internal inline fun NumberColumnStorage<*>.forEachLong(action: (index: Int, value: Long) -> Unit) {
    when (this) {
        is IntColumnStorage -> forEachNonNullIndex { action(it, getInt(it).toLong()) }
        is LongColumnStorage -> forEachNonNullIndex { action(it, getLong(it)) }
        is ShortColumnStorage -> forEachNonNullIndex { action(it, getShort(it).toLong()) }
        is ByteColumnStorage -> forEachNonNullIndex { action(it, getByte(it).toLong()) }
        is DoubleColumnStorage, is FloatColumnStorage -> error("${valueClass.simpleName} values are not integers")
    }
}

/** Whether the values are [<code>Double</code>][Double] or [<code>Float</code>][Float], which, unlike integers, can be `NaN`. */
internal val NumberColumnStorage<*>.isFloatingPoint: Boolean
    get() = this is DoubleColumnStorage || this is FloatColumnStorage
