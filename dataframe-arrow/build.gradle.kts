import dfbuild.kodex.kodexAwareComponentToPublish
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    with(conventions.plugins.dfbuild) {
        alias(kotlinJvm11)
        alias(kodex)
        alias(dokka)
    }
    with(libs.plugins) {
        alias(publisher)
        alias(binary.compatibility.validator)
    }
}

group = "org.jetbrains.kotlinx"

dependencies {
    api(projects.core)

    implementation(libs.arrow.vector)
    implementation(libs.arrow.format)
    implementation(libs.arrow.memory)
    implementation(libs.arrow.dataset)
    implementation(libs.commonsCompress)
    implementation(libs.kotlin.reflect)
    implementation(libs.kotlin.datetimeJvm)

    testImplementation(libs.junit)
    testImplementation(projects.dataframeJson)
    testImplementation(libs.kotestAssertions) {
        exclude("org.jetbrains.kotlin", "kotlin-stdlib-jdk8")
    }
    testImplementation(libs.arrow.c.data)
    testImplementation(libs.duckdb.jdbc)
    testImplementation(projects.commonTestUtils)
}

kotlinPublications {
    publication {
        publicationName = "dataframeArrow"
        artifactId = project.name
        description = "Kotlin DataFrame: Apache Arrow and Parquet support"
        packageName = artifactId
        // publishes the KoDEx-processed jars, see `dfbuild.kodex`
        composeOf { from(kodexAwareComponentToPublish()) }
    }
}

tasks.test {
    jvmArgs = listOf("--add-opens", "java.base/java.nio=ALL-UNNAMED")
}

// uses the internal column storage of :core to create columns without intermediate lists
tasks.withType<KotlinCompile> {
    friendPaths.from(project(projects.core.path).projectDir)
}
