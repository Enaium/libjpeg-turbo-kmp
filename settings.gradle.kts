pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenLocal()
        mavenCentral()
    }
}

rootProject.name = "libjpeg-turbo-kmp"

include(":libjpeg-turbo-kmp")

// Per-OS/arch JNI artifacts that bundle the prebuilt libjpeg_jni shared
// library as a classpath resource. NativeLoader extracts the matching one at
// runtime.
listOf(
    "linux-x86_64",
    "linux-aarch64",
    "darwin-x86_64",
    "darwin-aarch64",
    "windows-x86_64",
).forEach { classifier ->
    val name = ":jni-jvm-$classifier"
    include(name)
    project(name).projectDir = file("jni/jvm/$classifier")
}

// Android library packaging the per-ABI libjpeg_jni.so into jniLibs so
// consumers get the native JNI bridge (and libjpeg-turbo) out of the box.
include(":android-jvm")
project(":android-jvm").projectDir = file("jni/android-jvm")

include(":examples:encode")
include(":examples:decode")
include(":examples:transform")
