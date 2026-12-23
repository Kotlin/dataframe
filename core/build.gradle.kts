import dfbuild.kodex.kodexAwareComponentToPublish
import io.github.devcrocod.korro.KorroGenerateTask
import io.github.devcrocod.korro.KorroTask
import org.gradle.jvm.tasks.Jar
import org.gradle.kotlin.dsl.named
import org.intellij.lang.annotations.Language
import org.jetbrains.dokka.gradle.tasks.DokkaBaseTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    with(conventions.plugins.dfbuild) {
        alias(kotlinJvm11)
        alias(buildConfig)
        alias(kodex)
        alias(keywordsGenerator)
        alias(dokka)
    }
    with(libs.plugins) {
        alias(publisher)
        alias(serialization)
        alias(korro)
        alias(binary.compatibility.validator)
        alias(kotlinx.benchmark)
    }
}

group = "org.jetbrains.kotlinx"

kotlin.sourceSets {
    main {
        kotlin.srcDir("src/generated-dataschema-accessors/main/kotlin/")
    }
    test {
        kotlin.srcDir("src/generated-dataschema-accessors/test/kotlin/")
    }
}

sourceSets {
    // Gradle creates configurations and compilation task for each source set
    create("samples") {
        kotlin.srcDir("src/test/kotlin")
    }
}

// Separate source set for Java 16+ language-specific tests (e.g., Java Records)
val testJava16 = sourceSets.create("testJava16") {
    java.srcDir("src/testJava16/java")
    kotlin.srcDir("src/testJava16/kotlin")
    compileClasspath += sourceSets.main.get().output + configurations.testCompileClasspath.get()
    runtimeClasspath += output + compileClasspath + configurations.testRuntimeClasspath.get()
}

dependencies {
    val kotlinCompilerPluginClasspathSamples = configurations.getByName("kotlinCompilerPluginClasspathSamples")

    api(libs.kotlin.reflect)
    implementation(libs.kotlin.stdlib)
    kotlinCompilerPluginClasspathSamples(projects.plugins.expressionsConverter)

    api(libs.commonsCsv)
    constraints {
        api(libs.commonsCodec) {
            because("commons-codec < 1.23.0 is flagged by CVE scanners (Blake3 docs); transitive via commons-csv")
        }
    }

    implementation(libs.commonsIo)
    implementation(libs.fastDoubleParser)

    api(libs.kotlin.datetimeJvm)
    implementation(libs.kotlinpoet)
    implementation(libs.sl4j)
    implementation(libs.kotlinLogging)
    // immutable (primitive) arrays used as the storage of column values
    implementation(libs.pods4k.immutableArrays)

    testImplementation(libs.junit)
    testImplementation(libs.kotestAssertions) {
        exclude("org.jetbrains.kotlin", "kotlin-stdlib-jdk8")
    }
    testImplementation(projects.commonTestUtils)
    // kotest shouldBe forcefully escapes newlines when content is identical except additional newlines
    // which makes diff very hard to perceive. CodeGenerationTests.kt suffers from it a lot. using assertEquals there for working diff.
    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.benchmark.runtime)
    // for measuring the retained memory of columns, see ColumnStorageMemoryFootprint.kt
    testImplementation(libs.jol.core)
    testImplementation(libs.kotlin.scriptingJvm)
    testImplementation(libs.jsoup)
    testImplementation(libs.sl4jsimple)
    testImplementation(projects.dataframeJson)
    testImplementation(libs.serialization.core)
    testImplementation(libs.serialization.json)

    // for checking results
    testImplementation(libs.commonsStatisticsDescriptive)

    // for samples.api
    testImplementation(projects.dataframeCsv)
}

// Configure testJava16 dependencies to extend from test
configurations {
    getByName("testJava16Implementation") {
        extendsFrom(configurations.testImplementation.get())
    }
    getByName("testJava16RuntimeOnly") {
        extendsFrom(configurations.testRuntimeOnly.get())
    }
}

// Configure testJava16 sources to use Java 16+
tasks.named<JavaCompile>("compileTestJava16Java") {
    sourceCompatibility = JavaVersion.VERSION_16.toString()
    targetCompatibility = JavaVersion.VERSION_16.toString()
    options.release.set(16)
}

tasks.named<KotlinCompile>("compileTestJava16Kotlin") {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_16
        freeCompilerArgs.add("-Xjdk-release=16")
    }
}

