plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.intellij.platform.module")
}

repositories {
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    compileOnly(project(":"))

    intellijPlatform {
        rider(libs.versions.riderSdk) { useInstaller = false }
        bundledModule("intellij.air.frontend.prompt.api")
    }
}

kotlin {
    jvmToolchain(25)
}

sourceSets {
    main {
        kotlin.srcDir("src")
        resources.srcDir("resources")
    }
}

intellijPlatform {
    instrumentCode = false
}

// Match the content module name in the plugin descriptor.
tasks.composedJar {
    archiveBaseName.set("intellij.rider.plugins.godot.air")
}
