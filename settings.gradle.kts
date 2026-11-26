rootProject.name = "remaply-maps-sdk"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

// Published libraries. The project names are the Maven artifact ids.
include(":remaply-maps-core")
project(":remaply-maps-core").projectDir = file("core")
include(":remaply-maps-android")
project(":remaply-maps-android").projectDir = file("android")

// Not published.
include(":sample")
project(":sample").projectDir = file("samples/android")
