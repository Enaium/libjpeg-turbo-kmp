# AGENTS.md — project & build guide

Repository facts, build system, publishing and CI for maintainers and coding
agents. User-facing documentation lives in [README.md](README.md).

## Layout

```
libjpeg-turbo-kmp/           the library
  src/commonMain             public API (cn.enaium.jpeg) + expect declarations
  src/jvmMain                JNI declarations, NativeLoader, JVM actuals
  src/nativeMain             cinterop actuals (shared by all native targets)
  src/nativeTest             native tests (shared by all native targets)
  src/wasmJsMain             wasmJs actuals (Drive the Emscripten module via JS)
  src/nativeInterop          cinterop definition (turbojpeg.def)
  native/                    fixed-width C helper wrappers (jpeg_kmp_helpers.*)
                             + CMake wrapper that merges the helper object into
                             a copy of libturbojpeg.a
  wasm/                      libjpeg_kmp_glue.js (Emscripten module <-> Kotlin)
jni/                         JNI bridge (C), CMakeLists.txt
  jvm/<os>-<arch>            per-OS/arch JNI artifact modules
  android-jvm                Android AAR packaging libjpeg_jni.so per ABI
examples/                    standalone KMP examples (encode, decode, transform)
libjpeg-turbo/               libjpeg-turbo submodule (pinned release, unmodified)
```

Three implementations of one common API:

- **JVM / Android** — `jni/turbojpeg_jni.c` calls `jpeg_kmp_*` helpers, which
  call TurboJPEG. `jni/CMakeLists.txt` builds `libjpeg_jni` against a static
  `libturbojpeg.a` built separately from the submodule (libjpeg-turbo forbids
  `add_subdirectory()`). Each JVM/OS/arch artifact ships the shared library as
  a classpath resource; `NativeLoader` extracts and loads the matching one.
  On Android the `android-jvm` AAR puts `libjpeg_jni.so` in `jniLibs` for all
  four ABIs and `NativeLoader` falls back to `System.loadLibrary`.
- **Native** — for each target Gradle builds `libturbojpeg.a`, then runs
  `libjpeg-turbo-kmp/native/CMakeLists.txt` to compile `jpeg_kmp_helpers.c` and
  merge the object into `libturbojpeg-kmp.a`. That archive is embedded into
  the cinterop klib (`turbojpeg.def` + `-staticLibrary`); the klib has no
  dynamic libjpeg-turbo dependency.
- **wasmJs** — libjpeg-turbo is compiled with Emscripten into
  `libjpeg_wasm.js` / `libjpeg_wasm.wasm`; `wasm/libjpeg_kmp_glue.js` exposes
  the `jpeg_kmp_*` helpers as globals and marshals strings / byte arrays /
  64-bit sizes. Module + glue are staged as the `@enaium/libjpeg-turbo-kmp`
  npm package (`build/npm`); the wasmJs klib itself only contains Kotlin.
- **Android JVM** — the `libjpeg-turbo-kmp` Android target reuses
  `src/jvmMain` and depends on the `libjpeg-turbo-kmp-android-jvm` AAR.

## Versioning

`<binding version>-fixed.<pinned libjpeg-turbo release>`, e.g.
`1.0.0-fixed.3.2.2`, in `build.gradle.kts`. The same string is used for Maven
and the npm package. The `libjpeg-turbo` submodule pointer is the exact
upstream tag commit (`3.2.2`); the binding version changes independently.
When bumping the submodule, update:

- `gradle/libs.versions.toml` (`kotlin` / other dependency versions as needed)
- `build.gradle.kts` (`version` suffix)
- `libjpeg-turbo-kmp/native/jpeg_kmp_helpers.h`
  (`JPEG_KMP_TURBOJPEG_VERSION`, `JPEG_KMP_TURBOJPEG_VERSION_NUMBER`)
- `libjpeg-turbo-kmp/src/commonMain/kotlin/cn/enaium/jpeg/Jpeg.kt`
  (`LIBJPEG_TURBO_VERSION`, `LIBJPEG_TURBO_VERSION_NUMBER`)
- `README.md` (version references, if the user-visible release changes)

## Toolchains

| Target | Built on | Requirement |
|---|---|---|
| macOS/iOS/tvOS klibs | macOS | Xcode command line tools, `nasm` (for macosX64) |
| linuxX64 klib | Linux x86_64 | C compiler, CMake, `nasm` |
| linuxArm64 klib | Linux aarch64, or x86_64 with `aarch64-linux-gnu-gcc` + `ar`/`ranlib` | |
| mingwX64 klib | Linux or macOS with `x86_64-w64-mingw32-gcc` + `ar`/`ranlib`, `nasm` | |
| androidNative* klibs | any host with Android NDK | `$ANDROID_HOME/ndk/<ver>` (or `sdk.dir` in `local.properties`), `nasm` for x86 |
| wasmJs | any host with Emscripten SDK | `-Pwasm.emsdk=<emsdk>` or `EMSDK` env (e.g. `$HOME/emsdk`) |
| JVM/Android JNI | matching host (linux x86_64/aarch64, macOS arm64/x86_64 cross, Windows x64 MinGW) | CMake, JDK 21; Windows needs MinGW + `nasm` |
| Android AAR | any host with Android SDK + NDK | NDK toolchain + bundled ninja |

