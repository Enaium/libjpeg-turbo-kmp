# libjpeg-turbo-kmp

[![License](https://img.shields.io/github/license/Enaium/libjpeg-turbo-kmp)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Platforms](https://img.shields.io/badge/platform-JVM%20%7C%20Native%20%7C%20Wasm%20%7C%20Android-6A4C93)]()

Kotlin Multiplatform bindings for [libjpeg-turbo](https://github.com/libjpeg-turbo/libjpeg-turbo)
(the TurboJPEG 3 API). One common API (`cn.enaium.jpeg`) for JVM, Kotlin/Native,
Android and wasmJs, wrapping upstream libjpeg-turbo 3.2.2.

- **Self-contained** — libjpeg-turbo is built from the pinned `libjpeg-turbo`
  submodule and shipped inside the artifacts. No system libjpeg, no
  library-path setup.
- **Native** — the libjpeg-turbo static library (and the fixed-width helper
  wrapper) is embedded in the published klibs, so a consumer binary has no
  dynamic dependency.
- **JVM / Android** — a per-OS/arch `libjpeg-turbo-kmp-jni-jvm-*` artifact (or
  the `libjpeg-turbo-kmp-android-jvm` AAR on Android) carries `libjpeg_jni`;
  `NativeLoader` extracts and loads it automatically.
- **Version scheme** — `<binding version>-fixed.<libjpeg-turbo release>`, e.g.
  `1.0.0-fixed.3.2.2`.

## Supported platforms

| Platform | Targets |
|---|---|
| JVM | `jvm` (Linux x86_64/aarch64, macOS x86_64/arm64, Windows x86_64) |
| macOS | `macosArm64`, `macosX64` |
| Linux | `linuxX64`, `linuxArm64` |
| Windows | `mingwX64` |
| iOS | `iosArm64`, `iosX64`, `iosSimulatorArm64` |
| tvOS | `tvosArm64`, `tvosSimulatorArm64` |
| Android (native) | `androidNativeArm64`, `androidNativeArm32`, `androidNativeX64`, `androidNativeX86` |
| Android (JVM) | `android` (`libjpeg-turbo-kmp-android-jvm` AAR with all four ABIs) |
| Web | `wasmJs` |

## Install

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("cn.enaium.jpeg:libjpeg-turbo-kmp:1.0.0-fixed.3.2.2")
        }
    }
}
```

The JVM variant resolves its `libjpeg-turbo-kmp-jni-jvm-{os}-{arch}` runtime
dependency transitively; the Android variant bundles `libjpeg_jni.so` for
`arm64-v8a`, `armeabi-v7a`, `x86_64` and `x86`; native klibs carry the
libjpeg-turbo static library and its linker options, so the final binary needs
no extra link flags. Keep your Kotlin version in sync with the published klibs
(built with Kotlin 2.4.21) — a different Kotlin/Native version can fail with
`IrLinkageError`.

## Quick start

```kotlin
import cn.enaium.jpeg.DecodedImage
import cn.enaium.jpeg.Jpeg
import cn.enaium.jpeg.PixelFormat
import cn.enaium.jpeg.Subsampling

