import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
}

kotlin {
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.androidx.navigation.compose)
            implementation(libs.androidx.datastore.preferencesCore)
            implementation(libs.coil3.compose)
            implementation(libs.coil3.svg)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.io.core)

        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutinesSwing)
            implementation(libs.jna.platform)
        }
    }
}


compose.desktop {
    application {
        mainClass = "io.github.lumkit.explorer.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
            packageName = "File Explorer"
            packageVersion = "1.0.0"
            description = "Desktop file explorer built with Compose Multiplatform"
            vendor = "Lumkit"
            copyright = "© 2026 Lumkit"
            modules("jdk.unsupported")

            macOS {
                packageName = "File Explorer"
                bundleID = "io.github.lumkit.explorer"
                dockName = "File Explorer"
                appCategory = "public.app-category.utilities"
                minimumSystemVersion = "12.0"
                iconFile = rootDir.resolve("mac-workspace/AppIcon.icns")
                dockName = "File Explorer"
            }
        }

        buildTypes.release.proguard {
            isEnabled = true
            obfuscate = true
            optimize = true
            configurationFiles.from(project.file("proguard-desktop.pro"))
            joinOutputJars = true
        }
    }
}
