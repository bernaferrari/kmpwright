import com.vanniktech.maven.publish.DeploymentValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.maven.publish)
}

// Embed the browser sources in common code so native consumers need no resource loader or Node.
val embedBrowserRuntime = tasks.register("embedBrowserRuntime") {
    val source = layout.projectDirectory.dir("src/browserRuntime")
    val output = layout.buildDirectory.dir("generated/browserRuntime")
    val scripts = mapOf("PAGE_RUNTIME_JS" to "page.js", "NATIVE_VALUE_SETTER_JS" to "nativeValue.js")
    inputs.files(scripts.values.map { source.file(it) })
    outputs.dir(output)
    doLast {
        val file = output.get().file("BrowserRuntime.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(buildString {
            appendLine("package com.bernaferrari.kmpwright.core")
            scripts.forEach { (name, path) ->
                val script = source.file(path).asFile.readText().trim()
                val quotes = "\"".repeat(3)
                val prefix = "$".repeat(3)
                require(quotes !in script && prefix !in script) { "Unsupported Kotlin raw string delimiter in $path" }
                appendLine("internal const val $name: String = $prefix$quotes$script$quotes")
            }
        })
    }
}

description = "Kotlin Multiplatform browser automation core"
val releaseSigningRequired = providers.gradleProperty("releaseSigningRequired").map(String::toBoolean).orElse(false)

// Vanniktech provides the Central Portal repository, automatic sources and
// javadoc jars, and in-memory signing from ORG_GRADLE_PROJECT_* properties.
mavenPublishing {
    coordinates("io.github.bernaferrari", "kmpwright-core", version.toString())
    publishToMavenCentral(
        automaticRelease = true,
        validateDeployment = DeploymentValidation.PUBLISHED
    )
    // Local publication/smoke tests intentionally remain secret-free. The
    // release workflow sets this property after validating its signing key.
    if (releaseSigningRequired.get()) signAllPublications()
    pom {
        name.set("Kmpwright Core")
        description.set("Kotlin Multiplatform browser automation core")
        inceptionYear.set("2026")
        url.set("https://github.com/bernaferrari/kmpwright")
        licenses { license { name.set("MIT License"); url.set("https://opensource.org/license/mit"); distribution.set("repo") } }
        developers { developer { id.set("bernaferrari"); name.set("Bernardo Ferrari"); email.set("bernaferrari@users.noreply.github.com"); url.set("https://github.com/bernaferrari") } }
        scm {
            connection.set("scm:git:git://github.com/bernaferrari/kmpwright.git")
            developerConnection.set("scm:git:ssh://git@github.com/bernaferrari/kmpwright.git")
            url.set("https://github.com/bernaferrari/kmpwright")
        }
    }
}

publishing {
    repositories { maven { name = "localTest"; url = rootProject.layout.buildDirectory.dir("test-repository").get().asFile.toURI() } }
}

// Package the two explicitly supported iOS slices into the stable public
// KmpwrightCore name. The built-in XCFramework helper derives its bundle name
// from the Gradle project (kmpwright-core), while Swift consumers need the
// framework/module name to remain KmpwrightCore.
val kmpwrightCoreXCFramework = layout.buildDirectory.dir("XCFrameworks/release/KmpwrightCore.xcframework")
tasks.register("packageKmpwrightCoreReleaseXCFramework") {
    dependsOn(
        "linkReleaseFrameworkIosDevice",
        "linkReleaseFrameworkIosSim"
    )
    inputs.files(
        layout.buildDirectory.dir("bin/iosDevice/releaseFramework"),
        layout.buildDirectory.dir("bin/iosSim/releaseFramework")
    )
    outputs.dir(kmpwrightCoreXCFramework)
    doLast {
        val deviceFramework = layout.buildDirectory.file("bin/iosDevice/releaseFramework/KmpwrightCore.framework").get().asFile
        val armSimulatorFramework = layout.buildDirectory.file("bin/iosSim/releaseFramework/KmpwrightCore.framework").get().asFile
        kmpwrightCoreXCFramework.get().asFile.deleteRecursively()
        fun runCommand(vararg command: String) {
            val exitCode = ProcessBuilder(command.toList()).inheritIO().start().waitFor()
            check(exitCode == 0) { "Command failed ($exitCode): ${command.joinToString(" ")}" }
        }
        runCommand(
            "xcodebuild", "-create-xcframework",
            "-framework", deviceFramework.absolutePath,
            "-framework", armSimulatorFramework.absolutePath,
            "-output", kmpwrightCoreXCFramework.get().asFile.absolutePath
        )
    }
}

