package org.jetbrains.kotlinx.dataframe.math

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.api.cast
import org.jetbrains.kotlinx.dataframe.api.isNA
import org.jetbrains.kotlinx.dataframe.api.map
import org.jetbrains.kotlinx.dataframe.api.toList
import org.junit.Test
import kotlin.random.Random
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

/** [cumSumImpl] over column storage must give exactly the same columns as it did before, see [referenceCumSum]. */
class CumSumStorageTest {

    private val types = mapOf<KType, (Double) -> Number>(
        typeOf<Double>() to { it },
        typeOf<Float>() to { it.toFloat() },
        typeOf<Int>() to { it.toInt() },
        typeOf<Long>() to { it.toLong() },
        typeOf<Short>() to { it.toInt().toShort() },
        typeOf<Byte>() to { it.toInt().toByte() },
    )

    private val random = Random(42).let { random -> List(500) { random.nextDouble(-1e6, 1e6) } }

    private val cases: Map<String, List<Double?>> = mapOf(
        "sample" to listOf(3.5, -1.25, 0.0, -0.0, 2.0, 1e10, -7.0, 0.1, 0.2, 0.3),
        "with NaN" to listOf(1.0, Double.NaN, 2.0, Double.POSITIVE_INFINITY, 3.0),
        "starting with NaN" to listOf(Double.NaN, 1.0, 2.0),
        "with nulls" to listOf(1.0, null, 2.0, Double.NaN, 3.0, null, 4.0),
        "starting with null" to listOf(null, 1.0, 2.0),
        "only nulls" to listOf(null, null),
        "empty" to emptyList(),
        "overflowing" to listOf(2e9, 2e9, 3e18, 3e18, -1e19),
        "random" to random.mapIndexed { i, value -> if (i % 11 == 0) null else value },
    )

    @Suppress("UNCHECKED_CAST")
    @Test
    fun `cumSum gives the same columns as before`() {
        for ((baseType, convert) in types) {
            for ((case, doubles) in cases) {
                val values = doubles.map { it?.let(convert) }
                for (nullable in listOf(false, true)) {
                    if (!nullable && null in values) continue
                    val type = baseType.withNullability(nullable)
                    for (skipNA in listOf(true, false)) {
                        val column = DataColumn.createValueColumn("a", values, type) as DataColumn<Number?>
                        val expected = column.referenceCumSum(type, skipNA)
                        val actual = column.cumSumImpl(type, skipNA)
                        withClue("cumSum(skipNA=$skipNA) of $case of type $type: $values") {
                            actual.type() shouldBe expected.type()
                            // boxed `equals`: NaN equals NaN, -0.0 doesn't equal 0.0
                            (actual.toList() == expected.toList()) shouldBe true
                            actual.toList().map { it?.javaClass } shouldBe expected.toList().map { it?.javaClass }
                        }
                    }
                }
            }
        }
    }
}

/** The implementation of cumSum before the fast path, as reference. */
@Suppress("UNCHECKED_CAST")
private fun DataColumn<Number?>.referenceCumSum(type: KType, skipNA: Boolean): DataColumn<Number?> =
    when (type) {
        typeOf<Double>() -> cast<Double>().referenceCumSum(skipNA)
        typeOf<Double?>() -> cast<Double?>().referenceCumSum(skipNA)
        typeOf<Float>() -> cast<Float>().referenceCumSum(skipNA)
        typeOf<Float?>() -> cast<Float?>().referenceCumSum(skipNA)
        typeOf<Int>() -> cast<Int>().referenceCumSum()
        typeOf<Byte>() -> cast<Byte>().referenceCumSum()
        typeOf<Short>() -> cast<Short>().referenceCumSum()
        typeOf<Int?>() -> cast<Int?>().referenceCumSum(skipNA)
        typeOf<Byte?>() -> cast<Byte?>().referenceCumSum(skipNA)
        typeOf<Short?>() -> cast<Short?>().referenceCumSum(skipNA)
        typeOf<Long>() -> cast<Long>().referenceCumSum()
        typeOf<Long?>() -> cast<Long?>().referenceCumSum(skipNA)
        else -> error("unsupported")
    } as DataColumn<Number?>

