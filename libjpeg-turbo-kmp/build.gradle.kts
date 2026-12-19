import org.gradle.internal.os.OperatingSystem
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.maven.publish)
}

group = rootProject.group
version = rootProject.version

val jpegDir = rootProject.projectDir.resolve("libjpeg-turbo")
val helpersDir = projectDir.resolve("native")

val hostOs = OperatingSystem.current()
val hostArch = System.getProperty("os.arch").lowercase()

fun resolveExecutable(name: String): String {
    val exeName = if (hostOs.isWindows && !name.endsWith(".exe")) "$name.exe" else name
    System.getenv("PATH")?.split(File.pathSeparator).orEmpty().forEach { dir ->
        val candidate = File(dir, exeName)
        if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
    }
    val extraPaths = listOf(
        "/opt/homebrew/bin",
        "/usr/local/bin",
        "/usr/bin",
        "/opt/local/bin",
    )
    extraPaths.forEach { dir ->
        val candidate = File(dir, exeName)
        if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
    }
    return exeName
}

fun hasExecutable(name: String): Boolean {
    return System.getenv("PATH")?.split(File.pathSeparator).orEmpty().any { dir ->
        val candidate = File(dir, name)
        candidate.isFile && candidate.canExecute()
    }
}

fun localSdkDir(): String? {
    val f = rootProject.file("local.properties")
    if (!f.isFile) return null
    return f.readLines()
        .firstOrNull { it.trimStart().startsWith("sdk.dir=") }
        ?.substringAfter('=')
        ?.trim()
}

fun androidNdkPath(): String? {
    val home = System.getenv("ANDROID_HOME")
        ?: System.getenv("ANDROID_SDK_ROOT")
        ?: localSdkDir()
        ?: System.getProperty("user.home") + "/Android/Sdk"
    val ndkDir = File(home, "ndk")
    if (!ndkDir.isDirectory) return null
    return ndkDir.listFiles()
        ?.filter { it.isDirectory && it.name.matches(Regex("\\d+\\.\\d+\\.\\d+.*")) }
        ?.sortedBy { it.name }
        ?.lastOrNull()
        ?.absolutePath
}

val cmakeExecutable: String by lazy { resolveExecutable("cmake") }
val nasmExecutable: String by lazy { resolveExecutable("nasm") }
val hasNasm: Boolean by lazy { File(nasmExecutable).isFile }

fun canBuildNativeTarget(targetName: String): Boolean {
    return when {
        hostOs.isMacOsX && (
            targetName.startsWith("macos") ||
                targetName.startsWith("ios") ||
                targetName.startsWith("tvos")
            ) -> true

        hostOs.isLinux && targetName == "linuxX64" -> true
        hostOs.isLinux && targetName == "linuxArm64" &&
            (hostArch == "aarch64" || hostArch == "arm64" || hasExecutable("aarch64-linux-gnu-gcc")) -> true
        (hostOs.isLinux || hostOs.isMacOsX) && targetName == "mingwX64" &&
            hasExecutable("x86_64-w64-mingw32-gcc") -> true
        targetName.startsWith("androidNative") && androidNdkPath() != null -> true
        else -> false
    }
}

fun appleFlags(
    systemName: String?,
    arch: String,
    sysroot: String?,
    deploymentTarget: String,
): List<String> {
    val flags = mutableListOf(
        "-DCMAKE_OSX_ARCHITECTURES=$arch",
        "-DCMAKE_SYSTEM_PROCESSOR=$arch",
        "-DCMAKE_OSX_DEPLOYMENT_TARGET=$deploymentTarget",
    )
    if (systemName != null) flags += "-DCMAKE_SYSTEM_NAME=$systemName"
    if (sysroot != null) flags += "-DCMAKE_OSX_SYSROOT=$sysroot"
    return flags
}

