import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.sentry.android)

    implementation(libs.compose.uiToolingPreview)
    implementation(libs.ktor.client.encoding)
    debugImplementation(libs.compose.uiTooling)

    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
}

android {
    namespace = "com.empuci.schoolmgt"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.empuci.schoolmgt"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
        val apiBaseUrl = (project.findProperty("schoolApiBaseUrl") as String?)
            ?: "https://empuci.duckdns.org"
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
        val sentryEnabled = (project.findProperty("sentryEnabled") as String?) ?: "false"
        buildConfigField("boolean", "SENTRY_ENABLED", sentryEnabled)
        val sentryDsn = (project.findProperty("sentryDsn") as String?) ?: ""
        buildConfigField("String", "SENTRY_DSN", "\"${sentryDsn.replace("\"", "\\\"")}\"")
        val sentryEnv = (project.findProperty("sentryEnvironment") as String?) ?: "development"
        buildConfigField("String", "SENTRY_ENVIRONMENT", "\"${sentryEnv.replace("\"", "\\\"")}\"")
        val sentryRelease = (project.findProperty("sentryRelease") as String?) ?: "$versionName ($versionCode)"
        buildConfigField("String", "SENTRY_RELEASE", "\"${sentryRelease.replace("\"", "\\\"")}\"")
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}