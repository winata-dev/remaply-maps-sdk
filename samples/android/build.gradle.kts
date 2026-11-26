import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeCompiler)
}

// The Remaply API key: the REMAPLY_API_KEY environment variable, else REMAPLY_API_KEY in
// local.properties (git-ignored). This is all an app needs to set up; see docs/api-key.md.
val remaplyApiKey: String = System.getenv("REMAPLY_API_KEY")
    ?: rootProject.file("local.properties").takeIf { it.exists() }
        ?.let { file -> Properties().apply { file.inputStream().use(::load) }.getProperty("REMAPLY_API_KEY") }
    ?: ""

android {
    namespace = "com.remaply.maps.sample"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        applicationId = "com.remaply.maps.sample"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = project.version.toString()
        manifestPlaceholders["REMAPLY_API_KEY"] = remaplyApiKey
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures { compose = true }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
}

dependencies {
    // An app outside this repository uses the published artifact instead:
    // implementation("com.github.winata-dev.remaply-maps-sdk:remaply-maps-android:<version>")
    implementation(project(":remaply-maps-android"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
}
