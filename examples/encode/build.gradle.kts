import org.gradle.internal.os.OperatingSystem
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    android {
        namespace = "cn.enaium.jpeg.example.encode"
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

    macosArm64 {
        binaries.executable()
    }
    macosX64 {
        binaries.executable()
    }
    linuxX64 {
        binaries.executable()
    }
    linuxArm64 {
        binaries.executable()
    }
    mingwX64 {
        binaries.executable()
    }

    iosArm64()
    iosX64()
    iosSimulatorArm64()
    tvosArm64()
    tvosSimulatorArm64()

    androidNativeArm64()
    androidNativeArm32()
    androidNativeX64()
    androidNativeX86()

    wasmJs {
        binaries.executable()
        browser()
    }

    val nativeTargets = targets.withType<KotlinNativeTarget>()
    sourceSets {
        val commonMainSourceSet = getByName("commonMain")
        commonMainSourceSet.dependencies {
            implementation(project(":libjpeg-turbo-kmp"))
        }
        val nativeMain = create("nativeMain") {
            dependsOn(commonMainSourceSet)
        }
        nativeTargets.configureEach {
            compilations.getByName("main").defaultSourceSet.dependsOn(nativeMain)
        }

        jvm {
            mainRun {
                mainClass = "cn.enaium.jpeg.example.encode.Main_jvmKt"
            }
        }
    }
}

// ==================== web assets ====================
// Stages a self-contained static app (and a Node harness) in build/browserApp:
//   index.html, node-test.mjs, the Kotlin/Wasm executable output, and the
//   @enaium/libjpeg-turbo-kmp npm package staged by :libjpeg-turbo-kmp.

val libProject = project(":libjpeg-turbo-kmp")
val kotlinWasmOutput = layout.buildDirectory.dir("compileSync/wasmJs/main/developmentExecutable/kotlin").get().asFile

val copyWebAssets = tasks.register<Copy>("copyWebAssets") {
    group = "build"
    description = "Stages the browser/Node wasm app in build/browserApp."
    dependsOn("compileDevelopmentExecutableKotlinWasmJs")
    dependsOn(libProject.tasks.named("assembleWasmNpm"))
    from("web") {
        include("**")
    }
    from(libProject.layout.buildDirectory.dir("npm")) {
        into("node_modules/@enaium/libjpeg-turbo-kmp")
    }
    from(kotlinWasmOutput) {
        include("**")
    }
    into(layout.buildDirectory.dir("browserApp"))
}

tasks.withType<JavaExec>().configureEach {
    if (OperatingSystem.current().isMacOsX && name == "jvmRun") {
        jvmArgs("--enable-native-access=ALL-UNNAMED")
    }
}
