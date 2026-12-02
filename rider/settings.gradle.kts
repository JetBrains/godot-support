pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.jetbrains.rdgen") {
                useModule("com.jetbrains.rd:rd-gen:${requested.version}")
            }
        }
    }
}

rootProject.name = "rider-godot"
include(":protocol")

// Build the Air content module from its shared source directory.
include(":air")
project(":air").projectDir = file("../air")
includeBuild("../community")
includeBuild("../test-shared")

