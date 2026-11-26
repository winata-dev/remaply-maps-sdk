plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinAndroid) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeCompiler) apply false
}

// One version for every published artifact: gradle.properties `sdkVersion`. JitPack builds from a
// git tag and passes it as VERSION; it then wins, so the artifacts always match the tag.
allprojects {
    group = System.getenv("GROUP")?.takeIf { it.isNotBlank() } ?: "com.github.winata-dev.remaply-maps-sdk"
    version = System.getenv("VERSION")?.takeIf { it.isNotBlank() } ?: property("sdkVersion") as String
}