benchmark {
    targets {
        register("test")
    }
    configurations {
        register("sort") {
            include("SortingBenchmark")
        }
        register("groupBy") {
            include("GroupByBenchmark")
        }
        register("columnStorage") {
            include("ColumnStorageBenchmark")
        }
        register("rowAccess") {
            include("RowAccessBenchmark")
        }
    }
}

// TODO(#898)
// All korro/samples related tasks should be removed
// after migration all test sample to :samples module

configurations.getByName("samplesImplementation") {
    extendsFrom(configurations.testImplementation.get())
}

tasks.named<JavaCompile>("compileSamplesJava") {
    sourceCompatibility = JavaVersion.VERSION_11.toString()
    targetCompatibility = JavaVersion.VERSION_11.toString()
    options.release.set(11)
}

val compileSamplesKotlin = tasks.named<KotlinCompile>("compileSamplesKotlin") {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
        freeCompilerArgs.add("-Xjdk-release=11")
    }
    tasks.named<KotlinCompile>("compileTestKotlin").get().let {
        friendPaths.from(it.friendPaths)
        libraries.from(it.libraries)
    }
    source(sourceSets["test"].kotlin)
    destinationDirectory = layout.buildDirectory.dir("classes/testWithOutputs/kotlin")
}

val clearTestResults = tasks.register<Delete>("clearTestResults") {
    delete(layout.buildDirectory.dir("dataframes"))
    delete(layout.buildDirectory.dir("korroOutputLines"))
}

val samplesTest = tasks.register<Test>("samplesTest") {
    group = "Verification"
    description = "Runs all samples that are used in the documentation, but modified to save their outputs to a file."

    dependsOn(compileSamplesKotlin)
    dependsOn(clearTestResults)
    outputs.upToDateWhen { false }

    environment("DATAFRAME_SAVE_OUTPUTS", "")

    filter {
        includeTestsMatching("org.jetbrains.kotlinx.dataframe.samples.api.*")
    }

    ignoreFailures = true

    testClassesDirs = fileTree("${layout.buildDirectory.get().asFile.path}/classes/testWithOutputs/kotlin")
    classpath =
        files("${layout.buildDirectory.get().asFile.path}/classes/testWithOutputs/kotlin") +
        configurations["samplesRuntimeClasspath"] +
        sourceSets["main"].runtimeClasspath
}

val clearSamplesOutputs = tasks.register("clearSamplesOutputs") {
    group = "documentation"

    doFirst {
        delete {
            val generatedSnippets = fileTree(file("../docs/StardustDocs/resources/snippets"))
                .exclude("**/manual/**", "**/kdocs/**")
            delete(generatedSnippets)
        }
    }
}

