package org.jetbrains.kotlinx.dataframe.io

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import org.junit.Test
import java.io.File

class OneBillionRowChallengeTest {

    @Test
    fun `the DataFrame solution of the one billion row challenge gives the expected result`() {
        val file = File.createTempFile("measurements", ".txt")
        try {
            OneBillionRowChallenge.createMeasurements(file, rows = 100_000)
            file.useLines { lines -> lines.first() } shouldBe "Porto;7.0"

            val result = OneBillionRowChallenge.calculateAverages(file)
            result shouldStartWith "{Abha="
            result shouldBe OneBillionRowChallenge.calculateAveragesWithoutDataFrame(file)
        } finally {
            file.delete()
        }
    }
}
