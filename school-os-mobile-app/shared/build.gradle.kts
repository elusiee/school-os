import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    android {
        namespace = "com.empuci.schoolmgt.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    sourceSets {
        // Keep compiled source sets clean: orphan screens and editor backups are not part of the app.
        all {
            kotlin {
                exclude("**/*.bak")
                exclude("**/TeacherScoreScreen.kt")
                exclude("**/BulkScoreScreen.kt")
                exclude("**/ApiConnectionCheck.kt")
            }
        }
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.10.1")
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
            implementation("io.ktor:ktor-client-okhttp:3.6.0")
            implementation("androidx.camera:camera-camera2:1.4.2")
            implementation("androidx.camera:camera-lifecycle:1.4.2")
            implementation("androidx.camera:camera-view:1.4.2")
            implementation("com.google.mlkit:barcode-scanning:17.3.0")
            implementation("com.google.zxing:core:3.5.3")
            implementation("androidx.print:print:1.1.0")
        }
        commonMain.dependencies {
            implementation("com.russhwolf:multiplatform-settings-no-arg:1.3.0")
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)

            // Navigation
            implementation("org.jetbrains.androidx.navigation:navigation-compose:2.9.2")

            // Serialization
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")

            // Coroutines
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")

            implementation(
                "org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0"
            )

            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.encoding)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.json)
            implementation(libs.compose.material.icons)
            implementation("org.jetbrains.compose.ui:ui-backhandler:1.12.1")
        }
        iosMain.dependencies {
            implementation("io.ktor:ktor-client-darwin:3.6.0")
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation("io.ktor:ktor-client-mock:3.6.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
    }
}

tasks.register<Exec>("checkEndpointContract") {
    group = "verification"
    description = "Checks the mobile EndpointAccess catalog against the backend OpenAPI contract."
    workingDir = rootProject.projectDir
    if (System.getProperty("os.name").lowercase().contains("windows")) {
        commandLine("cmd", "/c", "python", "scripts/check_endpoint_contract.py")
    } else {
        commandLine("python3", "scripts/check_endpoint_contract.py")
    }
}

tasks.named("check") {
    dependsOn("checkEndpointContract")
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}