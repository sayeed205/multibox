import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.testing.jacoco.plugins.JacocoPluginExtension
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.dagger.hilt.android) apply false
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

val coveredAndroidModules = listOf(":app", ":core:database", ":core:dsp", ":core:telegram")
val coveredJvmModules = listOf(":core:model")

tasks.register("testAllUnitTests") {
    group = "verification"
    description = "Runs JVM unit tests across all application and core library modules."
    dependsOn(
        coveredJvmModules.map { "$it:test" } +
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

    val allProjects = (coveredJvmModules + coveredAndroidModules).map { project(it) }

    sourceDirectories.setFrom(
        allProjects.map { sub ->
            sub.files("src/main/java", "src/main/kotlin")
        }
    )

    val classTrees = coveredJvmModules.map { path ->
        val sub = project(path)
        sub.fileTree(sub.layout.buildDirectory.dir("classes/kotlin/main")) {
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
        listOf(":core:model:jacocoTestReport") +
            coveredAndroidModules.map { "$it:createDebugUnitTestCoverageReport" } +
            listOf("jacocoAggregatedReport")
    )
}
