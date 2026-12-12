@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose)
    alias(libs.plugins.jetbrains.compose)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "com.bernaferrari.calculator.shared"
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 26
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        androidResources { enable = true }
        withHostTest {
            isIncludeAndroidResources = true
        }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
            val entryPoints = project.layout.projectDirectory.file("ios-entry-points.txt")
            binaryOption("objcExportEntryPointsPath", entryPoints.asFile.absolutePath)
            linkTaskProvider.configure { inputs.file(entryPoints) }
        }
    }

    wasmJs {
        browser {
            testTask {
                useKarma { useChromeHeadless() }
            }
        }
        // Compose browser tests need webpack to load the Skiko runtime.
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.navigation.event.compose)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.material.icons.extended)
            implementation(libs.lifecycle.viewmodel)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.viewmodel.savedstate)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.navigation3.ui)
            implementation(libs.androidx.lifecycle.viewmodel.navigation3)
            implementation(libs.material.kolor)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.bignum)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }
        wasmJsMain.dependencies {
            implementation(libs.kotlinx.browser)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

kotlin.sourceSets.named("androidHostTest") {
    dependencies {
        implementation(libs.compose.ui.test.junit4)
        implementation(libs.robolectric.lib)
        runtimeOnly(libs.compose.ui.test.manifest)
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.bernaferrari.calculator.resources"
}

// Robolectric otherwise downloads its android-all jar over a raw HttpURLConnection at test
// runtime, which fails on CI. Resolve it through Gradle once, hand tests a local directory.
val robolectricSdk = configurations.create("robolectricSdk") {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

dependencies {
    robolectricSdk(libs.robolectric.android.all)
}

val robolectricSdkDir = layout.buildDirectory.dir("robolectric-sdk")

val prepareRobolectricSdk = tasks.register<Sync>("prepareRobolectricSdk") {
    from(robolectricSdk)
    into(robolectricSdkDir)
}

abstract class RobolectricOfflineArguments : CommandLineArgumentProvider {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sdkDir: DirectoryProperty
    override fun asArguments() = listOf(
        "-Drobolectric.offline=true",
        "-Drobolectric.dependency.dir=${sdkDir.get().asFile.absolutePath}",
    )
}

tasks.withType<Test>().configureEach {
    if (name.contains("AndroidHostTest")) {
        dependsOn(prepareRobolectricSdk)
        jvmArgumentProviders.add(
            objects.newInstance<RobolectricOfflineArguments>().apply { sdkDir.set(robolectricSdkDir) },
        )
    }
}
