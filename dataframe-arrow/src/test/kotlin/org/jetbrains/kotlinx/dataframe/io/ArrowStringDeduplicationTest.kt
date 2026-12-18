package org.jetbrains.kotlinx.dataframe.io

import io.kotest.matchers.shouldBe
import org.apache.arrow.memory.RootAllocator
import org.apache.arrow.vector.VarCharVector
import org.apache.arrow.vector.VectorSchemaRoot
import org.apache.arrow.vector.ipc.ArrowStreamWriter
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.dataframe.api.toColumn
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.channels.Channels
import java.util.Collections
import java.util.IdentityHashMap

class ArrowStringDeduplicationTest {

    private val values = List(1000) { listOf("a", "bb", null, "ccc")[it % 4] }

    private fun distinctInstances(values: Iterable<Any?>): Int =
        Collections.newSetFromMap(IdentityHashMap<Any?, Boolean>()).apply { addAll(values) }.size

    @Test
    fun `equal strings are read as the same instance`() {
        val df = dataFrameOf(values.toColumn("s"))
        val ipc = DataFrame.readArrowIPC(df.saveArrowIPCToByteArray())["s"]
        val feather = DataFrame.readArrowFeather(df.saveArrowFeatherToByteArray())["s"]
        for (column in listOf(ipc, feather)) {
            column.toList() shouldBe values
            distinctInstances(column.toList()) shouldBe 4 // "a", "bb", null, "ccc"
        }
    }

    @Test
    fun `equal strings in different batches are read as the same instance`() {
        val bytes = ByteArrayOutputStream()
        RootAllocator().use { allocator ->
            VarCharVector("s", allocator).use { vector ->
                val root = VectorSchemaRoot.of(vector)
                ArrowStreamWriter(root, null, Channels.newChannel(bytes)).use { writer ->
                    writer.start()
                    repeat(2) {
                        vector.allocateNew()
                        values.forEachIndexed { index, value ->
                            if (value == null) vector.setNull(index) else vector.setSafe(index, value.toByteArray())
                        }
                        root.rowCount = values.size
                        writer.writeBatch()
                    }
                    writer.end()
                }
            }
        }

        val column = DataFrame.readArrowIPC(bytes.toByteArray())["s"]
        column.toList() shouldBe values + values
        distinctInstances(column.toList()) shouldBe 4
    }
}
