/*
 * Android library that packages libjpeg_jni.so for all four Android ABIs
 * (arm64-v8a, armeabi-v7a, x86_64, x86). The JNI bridge and libjpeg-turbo are
 * built with the Android NDK from the same sources as the desktop JVM
 * artifacts.
 *
 * Consumers add this artifact transitively through :libjpeg-turbo-kmp's
 * Android target; no native code or CMake setup is needed on the app side.
 */
import org.gradle.internal.os.OperatingSystem

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.maven.publish)
}

group = rootProject.group
version = rootProject.version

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

fun resolveCmakeExecutable(): String {
    val exeName = if (OperatingSystem.current().isWindows) "cmake.exe" else "cmake"
    System.getenv("PATH")?.split(File.pathSeparator).orEmpty().forEach { dir ->
        val candidate = File(dir, exeName)
        if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
    }
    val extraPaths = listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/opt/local/bin")
    extraPaths.forEach { dir ->
        val candidate = File(dir, exeName)
        if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
    }
    return exeName
}

fun hostPrebuiltDir(): String {
    val os = OperatingSystem.current()
    val arch = System.getProperty("os.arch").lowercase()
    return when {
        os.isMacOsX && (arch.contains("aarch64") || arch.contains("arm64")) -> "darwin-arm64"
        os.isMacOsX -> "darwin-x86_64"
        os.isLinux && (arch.contains("aarch64") || arch.contains("arm64")) -> "linux-aarch64"
        os.isLinux -> "linux-x86_64"
        os.isWindows -> "windows-x86_64"
        else -> error("Unsupported host for android-jvm build: $os/$arch")
    }
}

fun resolveNinjaExecutable(ndk: String): String {
    val candidates = listOf(
        "$ndk/prebuilt/${hostPrebuiltDir()}/bin/ninja",
        "$ndk/build/tools/ninja",
    )
    candidates.forEach { candidate ->
        val f = File(candidate)
        if (f.isFile && f.canExecute()) return candidate
    }
    return "ninja"
}

fun resolveNasmExecutable(): String? {
    val name = if (OperatingSystem.current().isWindows) "nasm.exe" else "nasm"
    val dirs = System.getenv("PATH")?.split(File.pathSeparator).orEmpty() +
        listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/opt/local/bin")
    dirs.forEach { dir ->
        val candidate = File(dir, name)
        if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
    }
    return null
}

val cmakeExecutable: String by lazy { resolveCmakeExecutable() }
val ndkPath: String? = androidNdkPath()
val ninjaExecutable: String by lazy { ndkPath?.let { resolveNinjaExecutable(it) } ?: "ninja" }
val nasmExecutable: String? by lazy { resolveNasmExecutable() }

val androidAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

val jpegSourceDir = rootProject.file("libjpeg-turbo")
val jniSourceDir = rootProject.file("jni")
val helpersDir = rootProject.file("libjpeg-turbo-kmp/native")