fun targetCmakeFlags(targetName: String, ndk: String?): List<String> {
    val flags = when (targetName) {
        "macosArm64" -> appleFlags(null, "arm64", null, "12.0")
        "macosX64" -> appleFlags(null, "x86_64", null, "12.0")
        "iosArm64" -> appleFlags("iOS", "arm64", "iphoneos", "15.0")
        "iosX64" -> appleFlags("iOS", "x86_64", "iphonesimulator", "15.0")
        "iosSimulatorArm64" -> appleFlags("iOS", "arm64", "iphonesimulator", "15.0")
        "tvosArm64" -> appleFlags("tvOS", "arm64", "appletvos", "15.0")
        "tvosSimulatorArm64" -> appleFlags("tvOS", "arm64", "appletvsimulator", "15.0")
        "linuxX64" -> emptyList()
        "linuxArm64" -> if (hostArch == "aarch64" || hostArch == "arm64") {
            emptyList()
        } else {
            listOf(
                "-DCMAKE_SYSTEM_NAME=Linux",
                "-DCMAKE_SYSTEM_PROCESSOR=aarch64",
                "-DCMAKE_C_COMPILER=aarch64-linux-gnu-gcc",
                "-DCMAKE_AR=aarch64-linux-gnu-ar",
                "-DCMAKE_RANLIB=aarch64-linux-gnu-ranlib",
            )
        }

        "mingwX64" -> listOf(
            "-DCMAKE_SYSTEM_NAME=Windows",
            "-DCMAKE_SYSTEM_PROCESSOR=x86_64",
            "-DCMAKE_C_COMPILER=x86_64-w64-mingw32-gcc",
            "-DCMAKE_AR=x86_64-w64-mingw32-ar",
            "-DCMAKE_RANLIB=x86_64-w64-mingw32-ranlib",
        )

        else -> {
            if (targetName.startsWith("androidNative")) {
                val abi = when (targetName) {
                    "androidNativeArm64" -> "arm64-v8a"
                    "androidNativeArm32" -> "armeabi-v7a"
                    "androidNativeX64" -> "x86_64"
                    "androidNativeX86" -> "x86"
                    else -> error("Unknown Android target: $targetName")
                }
                val toolchain = "$ndk/build/cmake/android.toolchain.cmake"
                // Kotlin/Native's androidNative targets link against the
                // NDK's API 21 stubs (aarch64-linux-android21-clang); building
                // at android-24 would reference symbols (stderr, __fread_chk)
                // that do not exist in the API 21 link.
                listOf(
                    "-DCMAKE_TOOLCHAIN_FILE=$toolchain",
                    "-DANDROID_ABI=$abi",
                    "-DANDROID_PLATFORM=android-21",
                )
            } else {
                emptyList()
            }
        }
    }
    val x86 = targetName.endsWith("X64") || targetName.endsWith("X86")
    return if (x86 && hasNasm) flags + "-DCMAKE_ASM_NASM_COMPILER=$nasmExecutable" else flags
}

val androidNdk = androidNdkPath()