`canBuildNativeTarget()` in `libjpeg-turbo-kmp/build.gradle.kts` gates per-host
native builds; targets that cannot be built on the current host still compile
bindings-only klibs (without the embedded static library) so metadata and
bindings stay resolvable. Cross-toolchains are detected on `PATH`.

## Build & test

```bash
./gradlew :libjpeg-turbo-kmp:jvmTest
./gradlew :libjpeg-turbo-kmp:macosArm64Test        # macOS
./gradlew :libjpeg-turbo-kmp:linuxX64Test          # Linux
./gradlew :libjpeg-turbo-kmp:compileKotlinWasmJs -Pwasm.emsdk="$HOME/emsdk"
./gradlew :libjpeg-turbo-kmp:assembleWasmNpm -Pwasm.emsdk="$HOME/emsdk"

# Android
./gradlew :android-jvm:assembleDebug
./gradlew :libjpeg-turbo-kmp:compileKotlinAndroidNativeArm64 \
          :libjpeg-turbo-kmp:compileKotlinAndroidNativeArm32 \
          :libjpeg-turbo-kmp:compileKotlinAndroidNativeX64 \
          :libjpeg-turbo-kmp:compileKotlinAndroidNativeX86

# Link the Android native test binaries (validates the embedded static lib)
./gradlew :libjpeg-turbo-kmp:linkDebugTestAndroidNativeArm64 \
          :libjpeg-turbo-kmp:linkDebugTestAndroidNativeArm32 \
          :libjpeg-turbo-kmp:linkDebugTestAndroidNativeX64 \
          :libjpeg-turbo-kmp:linkDebugTestAndroidNativeX86
```

## Examples

Each example module is a KMP module supporting every binding target (JVM,
Android, all native targets, wasmJs) with executable binaries for desktop
targets and a browser/Node wasm app.

```bash
# JVM
./gradlew :examples:encode:jvmRun
./gradlew :examples:decode:jvmRun
./gradlew :examples:transform:jvmRun

# Native
./gradlew :examples:encode:runDebugExecutableMacosArm64
./gradlew :examples:encode:runDebugExecutableLinuxX64
./gradlew :examples:encode:linkDebugExecutableMingwX64

# Android compile (KMP Android target)
./gradlew :examples:encode:compileAndroidMain \
          :examples:decode:compileAndroidMain \
          :examples:transform:compileAndroidMain

# wasmJs: stage a self-contained browser/Node app in build/browserApp
./gradlew :examples:encode:copyWebAssets -Pwasm.emsdk="$HOME/emsdk"
node examples/encode/build/browserApp/node-test.mjs
# same for :examples:decode and :examples:transform
```

## Publishing

Maven Central artifacts: metadata + JVM + Apple klibs, the per-OS JNI
artifacts (`libjpeg-turbo-kmp-jni-jvm-{linux,darwin,windows}-{...}`),
linuxX64/linuxArm64/mingwX64 klibs, the four androidNative klibs, the Android
KMP AAR (`libjpeg-turbo-kmp-android`) and the `android-jvm` AAR
(`libjpeg-turbo-kmp-android-jvm`), and the wasmJs klib. npm publishes only
`@enaium/libjpeg-turbo-kmp`.

Local publishing (with signing if `signing.*` Gradle properties are present):

```bash
./gradlew :libjpeg-turbo-kmp:publishToMavenLocal
./gradlew :jni-jvm-darwin-aarch64:publishToMavenLocal   # macOS
./gradlew :android-jvm:publishToMavenLocal              # Android NDK
./gradlew :libjpeg-turbo-kmp:publishWasmJsPublicationToMavenLocal -Pwasm.emsdk="$HOME/emsdk"

# npm package (staged in libjpeg-turbo-kmp/build/npm)
./gradlew :libjpeg-turbo-kmp:assembleWasmNpm -Pwasm.emsdk="$HOME/emsdk"
./gradlew :libjpeg-turbo-kmp:publishWasmNpm -Pnpm.publish.key=<token>
```

Credentials:

- Maven Central: `mavenCentralUsername` / `mavenCentralPassword` (Gradle
  properties or `ORG_GRADLE_PROJECT_*` env vars), signing via
  `signing.keyId`, `signing.secretKeyRingFile`, `signing.password`.
- npm: `npm.publish.key` in `~/.gradle/gradle.properties` (or
  `-Pnpm.publish.key=<token>`). `.npmrc` is written next to the staged package
  and reads `NODE_AUTH_TOKEN`.

## CI

- `.github/workflows/test.yml` (manual) — publishes artifacts to Maven Local
  with signing and runs tests on every platform: macOS (metadata/jvm/Apple
  klibs, darwin JNI, JVM + macosArm64 tests, JVM + native examples), Linux
  (linuxX64/linuxArm64/mingwX64 klibs, linux JNI, JVM + linuxX64 tests,
  examples, MinGW cross-link), Windows (MinGW windows-x86_64 JNI, JVM tests),
  Android (NDK, four androidNative klibs, Android AARs, example Android
  compilation), Web (Emscripten, wasmJs klib, npm package, wasm examples
  headless in Node).
