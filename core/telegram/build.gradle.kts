import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

abstract class GenerateTelegramConfigTask : DefaultTask() {
    @get:Input
    abstract val tgApiId: Property<Int>

    @get:Input
    abstract val tgApiHash: Property<String>

    @get:Input
    abstract val appVersionName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val pkgDir = outputDir.get().asFile.resolve("com/hitarashi/multibox/core/telegram")
        pkgDir.mkdirs()
        pkgDir.resolve("TelegramBuildSecrets.kt").writeText(
            """
            package com.hitarashi.multibox.core.telegram

            internal object TelegramBuildSecrets {
                const val TG_API_ID: Int = ${tgApiId.get()}
                const val TG_API_HASH: String = "${tgApiHash.get()}"
                const val APP_VERSION_NAME: String = "${appVersionName.get()}"
            }
            """.trimIndent() + "\n"
        )
    }
}

val localProperties = Properties().apply {
    val propFile = rootProject.file("local.properties")
    if (propFile.exists()) {
        propFile.inputStream().use { load(it) }
    }
}

fun resolveBuildSecret(vararg names: String): String? =
    names.firstNotNullOfOrNull { name ->
        providers.gradleProperty(name).orNull?.takeIf { it.isNotBlank() }
            ?: localProperties.getProperty(name)?.takeIf { it.isNotBlank() }
            ?: providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }
    }

val resolvedTgApiId: Int = resolveBuildSecret("TG_API_ID", "TELEGRAM_API_ID")
    ?.toIntOrNull()
    ?: 0
val resolvedTgApiHash: String = resolveBuildSecret("TG_API_HASH", "TELEGRAM_API_HASH")
    .orEmpty()
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
    .replace("$", "\\$")
val resolvedAppVersionName: String =
    providers.gradleProperty("APP_VERSION_NAME").orNull?.takeIf { it.isNotBlank() }
        ?.replace("\\", "\\\\")
        ?.replace("\"", "\\\"")
        ?.replace("$", "\\$")
        ?: "0.0.1"

val generateTelegramConfig = tasks.register<GenerateTelegramConfigTask>("generateTelegramConfig") {
    tgApiId.set(resolvedTgApiId)
    tgApiHash.set(resolvedTgApiHash)
    appVersionName.set(resolvedAppVersionName)
    outputDir.set(layout.buildDirectory.dir("generated/telegramConfig/kotlin"))
}

kotlin {
    jvmToolchain(21)

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    android {
        namespace = "com.hitarashi.multibox.core.telegram"
        compileSdk {
            version = release(37) {
                minorApiLevel = 2
            }
        }
        minSdk = 30
        withHostTest {}
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain {
            kotlin.srcDir(generateTelegramConfig.flatMap { it.outputDir })
            dependencies {
                api(project(":core:model"))
                api(libs.kotlinx.coroutines.core)
                api(libs.kotlinx.serialization.json)
                api(libs.androidx.datastore.preferences.core)
                implementation(libs.tdl.coroutines)
                implementation(libs.okio)
                implementation(libs.kermit)
            }
        }
        val jvmCommonMain = create("jvmCommonMain") {
            dependsOn(commonMain.get())
        }
        jvmMain.get().dependsOn(jvmCommonMain)
        androidMain.get().dependsOn(jvmCommonMain)
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        jvmTest.dependencies {
            implementation(libs.junit.jupiter.api)
            implementation(libs.junit.jupiter.params)
            runtimeOnly(libs.junit.jupiter.engine)
            implementation(libs.junit)
            runtimeOnly(libs.junit.vintage.engine)
            runtimeOnly(libs.junitplatformlauncher)
            implementation(libs.mockk)
            implementation(libs.truth)
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
