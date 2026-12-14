import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.multiplatform.library)
}

kotlin {
    jvmToolchain(21)

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    android {
        namespace = "com.hitarashi.multibox.core.reading"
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
        commonMain.dependencies {
            api(project(":core:model"))
            api(project(":core:database"))
            api(project(":core:clients"))
            api(project(":core:telegram"))
            api(project(":core:video"))
            api(libs.kotlinx.coroutines.core)
            implementation(libs.okio)
            implementation(libs.kermit)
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
