package org.jetbrains.kotlinx.dataframe.impl.codeGen

import org.jetbrains.kotlinx.dataframe.AnyFrame
import org.jetbrains.kotlinx.dataframe.AnyRow
import org.jetbrains.kotlinx.dataframe.api.GroupBy
import org.jetbrains.kotlinx.dataframe.codeGen.Code
import org.jetbrains.kotlinx.dataframe.codeGen.CodeWithTypeCastGenerator
import kotlin.reflect.KClass
import kotlin.reflect.KProperty

internal interface ReplCodeGenerator {

    @IgnorableReturnValue
    fun process(df: AnyFrame, property: KProperty<*>? = null): CodeWithTypeCastGenerator

    @IgnorableReturnValue
    fun process(row: AnyRow, property: KProperty<*>? = null): CodeWithTypeCastGenerator

    @IgnorableReturnValue
    fun process(groupBy: GroupBy<*, *>): CodeWithTypeCastGenerator

    @IgnorableReturnValue
    fun process(markerClass: KClass<*>): Code

    companion object {
        fun create(): ReplCodeGenerator = ReplCodeGeneratorImpl()
    }
}

@IgnorableReturnValue
internal inline fun <reified T> ReplCodeGenerator.process(): Code = process(T::class)
