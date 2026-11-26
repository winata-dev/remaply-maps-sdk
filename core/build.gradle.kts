import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.kotlinSerialization)
    `maven-publish`
}

// JitPack builds the Android artifacts on Linux, where iOS targets cannot be built.
val buildIos = System.getenv("JITPACK") == null

/** `Remaply.version`, from gradle.properties (or the JitPack tag). */
val generateVersion by tasks.registering {
    val output = layout.buildDirectory.dir("generated/version")
    val version = project.version.toString()
    inputs.property("version", version)
    outputs.dir(output)
    doLast {
        output.get().file("com/remaply/maps/RemaplyBuild.kt").asFile.apply {
            parentFile.mkdirs()
            writeText("package com.remaply.maps\n\ninternal object RemaplyBuild {\n    const val VERSION: String = \"$version\"\n}\n")
        }
    }
}

kotlin {
    // PlatformEnvironment is an expect/actual object.
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }

    androidTarget {
        publishLibraryVariants("release")
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    }

    if (buildIos) {
        // RemaplyCore.xcframework, wrapped by the RemaplyMaps Swift package (Package.swift).
        val xcframework = XCFramework("RemaplyCore")
        listOf(iosArm64(), iosSimulatorArm64(), iosX64()).forEach { target ->
            target.binaries.framework {
                baseName = "RemaplyCore"
                isStatic = true
                binaryOption("bundleId", "com.remaply.maps.core")
                xcframework.add(this)
            }
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateVersion)
            dependencies {
                implementation(libs.ktor.client.core)
                implementation(libs.kotlinx.serialization.json)
                api(libs.kotlinx.coroutines.core)
            }
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            // Dispatchers.Main, which the controllers run on.
            implementation(libs.kotlinx.coroutines.android)
        }
        if (buildIos) {
            iosMain.dependencies {
                implementation(libs.ktor.client.darwin)
            }
        }
    }
}

android {
    namespace = "com.remaply.maps.core"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

publishing {
    publications.withType<MavenPublication>().configureEach {
        pom {
            name.set("Remaply Maps Core")
            description.set("Remaply maps, search, directions and turn-by-turn navigation logic for Android and iOS.")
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