android {
    namespace = "cn.enaium.jpeg.android"
    compileSdk = 36
    defaultConfig {
        minSdk = 24
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

val generatedJniLibs = layout.buildDirectory.dir("generated/jniLibs")

ndkPath?.let { ndk ->
    val toolchain = "$ndk/build/cmake/android.toolchain.cmake"

    androidAbis.forEach { abi ->
        val libjpegBuildDir = layout.buildDirectory.dir("cmake-libjpeg/$abi").get().asFile
        val jniBuildDir = layout.buildDirectory.dir("cmake-jni/$abi").get().asFile
        val jniLibFile = File(jniBuildDir, "libjpeg_jni.so")

        val configureLibjpeg = tasks.register<Exec>("configureLibjpeg_$abi") {
            doFirst { libjpegBuildDir.mkdirs() }
            commandLine(
                buildList {
                    add(cmakeExecutable)
                    add("-G")
                    add("Ninja")
                    add("-DCMAKE_MAKE_PROGRAM=$ninjaExecutable")
                    add("-S")
                    add(jpegSourceDir.absolutePath)
                    add("-B")
                    add(libjpegBuildDir.absolutePath)
                    add("-DCMAKE_BUILD_TYPE=Release")
                    add("-DCMAKE_INSTALL_PREFIX=${File(libjpegBuildDir, "install").absolutePath}")
                    add("-DCMAKE_TOOLCHAIN_FILE=$toolchain")
                    add("-DANDROID_ABI=$abi")
                    add("-DANDROID_PLATFORM=android-24")
                    add("-DENABLE_SHARED=OFF")
                    add("-DENABLE_STATIC=ON")
                    add("-DWITH_TURBOJPEG=ON")
                    add("-DWITH_TESTS=OFF")
                    add("-DWITH_TOOLS=OFF")
                    add("-DWITH_FUZZ=OFF")
                    add("-DCMAKE_POSITION_INDEPENDENT_CODE=ON")
                    if (nasmExecutable != null) {
                        add("-DCMAKE_ASM_NASM_COMPILER=$nasmExecutable")
                    }
                },
            )
        }

        val buildLibjpeg = tasks.register<Exec>("buildLibjpeg_$abi") {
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
            inputs.dir(jpegSourceDir)
            outputs.file(File(libjpegBuildDir, "libturbojpeg.a"))
        }

        val configureJni = tasks.register<Exec>("configureJni_$abi") {
            dependsOn(buildLibjpeg)
            workingDir = jniBuildDir
            doFirst { jniBuildDir.mkdirs() }
            commandLine(
                buildList {
                    add(cmakeExecutable)
                    add("-G")
                    add("Ninja")
                    add("-DCMAKE_MAKE_PROGRAM=$ninjaExecutable")
                    add("-S")
                    add(jniSourceDir.absolutePath)
                    add("-B")
                    add(jniBuildDir.absolutePath)
                    add("-DCMAKE_BUILD_TYPE=Release")
                    add("-DCMAKE_TOOLCHAIN_FILE=$toolchain")
                    add("-DANDROID_ABI=$abi")
                    add("-DANDROID_PLATFORM=android-24")
                    add("-DANDROID_JNI=ON")
                    add("-DTURBOJPEG_LIB=${File(libjpegBuildDir, "libturbojpeg.a").absolutePath}")
                    add("-DTURBOJPEG_INCLUDE_DIR=${File(jpegSourceDir, "src").absolutePath}")
                    add("-DJPEG_TURBO_KMP_DIR=${rootProject.file("libjpeg-turbo-kmp").absolutePath}")
                    add("-DCMAKE_LIBRARY_OUTPUT_DIRECTORY=${jniBuildDir.absolutePath}")
                    if (nasmExecutable != null) {
                        add("-DCMAKE_ASM_NASM_COMPILER=$nasmExecutable")
                    }
                },
            )
        }

        tasks.register<Exec>("buildJniLib_$abi") {
            dependsOn(configureJni)
            workingDir = jniBuildDir
            commandLine(cmakeExecutable, "--build", jniBuildDir.absolutePath, "--config", "Release")
            inputs.files(
                jniSourceDir.resolve("CMakeLists.txt"),
                jniSourceDir.resolve("turbojpeg_jni.c"),
                helpersDir.resolve("jpeg_kmp_helpers.c"),
                helpersDir.resolve("jpeg_kmp_helpers.h"),
                helpersDir.resolve("glibc_compat.c"),
            )
            inputs.dir(jpegSourceDir)
            outputs.file(jniLibFile)
        }
    }
}

abstract class PrepareJniLibsTask : DefaultTask() {

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Input
    abstract val abis: ListProperty<String>

    @get:InputFiles
    abstract val nativeLibs: ConfigurableFileCollection

    @TaskAction
    fun run() {
        outputDir.get().asFile.deleteRecursively()
        abis.get().forEach { abi ->
            val src = project.layout.buildDirectory.file("cmake-jni/$abi/libjpeg_jni.so").get().asFile
            if (!src.isFile) {
                throw GradleException("Missing native library for $abi: $src")
            }
            val dstDir = File(outputDir.get().asFile, abi)
            dstDir.mkdirs()
            src.copyTo(File(dstDir, "libjpeg_jni.so"), overwrite = true)
        }
    }
}

val prepareJniLibs = tasks.register<PrepareJniLibsTask>("prepareJniLibs") {
    outputDir.set(generatedJniLibs)
    abis.set(androidAbis)
}

if (ndkPath != null) {
    androidAbis.forEach { abi ->
        prepareJniLibs.configure {
            dependsOn("buildJniLib_$abi")
            nativeLibs.from(layout.buildDirectory.file("cmake-jni/$abi/libjpeg_jni.so"))
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(prepareJniLibs) { it.outputDir }
    }
}

mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    signAllPublications()
    coordinates(
        groupId = rootProject.group.toString(),
        artifactId = "libjpeg-turbo-kmp-android-jvm",
        version = rootProject.version.toString(),
    )
    pom {
        name.set("libjpeg-turbo-kmp-android-jvm")
        description.set(
            "Android library packaging libjpeg_jni.so (JNI bridge + libjpeg-turbo) for all four Android ABIs. " +
                "Depended on transitively by the libjpeg-turbo-kmp Android target.",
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
