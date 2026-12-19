/*
 * Copyright (c) 2026 Enaium
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

// Shared build logic for the per-OS/arch JNI artifacts (jni/jvm/*). Each
// module sets these extra properties before applying this script:
//   jniClassifier      e.g. "linux-x86_64"
//   jniOs              "linux" | "darwin" | "windows"
//   jniArch            "x86_64" | "aarch64"
//   jniLibFile         "libjpeg_jni.so" | "libjpeg_jni.dylib" | "jpeg_jni.dll"
//   jniPlatformSubdir  "linux" | "darwin" | "win32"
//   jniCanBuild        Boolean
//   jniTargetFlags     List<String> passed to both CMake configure steps
//   jniExtraJniFlags   List<String> passed only to the JNI CMake configure

import org.gradle.internal.os.OperatingSystem

fun resolveExecutable(name: String): String {
    val exeName = if (OperatingSystem.current().isWindows && !name.endsWith(".exe")) "$name.exe" else name
    System.getenv("PATH")?.split(File.pathSeparator).orEmpty().forEach { dir ->
        val candidate = File(dir, exeName)
        if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
    }
    listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/opt/local/bin").forEach { dir ->
        val candidate = File(dir, exeName)
        if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
    }
    return exeName
}

val classifier = extra["jniClassifier"] as String
val jniOs = extra["jniOs"] as String
val jniArch = extra["jniArch"] as String
val libFile = extra["jniLibFile"] as String
val platformSubdir = extra["jniPlatformSubdir"] as String
val canBuildHere = extra["jniCanBuild"] as Boolean
val targetFlags = extra["jniTargetFlags"] as List<String>
val extraJniFlags = extra["jniExtraJniFlags"] as? List<String> ?: emptyList()

val resourceDir = "cn/enaium/jpeg/native/$classifier"
val jpegSourceDir = rootProject.file("libjpeg-turbo")
val jniSourceDir = rootProject.file("jni")
val helpersDir = rootProject.file("libjpeg-turbo-kmp/native")
val cmakeExecutable = resolveExecutable("cmake")
val nasmExecutable = resolveExecutable("nasm")
val nasmFlags = if (File(nasmExecutable).isFile) {
    listOf("-DCMAKE_ASM_NASM_COMPILER=$nasmExecutable")
} else {
    emptyList()
}

val libjpegBuildDir = layout.buildDirectory.dir("libjpeg-cmake").get().asFile
val libturbojpegLib = File(libjpegBuildDir, "libturbojpeg.a")
val cmakeBuildDir = layout.buildDirectory.dir("cmake-jni").get().asFile
val nativeOutputDir = layout.buildDirectory.dir("jni-native/$classifier").get().asFile

val configureLibjpeg = tasks.register<Exec>("configureLibjpeg") {
    group = "build"
    description = "cmake-configures libjpeg-turbo for $classifier."
    onlyIf { canBuildHere }
    workingDir = libjpegBuildDir
    doFirst {
        libjpegBuildDir.mkdirs()
    }
    commandLine(
        buildList {
            add(cmakeExecutable)
            add("-S")
            add(jpegSourceDir.absolutePath)
            add("-B")
            add(libjpegBuildDir.absolutePath)
            add("-DCMAKE_BUILD_TYPE=Release")
            add("-DCMAKE_INSTALL_PREFIX=${File(libjpegBuildDir, "install").absolutePath}")
            add("-DENABLE_SHARED=OFF")
            add("-DENABLE_STATIC=ON")
            add("-DWITH_TURBOJPEG=ON")
            add("-DWITH_TESTS=OFF")
            add("-DWITH_TOOLS=OFF")
            add("-DWITH_FUZZ=OFF")
            add("-DCMAKE_POSITION_INDEPENDENT_CODE=ON")
            addAll(targetFlags)
            addAll(nasmFlags)
        },
    )
}

val buildLibjpeg = tasks.register<Exec>("buildLibjpeg") {
    group = "build"
    description = "Builds libturbojpeg.a for $classifier."
    onlyIf { canBuildHere }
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
    outputs.file(libturbojpegLib)
}

val configureJniLibrary = tasks.register<Exec>("configureJniLibrary") {
    group = "build"
    description = "cmake-configures libjpeg_jni for $classifier."
    onlyIf { canBuildHere }
    dependsOn(buildLibjpeg)
    workingDir = cmakeBuildDir
    doFirst {
        nativeOutputDir.mkdirs()
        cmakeBuildDir.mkdirs()
    }
    val javaHome = System.getProperty("java.home") ?: System.getenv("JAVA_HOME") ?: ""
    val jniInclude = if (javaHome.isNotEmpty()) "$javaHome/include" else ""
    commandLine(
        buildList {
            add(cmakeExecutable)
            add("-S")
            add(jniSourceDir.absolutePath)
            add("-B")
            add(cmakeBuildDir.absolutePath)
            add("-DCMAKE_BUILD_TYPE=Release")
            add("-DTURBOJPEG_LIB=${libturbojpegLib.absolutePath}")
            add("-DTURBOJPEG_INCLUDE_DIR=${File(jpegSourceDir, "src").absolutePath}")
            add("-DJPEG_TURBO_KMP_DIR=${rootProject.file("libjpeg-turbo-kmp").absolutePath}")
            add("-DJNI_INCLUDE_DIR=$jniInclude")
            add("-DJNI_INCLUDE_DIR_PLATFORM=$jniInclude/$platformSubdir")
            add("-DCMAKE_LIBRARY_OUTPUT_DIRECTORY=${nativeOutputDir.absolutePath}")
            if (jniOs == "windows") {
                add("-DCMAKE_RUNTIME_OUTPUT_DIRECTORY=${nativeOutputDir.absolutePath}")
                add("-DCMAKE_SHARED_LINKER_FLAGS=-static-libgcc")
            }
            addAll(targetFlags)
            addAll(nasmFlags)
            addAll(extraJniFlags)
        },
    )
}

val buildJniLibrary = tasks.register<Exec>("buildJniLibrary") {
    group = "build"
    description = "Builds $libFile for $classifier."
    onlyIf { canBuildHere }
    dependsOn(configureJniLibrary)
    workingDir = cmakeBuildDir
    commandLine(cmakeExecutable, "--build", cmakeBuildDir.absolutePath, "--config", "Release")
    inputs.files(
        jniSourceDir.resolve("CMakeLists.txt"),
        jniSourceDir.resolve("turbojpeg_jni.c"),
        helpersDir.resolve("jpeg_kmp_helpers.c"),
        helpersDir.resolve("jpeg_kmp_helpers.h"),
        helpersDir.resolve("glibc_compat.c"),
    )
    inputs.dir(jpegSourceDir)
    outputs.file(File(nativeOutputDir, libFile))
}

tasks.named<Copy>("processResources") {
    dependsOn(buildJniLibrary)
    // Use the build task's declared outputs (lazily resolved at execution
    // time) instead of the directory provider, which may be snapshotted
    // empty at configuration time.
    from(buildJniLibrary.map { it.outputs.files }) {
        include(libFile)
        into(resourceDir)
    }
}
