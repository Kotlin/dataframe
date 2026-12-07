import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.kotlin.dsl.withType

plugins {
    with(conventions.plugins.dfbuild) {
        alias(kotlinJvm11)
    }
    with(libs.plugins) {
        alias(shadow)
        alias(publisher)
    }
}

group = "org.jetbrains.kotlinx.dataframe"

val shadowCore = configurations.create("shadowCore") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    shadowCore(projects.core) {
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-reflect")
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-datetime-jvm")
        exclude(group = "commons-io", module = "commons-io")
        exclude(group = "commons-io", module = "commons-csv")
        exclude(group = "org.apache.commons", module = "commons-csv")
        exclude(group = "org.slf4j", module = "slf4j-api")
        exclude(group = "io.github.oshai", module = "kotlin-logging")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-serialization-core-jvm")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-serialization-json-jvm")
        exclude(group = "commons-codec", module = "commons-codec")
        exclude(group = "com.squareup", module = "kotlinpoet")
        exclude(group = "ch.randelshofer", module = "fastdoubleparser")
        exclude(group = "org.jetbrains", module = "annotations")
    }

    // we assume Kotlin plugin has reflect dependency - we're not bringing our own version
    testImplementation(libs.kotlin.reflect)
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(files(tasks.named<ShadowJar>("shadowJar")))
}

tasks.test {
    dependsOn(tasks.named<ShadowJar>("shadowJar"))
    useJUnitPlatform()
}

tasks.withType<ShadowJar> {
    configurations = listOf(shadowCore)
    dependencies {
        exclude(dependency("org.jetbrains.kotlin:kotlin-reflect:.*"))
        exclude(dependency("org.jetbrains.kotlin:kotlin-stdlib:.*"))
        exclude(dependency("org.jetbrains.kotlinx:kotlinx-datetime-jvm:.*"))
        exclude(dependency("commons-io:commons-io:.*"))
        exclude(dependency("commons-io:commons-csv:.*"))
        exclude(dependency("org.apache.commons:commons-csv:.*"))
        exclude(dependency("org.slf4j:slf4j-api:.*"))
        exclude(dependency("io.github.oshai:kotlin-logging:.*"))
        exclude(dependency("org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:.*"))
        exclude(dependency("org.jetbrains.kotlinx:kotlinx-serialization-json-jvm:.*"))
        exclude(dependency("commons-codec:commons-codec:.*"))
        exclude(dependency("com.squareup:kotlinpoet:.*"))
        exclude(dependency("ch.randelshofer:fastdoubleparser:.*"))
        exclude(dependency("org.jetbrains:annotations:.*"))
    }
    exclude("org/jetbrains/kotlinx/dataframe/jupyter/**")
    exclude("org/jetbrains/kotlinx/dataframe/io/**")
    exclude("org/jetbrains/kotlinx/dataframe/documentation/**")
    exclude("org/jetbrains/kotlinx/dataframe/impl/io/**")
    exclude("org/jetbrains/kotlinx/dataframe/api/MaxKt*.class")
    exclude("org/jetbrains/kotlinx/dataframe/api/MinKt*.class")
    exclude("org/jetbrains/kotlinx/dataframe/api/PercentileKt*.class")
    exclude("org/jetbrains/kotlinx/dataframe/api/MedianKt*.class")
    exclude("org/jetbrains/kotlinx/dataframe/api/SumKt*.class")
    exclude("org/jetbrains/kotlinx/dataframe/api/MeanKt*.class")
    exclude("org/jetbrains/kotlinx/dataframe/api/StdKt*.class")
    exclude("org/jetbrains/kotlinx/dataframe/api/DataColumnArithmeticsKt*.class")
    exclude("org/jetbrains/kotlinx/dataframe/impl/api/DescribeKt*.class")
    exclude("org/jetbrains/kotlinx/dataframe/impl/api/Parsers*.class")
    exclude($$"org/jetbrains/kotlinx/dataframe/impl/api/ConvertKt$createConverter*.class")

    exclude("io/github/oshai/kotlinlogging/**")
    exclude("apache/**")
    exclude("**.html")
    exclude("**.js")
    exclude("**.css")
    exclude("META-INF/kotlin-jupyter-libraries/**")
}

kotlinPublications {
    publication {
        publicationName = "shadowed"
        artifactId = "dataframe-compiler-plugin-core"
        description = "Kotlin DataFrame: minimized core API to be used only by the compiler plugin"
        packageName = artifactId
        composeOf {
            artifact(tasks.named<ShadowJar>("shadowJar")) {
                classifier = null
            }
            artifact(tasks.named("sourcesJar"))
            artifact(tasks.named("javadocJar"))
        }
    }
}
