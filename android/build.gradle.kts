plugins {
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeCompiler)
    `maven-publish`
}

android {
    namespace = "com.remaply.maps.compose"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures { compose = true }
    publishing {
        singleVariant("release") { withSourcesJar() }
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
}

dependencies {
    // The core's types (LatLon, Route, Remaply...) are part of this library's API.
    api(project(":remaply-maps-core"))
    api(libs.maplibre.android)
    implementation(libs.okhttp)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
}

publishing {
    publications {
        register<MavenPublication>("release") {
            artifactId = "remaply-maps-android"
            afterEvaluate { from(components["release"]) }
            pom {
                name.set("Remaply Maps for Android")
                description.set("Jetpack Compose map view and turn-by-turn navigation screen for the Remaply map.")
                url.set("https://github.com/winata-dev/remaply-maps-sdk")
                licenses {
                    license {
                        name.set("Apache-2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0")
                    }
                }
                scm { url.set("https://github.com/winata-dev/remaply-maps-sdk") }
            }
        }
    }
}
