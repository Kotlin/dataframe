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
    api(libs.poi)
    constraints {
        api(libs.log4j.api) {
            because("log4j-api < 2.25.5 is flagged by CVE scanners (MapMessage JSON); transitive via poi")
        }
    }

    // for writing DataFrame/DataRow -> JSON in Excel cells
    // can safely be excluded when writing only flat dataframes
    api(projects.dataframeJson)

    implementation(libs.poi.ooxml)

    implementation(libs.kotlin.datetimeJvm)

    testImplementation(libs.junit)
    testImplementation(projects.dataframeJson)
    testImplementation(libs.kotestAssertions) {
        exclude("org.jetbrains.kotlin", "kotlin-stdlib-jdk8")
    }
    testImplementation(projects.commonTestUtils)
}

kotlinPublications {
    publication {
        publicationName = "dataframeExcel"
        artifactId = project.name
        description = "Kotlin DataFrame: Excel (XLS/XLSX) support"
        packageName = artifactId
        // publishes the KoDEx-processed jars, see `dfbuild.kodex`
        composeOf { from(kodexAwareComponentToPublish()) }
    }
}

/*
tasks.processKDocsMain {
    dependsOn(project(projects.core.path).tasks.assemble)
}
*/

// uses the internal column storage of :core to create columns without intermediate lists
tasks.withType<KotlinCompile> {
    friendPaths.from(project(projects.core.path).projectDir)
}
