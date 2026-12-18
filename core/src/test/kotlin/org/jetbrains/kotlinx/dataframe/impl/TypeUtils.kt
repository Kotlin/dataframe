package org.jetbrains.kotlinx.dataframe.impl

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.AnyRow
import org.jetbrains.kotlinx.dataframe.DataColumn
import org.jetbrains.kotlinx.dataframe.DataFrame
import org.junit.Test
import kotlin.reflect.full.createType
import kotlin.reflect.full.isSubtypeOf
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

class TypeUtils {
    @Test
    fun `isSubtypeOfDataFrame is the same as the subtype check of kotlin-reflect`() {
        val typeParameter = FrameHolder::class.typeParameters.single().createType()
        val types = listOf(
            typeOf<AnyFrame>(),
            typeOf<AnyFrame?>(),
            typeOf<DataFrame<Int>>(),
            typeOf<DataFrame<String>?>(),
            typeOf<DataFrameImpl<*>>(),
            typeOf<DataFrameImpl<*>?>(),
            nothingType,
            nullableNothingType,
            typeOf<Int>(),
            typeOf<Int?>(),
            typeOf<String>(),
            typeOf<Any>(),
            typeOf<Any?>(),
            typeOf<List<AnyFrame>>(),
            typeOf<AnyRow>(),
            typeOf<DataColumn<AnyFrame>>(),
            typeParameter,
            typeParameter.withNullability(true),
        )
        for (type in types) {
            withClue(type) {
                type.isSubtypeOfDataFrame() shouldBe type.isSubtypeOf(typeOf<AnyFrame>())
                type.isSubtypeOfDataFrame(orNullable = true) shouldBe type.isSubtypeOf(typeOf<AnyFrame?>())
            }
        }
    }

    @Test
    fun `isPrimitiveArray test`() {
        // All primitive array types -> true
        typeOf<IntArray>().isPrimitiveArray shouldBe true
        typeOf<ByteArray>().isPrimitiveArray shouldBe true
        typeOf<ShortArray>().isPrimitiveArray shouldBe true
        typeOf<LongArray>().isPrimitiveArray shouldBe true
        typeOf<FloatArray>().isPrimitiveArray shouldBe true
        typeOf<DoubleArray>().isPrimitiveArray shouldBe true
        typeOf<BooleanArray>().isPrimitiveArray shouldBe true
        typeOf<CharArray>().isPrimitiveArray shouldBe true

        // Unsigned primitive arrays -> true
        @OptIn(ExperimentalUnsignedTypes::class)
        run {
            typeOf<UByteArray>().isPrimitiveArray shouldBe true
            typeOf<UShortArray>().isPrimitiveArray shouldBe true
            typeOf<UIntArray>().isPrimitiveArray shouldBe true
            typeOf<ULongArray>().isPrimitiveArray shouldBe true
        }

        // Nullable primitive arrays -> true
        typeOf<IntArray?>().isPrimitiveArray shouldBe true
        typeOf<ByteArray?>().isPrimitiveArray shouldBe true
        typeOf<DoubleArray?>().isPrimitiveArray shouldBe true
        typeOf<BooleanArray?>().isPrimitiveArray shouldBe true

        // Array<T> (has type arguments) -> false
        typeOf<Array<Int>>().isPrimitiveArray shouldBe false
        typeOf<Array<Int?>>().isPrimitiveArray shouldBe false
        typeOf<Array<String>>().isPrimitiveArray shouldBe false
        typeOf<Array<*>>().isPrimitiveArray shouldBe false
        typeOf<Array<Any>>().isPrimitiveArray shouldBe false

        // Non-array types -> false
        typeOf<Int>().isPrimitiveArray shouldBe false
        typeOf<String>().isPrimitiveArray shouldBe false
        typeOf<List<Int>>().isPrimitiveArray shouldBe false
        typeOf<Map<String, Int>>().isPrimitiveArray shouldBe false
        typeOf<Any>().isPrimitiveArray shouldBe false
        typeOf<Nothing?>().isPrimitiveArray shouldBe false
    }

    @Suppress("JavaDefaultMethodsNotOverriddenByDelegation", "REDUNDANT_PROJECTION")
    @Test
    fun `projectUpTo keeps nullability of type parameter in supertype`() {
        class NullableItemList<T>(items: List<T?>) : List<T?> by items

        typeOf<NullableItemList<Int>>().projectUpTo(List::class) shouldBe typeOf<List<Int?>>()
        commonType(listOf(typeOf<NullableItemList<Int>>(), typeOf<List<Int>>())) shouldBe typeOf<List<out Int?>>()
    }
}

/** Has a type parameter bounded by [AnyFrame], for its type. */
@Suppress("unused")
private class FrameHolder<T : AnyFrame>
