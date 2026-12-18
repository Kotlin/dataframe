package org.jetbrains.kotlinx.dataframe.impl.columns

/**
 * A map from [Long] keys to [Int] codes that doesn't box them:
 * an open-addressing hash map with linear probing, used to number the keys of rows (see [keyCodes]).
 */
internal class LongIntHashMap {

    private var keys = LongArray(INITIAL_CAPACITY)

    /** The code of the key at the same position, plus one, so that 0 marks a free position. */
    private var codes = IntArray(INITIAL_CAPACITY)

    private var mask = INITIAL_CAPACITY - 1

    private var size = 0

    /** The code of [key], or [newCode] after adding [key] with it if it wasn't there. */
    fun getOrPut(key: Long, newCode: Int): Int {
        var position = hash(key) and mask
        while (true) {
            val code = codes[position]
            if (code == 0) {
                keys[position] = key
                codes[position] = newCode + 1
                if (++size * 2 > keys.size) grow()
                return newCode
            }
            if (keys[position] == key) return code - 1
            position = (position + 1) and mask
        }
    }

    private fun grow() {
        val oldKeys = keys
        val oldCodes = codes
        keys = LongArray(oldKeys.size * 2)
        codes = IntArray(oldKeys.size * 2)
        mask = keys.size - 1
        for (oldPosition in oldKeys.indices) {
            if (oldCodes[oldPosition] == 0) continue
            var position = hash(oldKeys[oldPosition]) and mask
            while (codes[position] != 0) position = (position + 1) and mask
            keys[position] = oldKeys[oldPosition]
            codes[position] = oldCodes[oldPosition]
        }
    }

    private companion object {
        const val INITIAL_CAPACITY = 16

        /** Spreads the bits of [key] (Fibonacci hashing), so keys that differ only in some bits don't collide. */
        fun hash(key: Long): Int {
            val mixed = key * -0x61c8864680b583ebL
            return (mixed xor (mixed ushr 32)).toInt()
        }
    }
}
