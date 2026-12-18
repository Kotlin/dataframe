package org.jetbrains.kotlinx.dataframe.impl.io

import org.jetbrains.kotlinx.dataframe.impl.columns.ColumnStorageBuilder

/**
 * Makes equal strings the same instance, the first one [deduplicate] got, as readers create a new [String]
 * for every value they read. Used by [ColumnStorageBuilder] for all [String] values, and by the CSV reader.
 *
 * A column whose strings repeat (like categories, names, or codes) then keeps one [String] per distinct value instead
 * of one per cell. This takes less memory, and makes hashing and comparing the values faster: a [String] caches its
 * hash code, and [String.equals] of the same instance returns right away.
 *
 * Stops when there are more than [MAX_DISTINCT_STRINGS_TO_DEDUPLICATE] distinct strings,
 * so a column of (nearly) unique values, like IDs, doesn't get a map with an entry for each value.
 * The strings deduplicated so far stay so.
 *
 * Not thread-safe: use one per column.
 */
internal class StringDeduplicator {

    /** The first instance of each distinct string; `null` once there are too many to deduplicate. */
    private var distinctStrings: HashMap<String, String>? = HashMap()

    /** Whether [deduplicate] still deduplicates. */
    val isDeduplicating: Boolean get() = distinctStrings != null

    /** The first instance of a string equal to [string] that this got, or [string] itself. */
    fun deduplicate(string: String): String {
        val distinctStrings = distinctStrings ?: return string
        val instance = distinctStrings.getOrPut(string) { string }
        if (distinctStrings.size > MAX_DISTINCT_STRINGS_TO_DEDUPLICATE) this.distinctStrings = null
        return instance
    }

    companion object {
        /**
         * The number of distinct strings above which [deduplicate] stops.
         * The more distinct strings, the slower looking them up in the map gets: reading 1M short strings from CSV
         * took about as long as without deduplicating with 10,000 distinct values, but 13 % longer with 16,384 and
         * 34 % longer with 50,000 (see `ReadStringsBenchmark` in `dataframe-csv`).
         */
        const val MAX_DISTINCT_STRINGS_TO_DEDUPLICATE = 10_000
    }
}