kotlin {
    // Every public declaration states its visibility; implementation types stay internal.
    explicitApi()

    // Public API dumps live in kmpwright-core/api; `checkKotlinAbi` fails on unreviewed changes
    // (`updateKotlinAbi` regenerates them).
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation()

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    jvm {
        testRuns["test"].executionTask.configure {
            useJUnit()
            testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }

    // Browser backend: drives a same-origin <iframe>. Powers the live demo on the docs site.
    js {
        // commonTest uses JVM/native runBlocking fixtures. The browser backend is executed
        // by website/tests/browser.spec.ts against the compiled Kotlin runtime in CI.
        browser { testTask { enabled = false } }
    }

    android {
        namespace = "com.bernaferrari.kmpwright.core"
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 26
        withHostTest { }
    }

    val iosSimTarget = iosSimulatorArm64("iosSim") {
        binaries.framework {
            baseName = "KmpwrightCore"
            isStatic = true
        }
    }

    val iosDeviceTarget = iosArm64("iosDevice") {
        binaries.framework {
            baseName = "KmpwrightCore"
            isStatic = true
        }
    }

    data class NativeCryptoTarget(
        val target: org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget,
        val sdk: String,
        val arch: String,
        val deploymentFlag: String
    )

    listOf(
        NativeCryptoTarget(iosSimTarget, "iphonesimulator", "arm64", "-mios-simulator-version-min=15.0"),
        NativeCryptoTarget(iosDeviceTarget, "iphoneos", "arm64", "-mios-version-min=15.0")
    ).forEach { native ->
        val suffix = native.target.name.replaceFirstChar { it.uppercase() }
        val nativeDir = layout.buildDirectory.dir("nativeCrypto/${native.target.name}")
        val objectFile = nativeDir.map { it.file("KmpwrightSnapshot.o") }
        val libraryFile = nativeDir.map { it.file("libKmpwrightCrypto.a") }
        val compileCrypto = tasks.register<Exec>("compileKmpwrightCrypto$suffix") {
            inputs.file("src/nativeInterop/cinterop/KmpwrightSnapshot.m")
            inputs.file("src/nativeInterop/cinterop/KmpwrightSnapshot.h")
            outputs.file(objectFile)
            doFirst { nativeDir.get().asFile.mkdirs() }
            commandLine(
                "xcrun", "--sdk", native.sdk, "clang",
                "-arch", native.arch, native.deploymentFlag, "-fobjc-arc",
                "-c", project.file("src/nativeInterop/cinterop/KmpwrightSnapshot.m").absolutePath,
                "-o", objectFile.get().asFile.absolutePath
            )
        }
        val archiveCrypto = tasks.register<Exec>("archiveKmpwrightCrypto$suffix") {
            dependsOn(compileCrypto)
            inputs.file(objectFile)
            outputs.file(libraryFile)
            commandLine(
                "xcrun", "libtool", "-static",
                objectFile.get().asFile.absolutePath,
                "-o", libraryFile.get().asFile.absolutePath
            )
        }
        val interop = native.target.compilations.getByName("main").cinterops.create("kmpwrightCrypto") {
            defFile(project.file("src/nativeInterop/cinterop/KmpwrightSnapshot.def"))
            packageName("com.bernaferrari.kmpwright.core.nativeinterop")
            includeDirs(project.file("src/nativeInterop/cinterop"))
            extraOpts(
                "-libraryPath", nativeDir.get().asFile.absolutePath,
                "-staticLibrary", libraryFile.get().asFile.name
            )
        }
        tasks.named(interop.interopProcessingTaskName).configure { dependsOn(archiveCrypto) }
    }

    sourceSets {
        val commonMain = getByName("commonMain") {
            kotlin.srcDir(embedBrowserRuntime)
            dependencies {
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.encoding)
                implementation(libs.ksoup)
                api(libs.kotlinx.coroutines.core)
                api(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.atomicfu)
                implementation(libs.kotlinx.collections.immutable)
            }
        }

        val commonTest = getByName("commonTest") {
            kotlin.srcDir("../tests/browserContracts")
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                api(libs.kotlinx.coroutines.core)
            }
        }

        val jvmMain = getByName("jvmMain") {
            dependencies {
                implementation(libs.ktor.client.okhttp)
                api(libs.kotlinx.coroutines.core)
            }
        }

        val jvmTest = getByName("jvmTest") {
            dependencies {
                implementation(libs.junit)
                // AgentBrowserCompatibilityTest resolves manifest API refs by their Kotlin member names.
                implementation(kotlin("reflect"))
            }
        }

        getByName("jsMain") {
            dependencies {
                implementation(libs.ktor.client.js)
            }
        }

        val androidMain = getByName("androidMain") {
            dependencies {
                implementation(libs.ktor.client.okhttp)
                implementation(libs.androidx.core.ktx)
                implementation(libs.androidx.webkit)
                implementation(libs.kotlinx.coroutines.android)
            }
        }

        val iosMain = create("iosMain") {
            dependsOn(commonMain)
            dependencies {
                implementation(libs.ktor.client.darwin)
                api(libs.kotlinx.coroutines.core)
            }
        }

        val iosSimMain = getByName("iosSimMain") {
            dependsOn(iosMain)
        }

        val iosDeviceMain = getByName("iosDeviceMain") {
            dependsOn(iosMain)
        }

        // Keep iOS-only behavioral contracts separate from JVM tests while
        // sharing the common test fixtures and contract helpers.
        val iosTest = create("iosTest") {
            dependsOn(commonTest)
        }

        val iosSimTest = getByName("iosSimTest") {
            dependsOn(iosTest)
        }

        val iosDeviceTest = getByName("iosDeviceTest") {
            dependsOn(iosTest)
        }
    }
}

// WKWebView only executes documents inside an app bundle, so the bare test
// executable Gradle launches cannot run the document contracts. Exclude them
// here instead of letting them report passes they never ran; they run (with
// every other iOS test) through scripts/run-ios-webkit-tests.sh. Convention:
// iOS test classes named `*DocumentTest` require that app host.
tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    filter.excludeTestsMatching("*DocumentTest")
}

tasks.named("compileTestKotlinJs") { enabled = false }
