package org.jetbrains.kotlinx.dataframe.impl.columns

import java.util.BitSet

/**
 * The positions of the `null` values in primitive [<code>ColumnStorage</code>][ColumnStorage] of a nullable type, like `Int?`,
 * as an immutable bitmap: one bit per value, so 1/32 of the size of an `Int` array.
 *
 * A mask always contains at least one `null`: storage without `null` values has no mask at all,
 * which is why [<code>Builder.build</code>][Builder.build] and [<code>of</code>][of] return `null` when no index is `null`.
 *
 * @property size the number of values the mask covers, so the size of the storage it belongs to.
 * @property nullCount the number of `null` values, at least 1.
 */
public class NullMask private constructor(
    /** Bit `i % 64` of word `i / 64` is set if the value at `i` is `null`; never modified after construction. */
    private val words: LongArray,
    public val size: Int,
    public val nullCount: Int,
) {

    /** Whether the value at [<code>index</code>][index] is `null`. */
    public operator fun get(index: Int): Boolean {
        if (index !in 0..<size) throw IndexOutOfBoundsException("Index $index out of bounds for length $size")
        return isNullUnchecked(index)
    }

    /** Whether the value at [<code>index</code>][index] is `null`, without checking the bounds: for loops over `0..<size`. */
    internal fun isNullUnchecked(index: Int): Boolean =
        // `shl` only uses the lowest 6 bits of `index`
        words[index ushr 6] and (1L shl index) != 0L

    /** The index of the first `null` value. */
    public fun firstNull(): Int {
        for ((i, word) in words.withIndex()) {
            if (word != 0L) return i * 64 + word.countTrailingZeroBits()
        }
        error("A null mask has at least one null")
    }

    /** The mask of the values at [<code>indices</code>][indices]; `null` if none of them is `null`. */
    public fun slice(indices: IntArray): NullMask? = copy(indices.size) { this[indices[it]] }

    /** The mask of the values in [<code>range</code>][range]; `null` if none of them is `null`. */
    public fun slice(range: IntRange): NullMask? {
        if (!range.isEmpty() && (range.first < 0 || range.last >= size)) {
            throw IndexOutOfBoundsException("Range $range out of bounds for length $size")
        }
        return copy(range.length) { isNullUnchecked(range.first + it) }
    }

    private inline fun copy(size: Int, isNull: (index: Int) -> Boolean): NullMask? {
        val builder = Builder(size)
        for (i in 0..<size) if (isNull(i)) builder.setNull(i)
        return builder.build(size)
    }

    /** Collects the indices of `null` values, in any order. Indices can be marked again after [<code>build</code>][build]. */
    public class Builder(expectedSize: Int = 0) {
        private var words = LongArray(wordsFor(expectedSize))
        private var nullCount = 0

        /** Marks the value at [<code>index</code>][index] as `null`. */
        public fun setNull(index: Int) {
            val word = index ushr 6
            if (word >= words.size) words = words.copyOf(maxOf(word + 1, words.size * 2))
            val bit = 1L shl index
            if (words[word] and bit == 0L) {
                words[word] = words[word] or bit
                nullCount++
            }
        }

        /** The mask for the first [<code>size</code>][size] values, or `null` if none of them is `null`. */
        public fun build(size: Int): NullMask? = of(words, size)
    }

    public companion object {
        /** The mask of the first [<code>size</code>][size] values, with the `null` values marked in [<code>nulls</code>][nulls]; `null` if there are none. */
        public fun of(nulls: BitSet?, size: Int): NullMask? =
            if (nulls == null || nulls.isEmpty) null else of(nulls.toLongArray(), size)

        /** Copies the first [<code>size</code>][size] bits of [<code>words</code>][words]; the array is not shared, so [<code>words</code>][words] can still be modified. */
        private fun of(words: LongArray, size: Int): NullMask? {
            val copy = words.copyOf(wordsFor(size))
            // clear the bits past `size` in the last word
            if (size % 64 != 0) copy[copy.lastIndex] = copy.last() and ((1L shl size) - 1)
            var nullCount = 0
            for (word in copy) nullCount += word.countOneBits()
            return if (nullCount == 0) null else NullMask(copy, size, nullCount)
        }

        private fun wordsFor(size: Int): Int = (size + 63) ushr 6
    }
}