val copySamplesOutputs = tasks.register<JavaExec>("copySamplesOutputs") {
    group = "documentation"
    mainClass = "org.jetbrains.kotlinx.dataframe.explainer.SampleAggregatorKt"

    dependsOn(clearSamplesOutputs)
    dependsOn(samplesTest)
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.withType<KorroGenerateTask> {
    dependsOn(copySamplesOutputs)
    if (name == "korroGenerate") {
        mustRunAfter(":samples:korro")
    }
}

tasks.withType<KorroTask> {
    dependsOn(copySamplesOutputs)
}

korro {
    behavior {
        ignoreMissing = true
    }
    docs {
        from(
            fileTree(rootProject.file("docs/StardustDocs")) {
                include("topics/*.md")
                include("topics/concepts/*.md")
            },
        )
        baseDir = rootProject.file("docs/StardustDocs")
    }

    samples {
        from(
            fileTree(project.projectDir) {
                include("src/test/kotlin/org/jetbrains/kotlinx/dataframe/samples/*.kt")
                include("src/test/kotlin/org/jetbrains/kotlinx/dataframe/samples/api/*.kt")
            },
        )
        outputs.from(
            fileTree(project.layout.buildDirectory) {
                include("korroOutputLines/*")
            },
        )
    }

    groupSamples {

        beforeSample = "<tab title=\"NAME\">\n"
        afterSample = "\n</tab>"

        funSuffix("_properties") {
            replaceText("NAME", "Properties")
        }
        funSuffix("_strings") {
            replaceText("NAME", "Strings")
        }

        beforeGroup = "<tabs>\n"
        afterGroup = "</tabs>"
    }
}

// generateLibrariesJson makes sure a META-INF/kotlin-jupyter-libraries/libraries.json file is generated
// This file allows loading dataframe-jupyter when dataframe-core is present on its own in a Kotlin Notebook.
val generatedJupyterResourcesDir = layout.buildDirectory.dir("generated/jupyter")
val generateLibrariesJson = tasks.register("generateLibrariesJson") {
    val outDir = generatedJupyterResourcesDir.get().asFile.resolve("META-INF/kotlin-jupyter-libraries")
    val outFile = outDir.resolve("libraries.json")
    outputs.file(outFile)
    inputs.property("version", project.version)

    doLast {
        outDir.mkdirs()
        @Language("json")
        val content =
            """
            {
              "descriptors": [
                {
                  "init": [
                    "USE { dependencies(\"org.jetbrains.kotlinx:dataframe-jupyter:${project.version}\") }"
                  ]
                }
              ]
            }
            """.trimIndent()

        outFile.delete()
        outFile.writeText(content)
        logger.lifecycle("generated META-INF/kotlin-jupyter-libraries/libraries.json for :core")
    }
}

// If `includeCoreLibrariesJson` is set, modify the processResources task such that it includes
// a META-INF libraries.json file.
// This file allows loading dataframe-jupyter when dataframe-core is present on its own in a Kotlin Notebook.
// This is usually only done when publishing.
tasks.processResources {
    if (project.hasProperty("includeCoreLibrariesJson")) {
        dependsOn(generateLibrariesJson)
        from(generatedJupyterResourcesDir) {
            into("") // keep META-INF/... structure as generated
        }
        doLast {
            logger.lifecycle("$this includes generated META-INF/kotlin-jupyter-libraries/libraries.json")
        }
    }
}

tasks.withType<Jar> {
    mustRunAfter(tasks.generateKeywordsSrc)
}

tasks.processKDocsMain {
    dependsOn(tasks.generateKeywordsSrc, tasks.generateBuildConfigClasses)
}

tasks.runKtlintFormatOverMainSourceSet {
    dependsOn(tasks.generateKeywordsSrc)
}

tasks.runKtlintFormatOverTestSourceSet {
    dependsOn(tasks.generateKeywordsSrc)
}
tasks.named { it == "runKtlintFormatOverMainKodexSourceSet" }.configureEach {
    dependsOn(tasks.generateKeywordsSrc)
}

tasks.runKtlintCheckOverMainSourceSet {
    dependsOn(tasks.generateKeywordsSrc)
}

tasks.runKtlintCheckOverTestSourceSet {
    dependsOn(tasks.generateKeywordsSrc)
}

tasks.named { it == "runKtlintCheckOverMainKodexSourceSet" }.configureEach {
    dependsOn(tasks.generateKeywordsSrc)
}

tasks.withType<DokkaBaseTask>().configureEach {
    dependsOn(tasks.generateKeywordsSrc)
}

tasks.withType<KotlinCompile> {
    compilerOptions {
        optIn.addAll("kotlin.RequiresOptIn")
        freeCompilerArgs.addAll("-jvm-default=no-compatibility")
    }
}

tasks.test {
    maxHeapSize = "1g"
}

// Test task for Java 16+ language-specific tests
val testJava16Task = tasks.register<Test>("testJava16") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP

    testClassesDirs = testJava16.output.classesDirs
    classpath = testJava16.runtimeClasspath

    javaLauncher = javaToolchains.launcherFor {
        languageVersion = JavaLanguageVersion.of(17)
    }

    maxHeapSize = "2048m"
}

tasks.check {
    dependsOn(testJava16Task)
}

kotlinPublications {
    publication {
        publicationName = "core"
        artifactId = "dataframe-core"
        description = "Kotlin DataFrame: core API"
        packageName = artifactId
        // publishes the KoDEx-processed jars, see `dfbuild.kodex`
        composeOf { from(kodexAwareComponentToPublish()) }
    }
}

// Prints the retained memory of column storage, see ColumnStorageMemoryFootprint.kt
tasks.register<JavaExec>("columnStorageMemoryFootprint") {
    group = "benchmark"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "org.jetbrains.kotlinx.dataframe.ColumnStorageMemoryFootprintKt"
    // JOL needs this to read object layouts on JDK 17+
    jvmArgs(
        "-Djdk.attach.allowAttachSelf",
        "-Djol.magicFieldOffset=true",
        "-XX:+EnableDynamicAgentLoading",
        "-Xmx1500m",
    )
}
