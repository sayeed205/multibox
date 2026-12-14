import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.testing.jacoco.plugins.JacocoPluginExtension
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.multiplatform.library) apply false
    alias(libs.plugins.androidx.room) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    jacoco
}

val jacocoToolVersion = "0.8.13"
val enableAndroidTestCoverageProp = providers.gradleProperty("multibox.enableAndroidTestCoverage")
    .getOrElse("false")
    .toBoolean()

jacoco {
    toolVersion = jacocoToolVersion
}

subprojects {
    val projectKotlinVersion = rootProject.libs.versions.kotlin.get()
    configurations.configureEach {
        // Keep transitive runtime kotlin-stdlib aligned with the compiler version so annotation processors (e.g. Hilt) never see unsupported future metadata.
        resolutionStrategy.eachDependency {
            if (requested.group == "org.jetbrains.kotlin" && requested.name.startsWith("kotlin-stdlib")) {
                useVersion(projectKotlinVersion)
            }
        }
    }

    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        apply(plugin = "jacoco")
        extensions.configure<JacocoPluginExtension> {
            toolVersion = jacocoToolVersion
        }
        tasks.withType<JacocoReport>().configureEach {
            dependsOn(tasks.named("test"))
            reports {
                xml.required.set(true)
                html.required.set(true)
                csv.required.set(true)
            }
        }
    }

    pluginManager.withPlugin("com.android.application") {
        extensions.configure<ApplicationExtension> {
            testCoverage {
                jacocoVersion = jacocoToolVersion
            }
            buildTypes {
                getByName("debug") {
                    enableUnitTestCoverage = true
                    enableAndroidTestCoverage = enableAndroidTestCoverageProp
                }
            }
        }
    }

    pluginManager.withPlugin("com.android.library") {
        extensions.configure<LibraryExtension> {
            testCoverage {
                jacocoVersion = jacocoToolVersion
            }
            buildTypes {
                getByName("debug") {
                    enableUnitTestCoverage = true
                    enableAndroidTestCoverage = enableAndroidTestCoverageProp
                }
            }
        }
    }
}

val coverageExclusions = listOf(
    "**/R.class",
    "**/R$*.class",
    "**/BuildConfig.*",
    "**/Manifest*.*",
    "**/*Test*.*",
    "android/**/*.*",
    "androidx/**/*.*",
    // Hilt / Dagger / KSP generated
    "**/*_Factory*",
    "**/*_MembersInjector*",
    "**/*_HiltModules*",
    "**/Hilt_*",
    "**/Dagger*",
    "**/*_Provide*Factory*",
    "hilt_aggregated_deps/**",
    // Room generated
    "**/*_Impl*",
    // Compose compiler generated classes
    "**/ComposableSingletons*"
)

val coveredAndroidModules = listOf(":app", ":core:dsp-android")
val coveredJvmModules = emptyList<String>()
val coveredKmpModules = listOf(":core:model", ":core:database", ":core:dsp", ":core:telegram", ":core:lyrics", ":core:clients", ":core:preferences", ":core:video", ":core:reading", ":core:music", ":core:applemusic", ":core:sync", ":core:backup", ":core:playback", ":shared")

tasks.register("testAllUnitTests") {
    group = "verification"
    description = "Runs JVM unit tests across all application and core library modules."
    dependsOn(
        coveredJvmModules.map { "$it:test" } +
            coveredKmpModules.map { "$it:jvmTest" } +
            coveredAndroidModules.map { "$it:testDebugUnitTest" }
    )
}

tasks.register<JacocoReport>("jacocoAggregatedReport") {
    group = "verification"
    description = "Runs all module unit tests and builds a unified JaCoCo XML/HTML/CSV coverage report."
    dependsOn("testAllUnitTests")

    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(true)
        xml.outputLocation.set(layout.buildDirectory.file("reports/jacoco/aggregated/jacocoAggregatedReport.xml"))
        html.outputLocation.set(layout.buildDirectory.dir("reports/jacoco/aggregated/html"))
        csv.outputLocation.set(layout.buildDirectory.file("reports/jacoco/aggregated/jacocoAggregatedReport.csv"))
    }

    val allProjects = (coveredJvmModules + coveredKmpModules + coveredAndroidModules).map { project(it) }

    sourceDirectories.setFrom(
        allProjects.map { sub ->
            sub.files("src/main/java", "src/main/kotlin", "src/commonMain/kotlin")
        }
    )

    val classTrees = coveredJvmModules.map { path ->
        val sub = project(path)
        sub.fileTree(sub.layout.buildDirectory.dir("classes/kotlin/main")) {
            exclude(coverageExclusions)
        }
    } + coveredKmpModules.map { path ->
        val sub = project(path)
        sub.fileTree(sub.layout.buildDirectory.dir("classes/kotlin/jvm/main")) {
            exclude(coverageExclusions)
        }
    } + coveredAndroidModules.map { path ->
        val sub = project(path)
        listOf(
            sub.fileTree(sub.layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes")) {
                exclude(coverageExclusions)
            },
            sub.fileTree(sub.layout.buildDirectory.dir("intermediates/javac/debug/compileDebugJavaWithJavac/classes")) {
                exclude(coverageExclusions)
            }
        )
    }.flatten()

    classDirectories.setFrom(classTrees)

    executionData.setFrom(
        allProjects.map { sub ->
            sub.fileTree(sub.layout.buildDirectory) {
                include(
                    "jacoco/test.exec",
                    "outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec"
                )
            }
        }
    )
}

tasks.register("coverageAll") {
    group = "verification"
    description = "Runs per-module coverage reports and the unified aggregated JaCoCo report."
    dependsOn(
        coveredAndroidModules.map { "$it:createDebugUnitTestCoverageReport" } +
            listOf("jacocoAggregatedReport")
    )
}