kotlin {
    // ==================== JVM ====================
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
        testRuns["test"].executionTask.configure {
            useJUnitPlatform()
        }
    }

    // ==================== Android (JVM) ====================
    // The Android target shares the JVM implementation (src/jvmMain) and
    // depends on the android-jvm AAR, which bundles libjpeg_jni.so for all
    // four Android ABIs in jniLibs.
    android {
        namespace = "cn.enaium.jpeg"
        compileSdk = 36
        minSdk = 24

        compilations.configureEach {
            compileTaskProvider.configure {
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_21)
                }
            }
        }
    }

    // ==================== Native ====================
    macosArm64()
    macosX64()

    linuxX64()
    linuxArm64()
    androidNativeArm64()
    androidNativeArm32()
    androidNativeX64()
    androidNativeX86()

    mingwX64()

    wasmJs()

    iosArm64()
    iosX64()
    iosSimulatorArm64()

    tvosArm64()
    tvosSimulatorArm64()

    // ==================== cinterop for all native targets ====================
    targets.withType<KotlinNativeTarget>().configureEach {
        val targetName = this.name
        val canBuild = canBuildNativeTarget(targetName)

        compilations.getByName("main") {
            cinterops {
                create("turbojpeg") {
                    defFile(project.file("src/nativeInterop/cinterop/turbojpeg.def"))
                    includeDirs(helpersDir, jpegDir.resolve("src"))
                    if (canBuild) {
                        // Embed the per-target static library into the produced
                        // cinterop klib. Targets that can't be built on this host
                        // still get bindings (for klib publishing); the static
                        // library is built and embedded on the matching host.
                        val outputDir = layout.buildDirectory.dir("native/$targetName").get().asFile
                        extraOpts(
                            "-libraryPath", outputDir.absolutePath,
                            "-staticLibrary", "libturbojpeg-kmp.a",
                        )
                    }
                }
            }
            defaultSourceSet.kotlin.srcDir("src/nativeMain/kotlin")
        }
        // Native tests shared by every native target.
        compilations.getByName("test").defaultSourceSet.kotlin.srcDir("src/nativeTest/kotlin")
    }

    // ==================== Source sets ====================
    sourceSets {
        commonMain {
            dependencies {
                implementation(kotlin("stdlib-common"))
            }
        }

        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }

        jvmMain {
            dependencies {
                // JNI bridge + bundled libjpeg-turbo for the current host.
                // NativeLoader extracts and loads the matching resource.
                runtimeOnly(project(":jni-jvm-linux-x86_64"))
                runtimeOnly(project(":jni-jvm-linux-aarch64"))
                runtimeOnly(project(":jni-jvm-darwin-x86_64"))
                runtimeOnly(project(":jni-jvm-darwin-aarch64"))
                runtimeOnly(project(":jni-jvm-windows-x86_64"))
            }
        }

        jvmTest {
            dependencies {
                implementation(libs.junit.jupiter)
                runtimeOnly(libs.junit.platform.launcher)
            }
        }

        getByName("androidMain") {
            // Share the JNI declarations with the JVM target. On Android the
            // NativeLoader falls back to System.loadLibrary since libjpeg_jni.so
            // is bundled inside the libjpeg-turbo-kmp-android-jvm AAR's jniLibs.
            kotlin.srcDir("src/jvmMain/kotlin")
            dependencies {
                api(project(":android-jvm"))
            }
        }

        wasmJsMain {
            dependsOn(getByName("commonMain"))
            dependencies {
                implementation(libs.kotlinx.browser)
            }
        }
    }
}

// ==================== Native: build static libjpeg-turbo for each target ====================
// libjpeg-turbo's CMakeLists forbids add_subdirectory(), so every target gets
// two CMake projects:
//   1. libjpeg-turbo itself -> libturbojpeg.a (static, self-contained: it
//      already carries the libjpeg objects plus zlib/libspng).
//   2. native/CMakeLists.txt -> compiles jpeg_kmp_helpers.c and merges the
//      object into a copy of libturbojpeg.a as libturbojpeg-kmp.a, which is
//      embedded into the cinterop klib.