fun main() {
    println("libjpeg-turbo ${Jpeg.version}")

    val width = 64
    val height = 48
    val rgb = ByteArray(width * height * 3) { index ->
        // your packed RGB pixels here
        (index % 256).toByte()
    }

    val jpeg: ByteArray = Jpeg.compress(
        pixels = rgb,
        width = width,
        height = height,
        pixelFormat = PixelFormat.RGB,
        quality = 85,
        subsampling = Subsampling.S420,
    )

    println(Jpeg.info(jpeg)) // width, height, subsampling, colorspace, precision

    val decoded: DecodedImage = Jpeg.decompress(jpeg, PixelFormat.RGB)
    check(decoded.width == width && decoded.height == height)
    check(decoded.pixels.size == width * height * 3)
}
```

## API overview

All operations live in `cn.enaium.jpeg.Jpeg` (one-shot convenience functions)
and in the reusable `JpegCompressor`, `JpegDecompressor` and `JpegTransformer`
classes (`AutoCloseable`; use `use { }` or `close()`).

### Compression

`Jpeg.compress(...)` accepts packed pixels in any `PixelFormat` (`RGB`, `BGR`,
`RGBX`, `BGRX`, `XBGR`, `XRGB`, `GRAY`, `RGBA`, `BGRA`, `ABGR`, `ARGB`, `CMYK`)
and supports quality, subsampling (`S444`, `S422`, `S420`, `GRAY`, `S440`,
`S411`, `S441`, `S410`, `S24`), colorspace, progressive/arithmetic coding,
Huffman optimization, restart markers, pixel density, memory/image-size limits,
marker copying and an ICC profile.

```kotlin
Jpeg.compress(
    pixels = rgb,
    width = 64,
    height = 48,
    pixelFormat = PixelFormat.RGB,
    quality = 90,
    subsampling = Subsampling.S444,
    progressive = true,
    optimize = true,
    iccProfile = iccBytes,
)
```

`JpegCompressor` exposes the same options as mutable properties (quality,
subsampling, colorSpace, progressive, optimize, arithmetic, lossless,
bottomUp, fastDct, stopOnWarning, restartBlocks, restartRows, xDensity,
yDensity, densityUnits, maxMemory, maxPixels, saveMarkers, iccProfile) and
reuses one TurboJPEG handle across calls. Defaults are quality `75` and
subsampling `S420`. Pixel buffers are validated before entering native code.

### Decompression

```kotlin
val info = Jpeg.info(jpeg) // ImageInfo(width, height, subsampling, colorSpace, precision, lossless)
val image = Jpeg.decompress(
    jpeg = jpeg,
    pixelFormat = PixelFormat.RGB,
    scale = Scale(1, 2),            // supported values from Jpeg.scalingFactors()
    crop = Crop(x = 16, y = 16, width = 32, height = 32),
    fastUpsample = false,
    fastDct = false,
)
```

`Crop` coordinates are relative to the scaled image and must be aligned to the
scaled iMCU size; zero `width`/`height` means "to the image edge". The result
is a `DecodedImage(width, height, pixels, pixelFormat)` with a tight row pitch
(`width * pixelFormat.bytesPerPixel`).

`JpegDecompressor` keeps the last header read (`readHeader(jpeg)`) and resets
scaling/cropping on every `decompress` call, so state does not leak between
images. Its `iccProfile` property returns the ICC profile extracted by
`readHeader` when `saveMarkers` is `2` or `4`; `Jpeg.iccProfile(jpeg)` does
this in one call.

### Lossless transforms

```kotlin
val rotated = Jpeg.transform(jpeg, TransformOperation.ROT90)
val cropped = Jpeg.transform(jpeg, TransformOperation.NONE, crop = Crop(8, 8, 32, 32))
val gray = Jpeg.transform(jpeg, TransformOperation.NONE, options = setOf(TransformOption.GRAY))
val progressive = Jpeg.transform(
    jpeg,
    TransformOperation.ROT180,
    options = setOf(TransformOption.PROGRESSIVE, TransformOption.OPTIMIZE),
)
```

Operations: `NONE`, `HFLIP`, `VFLIP`, `TRANSPOSE`, `TRANSVERSE`, `ROT90`,
`ROT180`, `ROT270`. Options: `PERFECT`, `TRIM`, `CROP`, `GRAY`, `NO_OUTPUT`,
`PROGRESSIVE`, `COPY_NONE`, `ARITHMETIC`, `OPTIMIZE`. Passing a `crop` adds
the `CROP` option automatically. `Transform` bundles operation, options and
crop for `JpegTransformer.transform(jpeg, transform)`.

### Planar YUV

```kotlin
val yuv = Jpeg.encodeYuv(rgb, width, height, PixelFormat.RGB, Subsampling.S420)
val rgb2 = Jpeg.decodeYuv(yuv, width, height, Subsampling.S420)
val jpegFromYuv = Jpeg.compressFromYuv(yuv, width, height, Subsampling.S420)
val yuvFromJpeg = Jpeg.decompressToYuv(jpeg)
```

YUV buffers are unified planar (Y, then U/Cb, then V/Cr) with the requested
row alignment (`align`, default 1). Buffer sizes and plane dimensions are
available from `Jpeg.yuvBufSize(...)`, `Jpeg.yuvPlaneWidth(...)`,
`Jpeg.yuvPlaneHeight(...)` and `Jpeg.yuvPlaneSize(...)`. `Jpeg.jpegBufSize(...)`
returns the worst-case JPEG destination buffer size. `Jpeg.scalingFactors()`
lists the decompression scaling factors supported by libjpeg-turbo.

### Errors

Failed TurboJPEG calls throw `JpegException` with the libjpeg-turbo error
message and `errorCode` (`JpegException.ERROR_WARNING = 0`,
`JpegException.ERROR_FATAL = 1`); `isWarning` / `isFatal` classify it. Invalid
caller arguments (wrong buffer size, non-positive dimensions, invalid pitch,
short YUV buffer) throw `IllegalArgumentException`; use after `close()` throws
`IllegalStateException`.

## Web (wasmJs)

Kotlin/Wasm cannot embed C libraries, so libjpeg-turbo is compiled with
Emscripten into a standalone module that ships in the
`@enaium/libjpeg-turbo-kmp` npm package together with the JS glue.

```bash
npm install @enaium/libjpeg-turbo-kmp
```

```html
<script type="module">
    import { initLibJpegKmp } from '@enaium/libjpeg-turbo-kmp';
    await initLibJpegKmp();          // instantiate libjpeg-turbo
    await import('./app.mjs');       // Kotlin/Wasm module; main() auto-runs
</script>
```

Bundlers resolve the bare specifier; a plain static page can use an import map
(see `examples/*/web/index.html`.) `initLibJpegKmp()` must complete before the
Kotlin/Wasm module executes.

## Platform notes

- **JVM** — `NativeLoader` extracts the matching `libjpeg_jni` for the host
  OS/arch from the classpath and loads it. No `java.library.path` setup is
  needed.
- **Android** — the Android target shares the JNI bridge and depends on the
  `libjpeg-turbo-kmp-android-jvm` AAR, which bundles `libjpeg_jni.so` in
  `jniLibs`; `System.loadLibrary("jpeg_jni")` is used automatically.
- **Native** — call the API directly; the static library is part of the klib.
- **Threading** — TurboJPEG handles are not thread-safe; use one
  compressor/decompressor/transformer per thread or the one-shot `Jpeg`
  functions, which create and destroy a handle per call.
- **Buffer ownership** — the Kotlin API copies to/from `ByteArray`, so no
  native memory is exposed or needs freeing.

## Examples

The `examples/` directory contains standalone KMP modules that support every
target above:

- `examples/encode` — RGB gradient compression with quality, subsampling,
  progressive/optimize and grayscale options.
- `examples/decode` — pixel format conversions, decompression scaling,
  cropping and invalid-input handling.
- `examples/transform` — lossless transforms (rotate/flip/crop/grayscale) and
  planar YUV round trips.

Build/run commands are documented in [AGENTS.md](AGENTS.md).

## License

MIT. The bundled libjpeg-turbo submodule is covered by the IJG License and the
Modified (3-clause) BSD License; see
[libjpeg-turbo/LICENSE.md](libjpeg-turbo/LICENSE.md).
