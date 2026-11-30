import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.grammarkit.tasks.GenerateLexerTask
import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.models.Coordinates

plugins {
    alias(libs.plugins.changelog)
    alias(libs.plugins.gradleIntelliJPlatform)
    alias(libs.plugins.gradleJvmWrapper)
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.grammarkit)
    id("java")
    idea
}

allprojects {
    repositories {
        mavenCentral()
    }
}

val repoRoot = projectDir.parentFile!!
val genSrcDir = repoRoot.resolve("gdscript/src/main/gen")

sourceSets.getByName("main") {
    java {
        srcDir(genSrcDir)
    }
}

idea {
    module {
        generatedSourceDirs.add(genSrcDir)
    }
}

kotlin {
    jvmToolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    intellijPlatform {
        defaultRepositories()
        jetbrainsRuntime()
    }
}

val buildConfiguration: String by project

dependencies {
    compileOnly(":rider-godot-community")

    intellijPlatform {
        intellijIdea(libs.versions.ideaSdk) { useInstaller = false }
        // rider(libs.versions.riderSdk, useInstaller = false) // instead of touching this, just use runRider gradle task
        jetbrainsRuntime()
        // you need to compile the community plugin in advance, or this would fail. I haven't found a workaround
        localPlugin(repoRoot.resolve("community/build/distributions/rider-godot-community.zip"))
        testFramework(TestFrameworkType.Platform)
        testFramework(TestFrameworkType.JUnit5)
        testFramework(TestFrameworkType.Plugin.LSP)

        bundledPlugin("com.intellij.modules.json")
        bundledPlugin("com.intellij.bookmarks")
        bundledModule("intellij.platform.debugger")
        bundledModule("intellij.platform.debugger.impl")
        bundledModule("intellij.platform.polySymbols")
        bundledModule("intellij.platform.polySymbols.backend")
        bundledModule("intellij.platform.dap")
        bundledModule("intellij.platform.dap.protocol")
        bundledModule("intellij.platform.structureView")
        bundledModule("intellij.spellchecker")
        bundledModule("intellij.libraries.jackson")
        bundledModule("intellij.libraries.jackson.databind")
        bundledModule("intellij.libraries.jackson.module.kotlin")
        bundledModule("intellij.libraries.jna")
        platformDependency(Coordinates("com.jetbrains.intellij.platform", "poly-symbols-test-framework"))
    }
    implementation(libs.jflex)
    compileOnly(libs.zstdJni)
    testImplementation(testFixtures(":rider-godot-test-shared"))
    testImplementation(libs.zstdJni)
    testImplementation(libs.openTest4J)
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.junit-pioneer:junit-pioneer:2.3.0")
    testRuntimeOnly("org.junit.platform:junit-platform-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

intellijPlatform {
    instrumentCode = false
    buildSearchableOptions = buildConfiguration != "Debug"
    pluginConfiguration {
        changeNotes = ""
    }
}

grammarKit {
    // todo: figure out later
}

val lexers = listOf(
    Triple("config", "config", "src/main/kotlin/config/GdConfig.flex"),
    Triple("gdscript", "gdscript", "src/main/kotlin/gdscript/Gd.flex"),
    Triple("gdscriptHighlighter", "gdscript", "src/main/kotlin/gdscript/GdHighlight.flex"),
    Triple("tscn", "tscn", "src/main/kotlin/tscn/Tscn.flex"),
    Triple("project", "project", "src/main/kotlin/project/Project.flex"),
)

lexers.forEach { (lexerName, folder, lexerPath) ->
    project.tasks.register<GenerateLexerTask>("${lexerName}Lexer") {
        sourceFile = file(lexerPath)
        targetOutputDir = file("src/main/gen/$folder")
        purgeOldFiles.set(false)
        doLast {
            // post-process generated lexer files to match the output of the "Run JFlex Generator" action in IDEA
            val flexFileName = file(lexerPath).name
            file("src/main/gen/$folder").walk()
                .filter { it.extension == "java" }
                .forEach { javaFile ->
                    val original = javaFile.readText()
                    val normalized = original.replace(
                        "// source: $lexerPath",
                        "// source: $flexFileName"
                    )
                    if (normalized != original) javaFile.writeText(normalized)
                }
        }
    }
}

tasks {
    compileKotlin {
        dependsOn(lexers.map { "${it.first}Lexer" })
    }

    // run it to start Rider from SDK
    val runRider by intellijPlatformTesting.runIde.registering {
        type = IntelliJPlatformType.Rider
        version = libs.versions.riderSdk
        useInstaller = false
        task {
            enabled = true
            dependsOn(prepareSandbox)
        }
    }

    runIde {
        jvmArgs("-Xmx1500m")
    }

    test {
        useJUnitPlatform()
        // JUnit 5 and JUnit 3/4 tests share one JVM and one IntelliJ application. The JUnit 5
        // `@TestApplication` extension stores its application in the Jupiter root store, so the
        // application is disposed as soon as the Jupiter engine finishes. The Vintage engine (JUnit
        // 3/4 tests such as `BasePlatformTestCase`) runs after it and cannot start a new application:
        // the executors are already shut down (`RejectedExecutionException: Already shutdown`). The
        // platform skips this dispose under Bazel (`BazelTestUtil.isUnderBazelTest`); this property
        // makes the Gradle run do the same.
        systemProperty("intellij.testFramework.junit5.skip.test.application.dispose", "true")
        // Without a display, CI already runs AWT headless. On a desktop, AWT starts toolkit threads
        // (for example `WLKeyboard.KeyRepeatManager` on Wayland) inside the first test, and the
        // JUnit 5 `ThreadLeakTrackerExtension` reports them as leaks.
        systemProperty("java.awt.headless", "true")
        filter {
            excludeTestsMatching("com.jetbrains.godot.gdscript.lsp.integration.*")
            excludeTestsMatching("com.jetbrains.godot.gdscript.dap.integration.*")
        }
        testLogging {
            showStandardStreams = true
            exceptionFormat = TestExceptionFormat.FULL
        }
        environment["LOCAL_ENV_RUN"] = "true"
    }
}