fun registerNativeBuildTasks(targetName: String) {
    val outputDir = layout.buildDirectory.dir("native/$targetName").get().asFile
    val libjpegBuildDir = layout.buildDirectory.dir("cmake-libjpeg-$targetName").get().asFile
    val libturbojpegLib = File(libjpegBuildDir, "libturbojpeg.a")
    val wrapperBuildDir = layout.buildDirectory.dir("cmake-helpers-$targetName").get().asFile
    val mergedLib = File(outputDir, "libturbojpeg-kmp.a")
    val flags = targetCmakeFlags(targetName, androidNdk)

    val configureLibjpeg = tasks.register<Exec>("configureLibjpeg_$targetName") {
        onlyIf { canBuildNativeTarget(targetName) }
        workingDir = libjpegBuildDir
        doFirst { libjpegBuildDir.mkdirs() }
        commandLine(
            buildList {
                add(cmakeExecutable)
                add("-S")
                add(jpegDir.absolutePath)
                add("-B")
                add(libjpegBuildDir.absolutePath)
                add("-DCMAKE_BUILD_TYPE=Release")
                // Explicit prefix: libjpeg-turbo's default c:/... install
                // prefix is not a full path to CMake when cross-compiling
                // Windows from Unix hosts, breaking its package config step.
                add("-DCMAKE_INSTALL_PREFIX=${File(libjpegBuildDir, "install").absolutePath}")
                add("-DENABLE_SHARED=OFF")
                add("-DENABLE_STATIC=ON")
                add("-DWITH_TURBOJPEG=ON")
                add("-DWITH_TESTS=OFF")
                add("-DWITH_TOOLS=OFF")
                add("-DWITH_FUZZ=OFF")
                add("-DCMAKE_POSITION_INDEPENDENT_CODE=ON")
                addAll(flags)
            },
        )
    }

    val buildLibjpeg = tasks.register<Exec>("buildLibjpeg_$targetName") {
        onlyIf { canBuildNativeTarget(targetName) }
        dependsOn(configureLibjpeg)
        workingDir = libjpegBuildDir
        commandLine(
            cmakeExecutable,
            "--build",
            libjpegBuildDir.absolutePath,
            "--target",
            "turbojpeg-static",
            "--config",
            "Release",
        )
        inputs.dir(jpegDir)
        outputs.file(libturbojpegLib)
    }

    val configureHelpers = tasks.register<Exec>("configureHelpers_$targetName") {
        onlyIf { canBuildNativeTarget(targetName) }
        dependsOn(buildLibjpeg)
        workingDir = wrapperBuildDir
        doFirst {
            wrapperBuildDir.mkdirs()
            outputDir.mkdirs()
        }
        commandLine(
            buildList {
                add(cmakeExecutable)
                add("-S")
                add(helpersDir.absolutePath)
                add("-B")
                add(wrapperBuildDir.absolutePath)
                add("-DCMAKE_BUILD_TYPE=Release")
                add("-DJPEG_TURBO_SOURCE_DIR=${jpegDir.absolutePath}")
                add("-DTURBOJPEG_LIB=${libturbojpegLib.absolutePath}")
                add("-DTURBOJPEG_KMP_OUTPUT_DIR=${outputDir.absolutePath}")
                addAll(flags)
            },
        )
    }

    val buildHelpers = tasks.register<Exec>("buildHelpers_$targetName") {
        onlyIf { canBuildNativeTarget(targetName) }
        dependsOn(configureHelpers)
        workingDir = wrapperBuildDir
        commandLine(cmakeExecutable, "--build", wrapperBuildDir.absolutePath, "--config", "Release")
        inputs.files(
            helpersDir.resolve("CMakeLists.txt"),
            helpersDir.resolve("jpeg_kmp_helpers.c"),
            helpersDir.resolve("jpeg_kmp_helpers.h"),
            helpersDir.resolve("glibc_compat.c"),
        )
        inputs.file(libturbojpegLib)
        outputs.file(mergedLib)
    }

    if (canBuildNativeTarget(targetName)) {
        tasks.matching {
            it.name.startsWith("cinteropTurbojpeg") &&
                it.name.endsWith(targetName.replaceFirstChar { c -> c.uppercase() })
        }.configureEach {
            dependsOn(buildHelpers)
            // Fingerprint the merged archive so a libjpeg/helper rebuild
            // re-embeds it instead of leaving a stale static library in the klib.
            inputs.file(mergedLib)
        }
    }
}

if (hostOs.isMacOsX) {
    listOf(
        "macosArm64",
        "macosX64",
        "iosArm64",
        "iosX64",
        "iosSimulatorArm64",
        "tvosArm64",
        "tvosSimulatorArm64",
        "mingwX64",
    ).forEach { registerNativeBuildTasks(it) }
} else if (hostOs.isLinux) {
    listOf("linuxX64", "linuxArm64", "mingwX64").forEach { registerNativeBuildTasks(it) }
}

if (androidNdk != null) {
    listOf(
        "androidNativeArm64",
        "androidNativeArm32",
        "androidNativeX64",
        "androidNativeX86",
    ).forEach { registerNativeBuildTasks(it) }
}

