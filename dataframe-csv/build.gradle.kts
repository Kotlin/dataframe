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
        alias(serialization)
        alias(binary.compatibility.validator)
        alias(kotlinx.benchmark)
    }
}

group = "org.jetbrains.kotlinx"

dependencies {
    api(projects.core)

    // for reading/writing JSON <-> DataFrame/DataRow in CSV/TSV/Delim
    // can safely be excluded when working without JSON and only writing flat dataframes
    api(projects.dataframeJson)

    // for csv reading
    api(libs.deephavenCsv)
    // for csv writing
    api(libs.commonsCsv)
    implementation(libs.commonsIo)
    implementation(libs.sl4j)
    implementation(libs.kotlinLogging)
    implementation(libs.kotlin.reflect)

    testImplementation(libs.kotlinx.benchmark.runtime)
    testImplementation(libs.junit)
    testImplementation(libs.sl4jsimple)
    testImplementation(libs.kotestAssertions) {
        exclude("org.jetbrains.kotlin", "kotlin-stdlib-jdk8")
    }
    testImplementation(projects.commonTestUtils)
}

benchmark {
    targets {
        register("test")
    }
    configurations {
        register("oneBillionRowChallenge") {
            include("OneBillionRowChallengeBenchmark")
        }
        register("readStrings") {
            include("ReadStringsBenchmark")
        }
    }
}

kotlinPublications {
    publication {
        publicationName = "dataframeCsv"
        artifactId = project.name
        description = "Kotlin DataFrame: CSV/TSV support"
        packageName = artifactId
        // publishes the KoDEx-processed jars, see `dfbuild.kodex`
        composeOf { from(kodexAwareComponentToPublish()) }
    }
}

// uses the internal column storage of :core to create columns without intermediate lists
tasks.withType<KotlinCompile> {
    friendPaths.from(project(projects.core.path).projectDir)
}
