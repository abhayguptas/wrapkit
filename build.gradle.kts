plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt.android) apply false
    alias(libs.plugins.licensee) apply false
    alias(libs.plugins.detekt) apply false
}

subprojects {
    var configured = false
    val enableDetekt = {
        if (!configured) {
            configured = true
            pluginManager.apply("dev.detekt")
            extensions.configure<dev.detekt.gradle.extensions.DetektExtension>("detekt") {
                toolVersion.set(rootProject.libs.versions.detekt.get())
                buildUponDefaultConfig.set(true)
                parallel.set(true)
                config.setFrom(rootProject.file("config/detekt/detekt.yml"))
                ignoredBuildTypes.set(listOf("release", "benchmark"))
            }
        }
    }
    pluginManager.withPlugin("com.android.application") { enableDetekt() }
    pluginManager.withPlugin("com.android.library") { enableDetekt() }
    pluginManager.withPlugin("com.android.test") { enableDetekt() }
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") { enableDetekt() }
}
