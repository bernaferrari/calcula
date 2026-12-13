plugins {
    id("nl.littlerobots.version-catalog-update") version "1.1.2"
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.jetbrains.compose) apply false
}

allprojects {
    plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnPlugin> {
        the<org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnRootExtension>().resolution("ws", libs.versions.ws.get())
    }
    plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsPlugin> {
        the<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsEnvSpec>().version.set(libs.versions.node.get())
    }
}

versionCatalogUpdate {
    keep {
        keepUnusedVersions.set(true)
    }
    versionSelector(nl.littlerobots.vcu.plugin.resolver.VersionSelectors.STABLE)
}