// ==================== Publishing ====================
mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    signAllPublications()

    coordinates(
        groupId = group.toString(),
        artifactId = "libjpeg-turbo-kmp",
        // null -> the plugin falls back to project.version
        version = null,
    )

    pom {
        name.set("libjpeg-turbo-kmp")
        description.set(
            "Kotlin Multiplatform bindings for libjpeg-turbo (TurboJPEG API). " +
                "JVM and Android use a self-contained JNI shared library built from the libjpeg-turbo source; " +
                "native targets embed the statically compiled libjpeg-turbo library into the published klib.",
        )
        url.set("https://github.com/Enaium/libjpeg-turbo-kmp")
        inceptionYear.set("2026")

        licenses {
            license {
                name.set("MIT")
                url.set("https://opensource.org/license/mit")
                distribution.set("repo")
            }
        }

        developers {
            developer {
                id.set("Enaium")
            }
        }

        scm {
            url.set("https://github.com/Enaium/libjpeg-turbo-kmp")
            connection.set("scm:git:git@github.com:Enaium/libjpeg-turbo-kmp.git")
            developerConnection.set("scm:git:git@github.com:Enaium/libjpeg-turbo-kmp.git")
        }

        issueManagement {
            system.set("GitHub")
            url.set("https://github.com/Enaium/libjpeg-turbo-kmp/issues")
        }
    }
}

// ==================== wasm: build libjpeg-turbo for the wasmJs target ====================
// Kotlin/Wasm has no cinterop and cannot embed C libraries, so libjpeg-turbo
// is compiled to a standalone Emscripten module (libjpeg_wasm.js +
// libjpeg_wasm.wasm) that the wasmJs actuals drive through the JS glue layer
// (wasm/libjpeg_kmp_glue.js).

fun emsdkPath(): String {
    System.getenv("EMSDK")?.takeIf { it.isNotBlank() }?.let { return it }
    providers.gradleProperty("wasm.emsdk").orNull?.takeIf { it.isNotBlank() }?.let { return it }
    val home = System.getProperty("user.home")
    listOf(File(home, "emsdk"), File(home, "sdk/emsdk"))
        .forEach { if (it.isDirectory()) return it.absolutePath }
    return ""
}

val wasmEmsdk = emsdkPath()
val wasmEmcc: File = run {
    val dir = File(wasmEmsdk, "upstream/emscripten")
    if (hostOs.isWindows) {
        listOf(File(dir, "emcc.bat"), File(dir, "emcc.py"))
            .firstOrNull { it.isFile } ?: File(dir, "emcc.py")
    } else {
        File(dir, "emcc")
    }
}
val wasmToolchain = File(wasmEmsdk, "upstream/emscripten/cmake/Modules/Platform/Emscripten.cmake")
val wasmDir = projectDir.resolve("wasm")
val wasmOutput = layout.buildDirectory.dir("wasmJpeg").get().asFile
val wasmCmakeDir = File(wasmOutput, "cmake")
val wasmLibJpeg = File(wasmCmakeDir, "libturbojpeg.a")

// Emscripten requires Python >= 3.10; the emsdk ships its own interpreter,
// which may not be on PATH (e.g. macOS ships Python 3.9 as /usr/bin/python3).
fun wasmEnv(): Map<String, String> {
    val pythonDir = File(wasmEmsdk, "python").listFiles()?.firstOrNull { it.isDirectory }
    return if (pythonDir != null) {
        val pythonBin = File(pythonDir, if (hostOs.isWindows) "Scripts" else "bin")
            .takeIf { it.isDirectory } ?: File(pythonDir, "bin")
        mapOf("PATH" to "${pythonBin.absolutePath}${File.pathSeparator}${System.getenv("PATH")}")
    } else {
        emptyMap()
    }
}

