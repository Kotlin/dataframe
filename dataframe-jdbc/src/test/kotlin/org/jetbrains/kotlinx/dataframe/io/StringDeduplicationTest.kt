package org.jetbrains.kotlinx.dataframe.io

import io.kotest.matchers.shouldBe
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.junit.Test
import java.sql.DriverManager
import java.util.Collections
import java.util.IdentityHashMap

class StringDeduplicationTest {

    private fun distinctInstances(values: Iterable<Any?>): Int =
        Collections.newSetFromMap(IdentityHashMap<Any?, Boolean>()).apply { addAll(values) }.size

    @Test
    fun `equal strings are read as the same instance`() {
        val values = List(1000) { listOf("a", "bb", null, "ccc")[it % 4] }
        // SQLite creates a new String for every value (H2 shares the instances of equal values itself)
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.createStatement().use { it.execute("CREATE TABLE strings (id INT, s VARCHAR(10))") }
            connection.prepareStatement("INSERT INTO strings VALUES (?, ?)").use { statement ->
                values.forEachIndexed { index, value ->
                    statement.setInt(1, index)
                    statement.setString(2, value)
                    statement.addBatch()
                }
                statement.executeBatch()
            }

            val column = DataFrame.readSqlQuery(connection, "SELECT s FROM strings ORDER BY id").columns().single()
            column.toList() shouldBe values
            distinctInstances(column.toList()) shouldBe 4 // "a", "bb", null, "ccc"
        }
    }
}