- `.github/workflows/publish.yml` (manual) — publishes to Maven Central only:
  metadata/JVM/Apple klibs + darwin JNI from `macos-latest`, Linux klibs +
  linux JNI from `ubuntu-latest`, Windows JNI from `windows-latest`,
  androidNative klibs + Android AARs from `ubuntu-latest`, wasmJs klib from
  `ubuntu-latest`. npm is **not** published from CI.

Secrets: `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`, `SIGNING_KEY`
(base64 keyring), `SIGNING_KEY_ID`, `SIGNING_PASSWORD`.

## Invariants & gotchas

- The `libjpeg-turbo` submodule is built unmodified; do not patch files inside
  it. libjpeg-turbo's CMake refuses `add_subdirectory()`, so it is always
  configured as a standalone CMake project; downstream builds consume the
  resulting `libturbojpeg.a`.
- `libturbojpeg.a` already contains the libjpeg objects plus bundled
  zlib/libspng (from `turbojpeg-static`), so only that archive is linked; the
  helper object is merged with `ar rcs`. On cross builds the install prefix
  must be an absolute path (`-DCMAKE_INSTALL_PREFIX=...`) or libjpeg-turbo's
  package config step fails on Windows cross-compilation.
- TurboJPEG 3 requires `TJPARAM_QUALITY` and `TJPARAM_SUBSAMP` to be set
  explicitly for lossy compression; `JpegCompressor` sets `75` / `S420` at
  construction. `tj3DecodeYUV8` also requires `TJPARAM_SUBSAMP` on the
  decompressor handle (set in `JpegDecompressor.decodeYuv`).
- Decompression scaling and cropping state live on the handle; reset both on
  every `decompress`/`decompressToYuv` call. `JpegCompressor.compress`,
  `compressFromYuv`, `encodeYuv`, `JpegDecompressor.decodeYuv` validate
  caller buffer sizes/shape in commonMain before crossing into native code.
- `TURBOJPEG_VERSION_NUMBER` only encodes major/minor (`3002000` for 3.2.x);
  the real release version (3.2.2 / 3002002) is defined in
  `jpeg_kmp_helpers.h` and mirrored in `Jpeg.kt`. Keep them in sync.
- JNI: every `external fun` in `libjpeg-turbo-kmp/src/jvmMain/.../Jni.kt` must
  have a matching `Java_cn_enaium_jpeg_Jni_<name>` symbol in
  `jni/turbojpeg_jni.c` with the same arity/types. JNI handles are raw
  `intptr_t` values stored as `Long`.
- Native: Kotlin 2.4's cinterop var types (`LongVarOf`, `CPointerVarOf`, ...)
  need `import kotlinx.cinterop.value` for `.value`; array buffers are pinned
  with `usePinned` / `addressOf(0).reinterpret<UByteVar>()`.
- wasm: the module is linked with `-sWASM_BIGINT=1`; `jpeg_kmp_*` helper
  functions that pass `long long` by value (`decompress_header`,
  `decompress8`, `decompress_to_yuv8`, `transform`, `set_icc_profile`) need
  `BigInt(...)` arguments in `libjpeg_kmp_glue.js`, and `long long` returns
  need `Number(...)`. Emscripten memory growth invalidates cached typed-array
  views, so always access `Module.HEAPU8` / `HEAPU32` fresh after a call.
  `initLibJpegKmp()` must run before the Kotlin/Wasm module executes; the
  wasmJs klib cannot carry the Emscripten output, so the npm package is
  published/shipped alongside it.
- `libjpeg-turbo-kmp`'s `publishToMavenLocal` publishes bindings-only klibs
  for targets that cannot be built on the current host; the publish workflow
  uses per-target publications from the matching runners so published klibs
  always embed the static library. JVM publication depends on the
  `jni-jvm-*` artifacts by coordinates; publish them from the matching jobs.
- Android JNI is built with the NDK from any host; the NDK also ships ninja.
  Do not pass the host JDK's JNI include dirs for Android (`ANDROID_JNI=ON`
  uses the self-contained NDK `jni.h`).
- Linux builds compile `native/glibc_compat.c` into the helper archive (and
  into the JNI `.so`) to provide `__isoc23_sscanf`. libjpeg-turbo built on
  glibc >= 2.38 redirects `sscanf` (jmemmgr.c) to that symbol, which neither
  Kotlin/Native's bundled glibc 2.19 sysroot nor older runtime glibc provide.
- AndroidNative klibs are built against `ANDROID_PLATFORM=android-21` to match
  Kotlin/Native's `*-linux-android21-clang` target sysroot; android-24 emits
  references to `stderr` and `__fread_chk` that do not exist in the API 21
  link. The Android JVM AAR still builds against `android-24` (minSdk 24).
- User-facing facts (platform support, install, API contracts) belong in
  README.md; build/publishing/CI details belong here.