tasks.register<Exec>("configureWasmJpeg") {
    onlyIf { wasmEmsdk.isNotEmpty() }
    doFirst {
        wasmCmakeDir.mkdirs()
        wasmOutput.mkdirs()
    }
    workingDir = wasmCmakeDir
    environment(wasmEnv())
    // A toolchain file disables the generator's normal make discovery, so the
    // make program must be passed explicitly (emcmake does the same).
    val ninjaOnWindows = if (hostOs.isWindows) {
        listOf(
            File(wasmEmsdk, "upstream/emscripten/ninja.exe"),
            File(wasmEmsdk, "ninja/ninja.exe"),
        ).firstOrNull { it.isFile }?.absolutePath
    } else {
        null
    }
    val makeProgram = if (hostOs.isWindows) {
        ninjaOnWindows ?: "nmake"
    } else {
        "/usr/bin/make"
    }
    commandLine(
        buildList {
            add(cmakeExecutable)
            add("-S")
            add(jpegDir.absolutePath)
            add("-B")
            add(wasmCmakeDir.absolutePath)
            if (ninjaOnWindows != null) {
                add("-G")
                add("Ninja")
            }
            add("-DCMAKE_BUILD_TYPE=Release")
            add("-DCMAKE_TOOLCHAIN_FILE=${wasmToolchain.absolutePath}")
            add("-DCMAKE_MAKE_PROGRAM=$makeProgram")
            add("-DENABLE_SHARED=OFF")
            add("-DENABLE_STATIC=ON")
            add("-DWITH_TURBOJPEG=ON")
            add("-DWITH_TESTS=OFF")
            add("-DWITH_TOOLS=OFF")
            add("-DWITH_FUZZ=OFF")
            add("-DWITH_SIMD=OFF")
            add("-DCMAKE_POSITION_INDEPENDENT_CODE=ON")
        },
    )
}

tasks.register<Exec>("buildWasmJpeg") {
    onlyIf { wasmEmsdk.isNotEmpty() }
    dependsOn("configureWasmJpeg")
    workingDir = wasmCmakeDir
    environment(wasmEnv())
    commandLine(
        cmakeExecutable,
        "--build",
        wasmCmakeDir.absolutePath,
        "--target",
        "turbojpeg-static",
        "--config",
        "Release",
    )
    inputs.dir(jpegDir)
    outputs.file(wasmLibJpeg)
}

// Fingerprint the pinned libjpeg-turbo commit so a submodule bump does not
// leave the previously linked libjpeg_wasm.js/.wasm in place.
val jpegRevision = providers.provider {
    ProcessBuilder("git", "-C", jpegDir.absolutePath, "rev-parse", "HEAD")
        .redirectErrorStream(true)
        .start()
        .inputStream.bufferedReader()
        .use { it.readText().trim() }
}

tasks.register<Exec>("linkWasmJpeg") {
    onlyIf { wasmEmsdk.isNotEmpty() }
    dependsOn("buildWasmJpeg")
    workingDir = wasmDir
    environment(wasmEnv())
    doFirst {
        wasmOutput.mkdirs()
        val exports = Regex("jpeg_kmp_\\w+(?=\\()")
            .findAll(helpersDir.resolve("jpeg_kmp_helpers.h").readText())
            .map { it.value }
            .distinct()
            .joinToString(",") { "_$it" }
        val emccCommand = if (hostOs.isWindows && wasmEmcc.extension.equals("bat", ignoreCase = true)) {
            listOf("cmd", "/c", wasmEmcc.absolutePath)
        } else {
            listOf(wasmEmcc.absolutePath)
        }
        commandLine(
            emccCommand + listOf(
                helpersDir.resolve("jpeg_kmp_helpers.c").absolutePath,
                wasmLibJpeg.absolutePath,
                "-I${helpersDir.absolutePath}",
                "-I${jpegDir.resolve("src").absolutePath}",
                "-o", File(wasmOutput, "libjpeg_wasm.js").absolutePath,
                "-sMODULARIZE=1", "-sEXPORT_NAME=LibJpegModule", "-sEXPORT_ES6=1",
                "-sEXPORTED_FUNCTIONS=${exports},_malloc,_free",
                "-sEXPORTED_RUNTIME_METHODS=UTF8ToString,HEAPU8,HEAP32,HEAPU32,ccall,cwrap",
                "-sALLOW_MEMORY_GROWTH=1", "-sINITIAL_MEMORY=67108864",
                "-sENVIRONMENT=web,worker,node", "-sWASM_BIGINT=1", "--no-entry",
            ),
        )
    }
    inputs.files(
        helpersDir.resolve("jpeg_kmp_helpers.c"),
        helpersDir.resolve("jpeg_kmp_helpers.h"),
    )
    inputs.file(wasmLibJpeg)
    inputs.property("jpegRevision", jpegRevision)
    outputs.file(File(wasmOutput, "libjpeg_wasm.js"))
    outputs.file(File(wasmOutput, "libjpeg_wasm.wasm"))
}