@JvmName("reference_doubleCumsum")
private fun DataColumn<Double>.referenceCumSum(skipNA: Boolean): DataColumn<Double> {
    var sum = .0
    var fillNaN = false
    return map {
        when {
            it.isNaN() -> {
                if (!skipNA) fillNaN = true
                Double.NaN
            }

            fillNaN -> Double.NaN

            else -> {
                sum += it
                sum
            }
        }
    }
}

@JvmName("reference_cumsumDoubleNullable")
private fun DataColumn<Double?>.referenceCumSum(skipNA: Boolean): DataColumn<Double> {
    var sum = .0
    var fillNaN = false
    return map {
        when {
            it.isNA() -> {
                if (!skipNA) fillNaN = true
                Double.NaN
            }

            fillNaN -> Double.NaN

            else -> {
                sum += it
                sum
            }
        }
    }
}

@JvmName("reference_floatCumsum")
private fun DataColumn<Float>.referenceCumSum(skipNA: Boolean): DataColumn<Float> {
    var sum = .0f
    var fillNaN = false
    return map {
        when {
            it.isNaN() -> {
                if (!skipNA) fillNaN = true
                Float.NaN
            }

            fillNaN -> Float.NaN

            else -> {
                sum += it
                sum
            }
        }
    }
}

private fun DataColumn<Float?>.referenceCumSum(skipNA: Boolean): DataColumn<Float> {
    var sum = .0f
    var fillNaN = false
    return map {
        when {
            it.isNA() -> {
                if (!skipNA) fillNaN = true
                Float.NaN
            }

            fillNaN -> Float.NaN

            else -> {
                sum += it
                sum
            }
        }
    }
}

@JvmName("reference_intCumsum")
private fun DataColumn<Int>.referenceCumSum(): DataColumn<Int> {
    var sum = 0
    return map {
        sum += it
        sum
    }
}

@JvmName("reference_intCumsum")
private fun DataColumn<Int?>.referenceCumSum(skipNA: Boolean): DataColumn<Int?> {
    var sum = 0
    var fillNull = false
    return map {
        when {
            it == null -> {
                if (!skipNA) fillNull = true
                null
            }

            fillNull -> null

            else -> {
                sum += it
                sum
            }
        }
    }
}

@JvmName("reference_byteCumsum")
private fun DataColumn<Byte>.referenceCumSum(): DataColumn<Int> {
    var sum = 0
    return map {
        sum += it
        sum
    }
}

@JvmName("reference_cumsumByteNullable")
private fun DataColumn<Byte?>.referenceCumSum(skipNA: Boolean): DataColumn<Int?> {
    var sum = 0
    var fillNull = false
    return map {
        when {
            it == null -> {
                if (!skipNA) fillNull = true
                null
            }

            fillNull -> null

            else -> {
                sum += it
                sum
            }
        }
    }
}

@JvmName("reference_shortCumsum")
private fun DataColumn<Short>.referenceCumSum(): DataColumn<Int> {
    var sum = 0
    return map {
        sum += it
        sum
    }
}

@JvmName("reference_cumsumShortNullable")
private fun DataColumn<Short?>.referenceCumSum(skipNA: Boolean): DataColumn<Int?> {
    var sum = 0
    var fillNull = false
    return map {
        when {
            it == null -> {
                if (!skipNA) fillNull = true
                null
            }

            fillNull -> null

            else -> {
                sum += it
                sum
            }
        }
    }
}

@JvmName("reference_longCumsum")
private fun DataColumn<Long>.referenceCumSum(): DataColumn<Long> {
    var sum = 0L
    return map {
        sum += it
        sum
    }
}

@JvmName("reference_cumsumLongNullable")
private fun DataColumn<Long?>.referenceCumSum(skipNA: Boolean): DataColumn<Long?> {
    var sum = 0L
    var fillNull = false
    return map {
        when {
            it == null -> {
                if (!skipNA) fillNull = true
                null
            }

            fillNull -> null

            else -> {
                sum += it
                sum
            }
        }
    }
}