// ==================== wasm: npm package ====================
// The Emscripten module and JS glue ship as an npm package
// (@enaium/libjpeg-turbo-kmp) instead of a Maven "assets" jar: web apps depend
// on it and call `await initLibJpegKmp()` before running the Kotlin/Wasm
// module. The package version equals the project version
// (1.0.0-fixed.3.2.2), which is valid semver.

val npmPackageVersion: String by lazy { rootProject.version.toString() }

val wasmNpmDir = layout.buildDirectory.dir("npm").get().asFile
val wasmGlue = wasmDir.resolve("libjpeg_kmp_glue.js")

tasks.register("assembleWasmNpm") {
    group = "build"
    description = "Stages the @enaium/libjpeg-turbo-kmp npm package in build/npm."
    dependsOn("linkWasmJpeg")
    inputs.file(wasmGlue)
    inputs.property("npmPackageVersion", npmPackageVersion)
    inputs.file(File(wasmOutput, "libjpeg_wasm.js"))
    inputs.file(File(wasmOutput, "libjpeg_wasm.wasm"))
    outputs.dir(wasmNpmDir)
    doLast {
        wasmNpmDir.deleteRecursively()
        wasmNpmDir.mkdirs()
        wasmGlue.copyTo(wasmNpmDir.resolve("libjpeg_kmp_glue.js"), overwrite = true)
        File(wasmOutput, "libjpeg_wasm.js").copyTo(wasmNpmDir.resolve("libjpeg_wasm.js"), overwrite = true)
        File(wasmOutput, "libjpeg_wasm.wasm").copyTo(wasmNpmDir.resolve("libjpeg_wasm.wasm"), overwrite = true)
        wasmNpmDir.resolve("package.json").writeText(
            """
            {
              "name": "@enaium/libjpeg-turbo-kmp",
              "version": "$npmPackageVersion",
              "description": "Emscripten-compiled libjpeg-turbo module and JS glue for the libjpeg-turbo-kmp wasmJs target",
              "license": "MIT",
              "type": "module",
              "exports": {
                ".": "./libjpeg_kmp_glue.js",
                "./libjpeg_wasm.js": "./libjpeg_wasm.js",
                "./package.json": "./package.json"
              },
              "files": ["libjpeg_kmp_glue.js", "libjpeg_wasm.js", "libjpeg_wasm.wasm"],
              "homepage": "https://github.com/Enaium/libjpeg-turbo-kmp",
              "repository": {
                "type": "git",
                "url": "git+https://github.com/Enaium/libjpeg-turbo-kmp.git"
              }
            }
            """.trimIndent() + "\n",
        )
    }
}

tasks.register<Exec>("publishWasmNpm") {
    group = "publishing"
    description = "Publishes @enaium/libjpeg-turbo-kmp to npm (token: npm.publish.key)."
    dependsOn("assembleWasmNpm")
    workingDir = wasmNpmDir
    val npmKey = providers.gradleProperty("npm.publish.key")
    doFirst {
        val key = npmKey.orNull?.takeIf { it.isNotBlank() }
            ?: throw GradleException(
                "npm.publish.key is not set: add it to ~/.gradle/gradle.properties " +
                    "or pass -Pnpm.publish.key=<token>",
            )
        environment("NODE_AUTH_TOKEN", key)
        wasmNpmDir.resolve(".npmrc").writeText(
            "//registry.npmjs.org/:_authToken=\${NODE_AUTH_TOKEN}\n",
        )
    }
    commandLine("npm", "publish", "--access", "public", "--tag", "latest")
}
