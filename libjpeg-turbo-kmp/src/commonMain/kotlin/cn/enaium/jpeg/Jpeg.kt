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

package cn.enaium.jpeg

/** Version of the bundled libjpeg-turbo release. */
const val LIBJPEG_TURBO_VERSION: String = "3.2.2"

/** Numeric version of the bundled libjpeg-turbo release (major * 1000000 + minor * 1000 + patch). */
const val LIBJPEG_TURBO_VERSION_NUMBER: Int = 3002002

/** Packed-pixel source/destination image formats (TurboJPEG `TJPF_*`). */
enum class PixelFormat(val value: Int, val bytesPerPixel: Int) {
    RGB(0, 3),
    BGR(1, 3),
    RGBX(2, 4),
    BGRX(3, 4),
    XBGR(4, 4),
    XRGB(5, 4),
    GRAY(6, 1),
    RGBA(7, 4),
    BGRA(8, 4),
    ABGR(9, 4),
    ARGB(10, 4),
    CMYK(11, 4);

    companion object {
        fun fromValue(value: Int): PixelFormat? = entries.firstOrNull { it.value == value }
    }
}

/** Chrominance subsampling levels (TurboJPEG `TJSAMP_*`). */
enum class Subsampling(val value: Int) {
    S444(0),
    S422(1),
    S420(2),
    GRAY(3),
    S440(4),
    S411(5),
    S441(6),
    S410(7),
    S24(8);

    companion object {
        fun fromValue(value: Int): Subsampling? = entries.firstOrNull { it.value == value }
    }
}

/** JPEG colorspaces (TurboJPEG `TJCS_*`). */
enum class ColorSpace(val value: Int) {
    RGB(0),
    YCBCR(1),
    GRAY(2),
    CMYK(3),
    YCCK(4);

    companion object {
        fun fromValue(value: Int): ColorSpace? = entries.firstOrNull { it.value == value }
    }
}

/** Lossless transform operations (TurboJPEG `TJXOP_*`). */
enum class TransformOperation(val value: Int) {
    NONE(0),
    HFLIP(1),
    VFLIP(2),
    TRANSPOSE(3),
    TRANSVERSE(4),
    ROT90(5),
    ROT180(6),
    ROT270(7),
}

/** Lossless transform option flags (TurboJPEG `TJXOPT_*`). */
enum class TransformOption(internal val flag: Int) {
    /** Fail if the transform cannot be performed without leaving partial iMCUs in place. */
    PERFECT(TJXOPT_PERFECT),

    /** Discard partial iMCUs that cannot be transformed. */
    TRIM(TJXOPT_TRIM),

    /** Crop the transformed image to [Transform.crop]. Implied when a crop is set. */
    CROP(TJXOPT_CROP),

    /** Convert the destination image to grayscale. */
    GRAY(TJXOPT_GRAY),

    /** Do not generate a destination image (only useful for custom filters). */
    NO_OUTPUT(TJXOPT_NOOUTPUT),

    /** Generate a progressive JPEG. */
    PROGRESSIVE(TJXOPT_PROGRESSIVE),

    /** Do not copy extra markers from the source image. */
    COPY_NONE(TJXOPT_COPYNONE),

    /** Enable arithmetic entropy coding. */
    ARITHMETIC(TJXOPT_ARITHMETIC),

    /** Optimize Huffman tables. */
    OPTIMIZE(TJXOPT_OPTIMIZE),
}

/** A fractional decompression scaling factor (`num`/`denom`). */
data class Scale(val num: Int, val denom: Int) {
    init {
        require(num > 0 && denom > 0) { "Scale must be positive: $num/$denom" }
    }

    /** Equivalent of TurboJPEG's `TJSCALED(dimension, scale)` (ceiling division). */
    fun scaleDimension(dimension: Int): Int = (dimension * num + denom - 1) / denom

    companion object {
        val UNSCALED: Scale = Scale(1, 1)
    }
}

/**
 * A cropping region in pixels.
 *
 * For [JpegDecompressor.decompress] the coordinates are relative to the scaled
 * image and `x`/`y` must be evenly divisible by the scaled iMCU size. For
 * [Transform] the coordinates are relative to the transformed image and must
 * be evenly divisible by its iMCU size. A zero [width] or [height] means "to
 * the edge of the image".
 */
data class Crop(val x: Int, val y: Int, val width: Int = 0, val height: Int = 0) {
    init {
        require(x >= 0 && y >= 0 && width >= 0 && height >= 0) {
            "Crop values must be non-negative: $x,$y ${width}x$height"
        }
    }
}

/** Metadata read from a JPEG header. */
data class ImageInfo(
    val width: Int,
    val height: Int,
    val subsampling: Subsampling?,
    val colorSpace: ColorSpace?,
    val precision: Int,
    val lossless: Boolean,
)

/** A decoded packed-pixel image. */
class DecodedImage(
    val width: Int,
    val height: Int,
    val pixels: ByteArray,
    val pixelFormat: PixelFormat,
) {
    val bytesPerRow: Int get() = width * pixelFormat.bytesPerPixel

    override fun toString(): String =
        "DecodedImage(${width}x$height, $pixelFormat, ${pixels.size} bytes)"
}

/** Parameters for a lossless JPEG transform. */
data class Transform(
    val operation: TransformOperation = TransformOperation.NONE,
    val options: Set<TransformOption> = emptySet(),
    val crop: Crop? = null,
)

/** Error reported by the underlying TurboJPEG instance. */
class JpegException(val errorCode: Int, message: String) : Exception(message) {
    /** True if this was a non-fatal warning reported by libjpeg-turbo. */
    val isWarning: Boolean get() = errorCode == ERROR_WARNING

    /** True if this was a fatal error (or the operation failed outside a handle). */
    val isFatal: Boolean get() = errorCode != ERROR_WARNING

    companion object {
        const val ERROR_WARNING: Int = TJERR_WARNING
        const val ERROR_FATAL: Int = TJERR_FATAL
    }
}

private fun TurboJpegHandle.require(ok: Boolean) {
    if (!ok) throw JpegException(lastErrorCode, lastError)
}

private fun TurboJpegHandle.requireBytes(bytes: ByteArray?): ByteArray =
    bytes ?: throw JpegException(lastErrorCode, lastError)

internal fun validatePixels(
    pixels: ByteArray,
    width: Int,
    height: Int,
    pixelFormat: PixelFormat,
    pitch: Int,
) {
    require(width > 0 && height > 0) { "Image dimensions must be positive: ${width}x$height" }
    val minPitch = width.toLong() * pixelFormat.bytesPerPixel
    require(pitch.toLong() >= minPitch) {
        "pitch ($pitch) must be at least $minPitch for $pixelFormat"
    }
    val required = pitch.toLong() * height
    require(pixels.size.toLong() >= required) {
        "Pixel buffer too small: expected at least $required bytes, got ${pixels.size}"
    }
}

internal fun requireIntSize(size: Long, what: String): Int {
    if (size <= 0L || size > Int.MAX_VALUE.toLong()) {
        throw JpegException(TJERR_FATAL, "$what is out of range: $size")
    }
    return size.toInt()
}

private fun intToSubsampling(value: Int): Subsampling? =
    if (value >= 0) Subsampling.fromValue(value) else null

private fun intToColorSpace(value: Int): ColorSpace? =
    if (value >= 0) ColorSpace.fromValue(value) else null

/**
 * A reusable TurboJPEG compression instance.
 *
 * The instance starts with quality 75 and 4:2:0 subsampling. All other
 * parameters keep the libjpeg-turbo defaults. Use [Jpeg.compress] for a
 * one-shot operation.
 */
class JpegCompressor : AutoCloseable {
    private val handle = TurboJpegHandle(TJINIT_COMPRESS)

    var quality: Int
        get() = handle.getParam(TJPARAM_QUALITY)
        set(value) = handle.require(handle.setParam(TJPARAM_QUALITY, value))

    var subsampling: Subsampling
        get() = intToSubsampling(handle.getParam(TJPARAM_SUBSAMP)) ?: Subsampling.S420
        set(value) = handle.require(handle.setParam(TJPARAM_SUBSAMP, value.value))

    /** Target colorspace, or null to pick it automatically from subsampling and pixel format. */
    var colorSpace: ColorSpace?
        get() = intToColorSpace(handle.getParam(TJPARAM_COLORSPACE))
        set(value) = handle.require(handle.setParam(TJPARAM_COLORSPACE, value?.value ?: -1))

    var progressive: Boolean
        get() = handle.getParam(TJPARAM_PROGRESSIVE) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_PROGRESSIVE, if (value) 1 else 0))

    var optimize: Boolean
        get() = handle.getParam(TJPARAM_OPTIMIZE) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_OPTIMIZE, if (value) 1 else 0))

    var arithmetic: Boolean
        get() = handle.getParam(TJPARAM_ARITHMETIC) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_ARITHMETIC, if (value) 1 else 0))

    var lossless: Boolean
        get() = handle.getParam(TJPARAM_LOSSLESS) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_LOSSLESS, if (value) 1 else 0))

    var bottomUp: Boolean
        get() = handle.getParam(TJPARAM_BOTTOMUP) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_BOTTOMUP, if (value) 1 else 0))

    var fastDct: Boolean
        get() = handle.getParam(TJPARAM_FASTDCT) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_FASTDCT, if (value) 1 else 0))

    var stopOnWarning: Boolean
        get() = handle.getParam(TJPARAM_STOPONWARNING) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_STOPONWARNING, if (value) 1 else 0))

    var restartBlocks: Int
        get() = handle.getParam(TJPARAM_RESTARTBLOCKS)
        set(value) = handle.require(handle.setParam(TJPARAM_RESTARTBLOCKS, value))

    var restartRows: Int
        get() = handle.getParam(TJPARAM_RESTARTROWS)
        set(value) = handle.require(handle.setParam(TJPARAM_RESTARTROWS, value))

    var xDensity: Int
        get() = handle.getParam(TJPARAM_XDENSITY)
        set(value) = handle.require(handle.setParam(TJPARAM_XDENSITY, value))

    var yDensity: Int
        get() = handle.getParam(TJPARAM_YDENSITY)
        set(value) = handle.require(handle.setParam(TJPARAM_YDENSITY, value))

    var densityUnits: Int
        get() = handle.getParam(TJPARAM_DENSITYUNITS)
        set(value) = handle.require(handle.setParam(TJPARAM_DENSITYUNITS, value))

    var maxMemory: Int
        get() = handle.getParam(TJPARAM_MAXMEMORY)
        set(value) = handle.require(handle.setParam(TJPARAM_MAXMEMORY, value))

    var maxPixels: Int
        get() = handle.getParam(TJPARAM_MAXPIXELS)
        set(value) = handle.require(handle.setParam(TJPARAM_MAXPIXELS, value))

    /** ICC profile embedded in images generated by this instance. */
    var iccProfile: ByteArray?
        get() = handle.getICCProfile()
        set(value) = handle.require(handle.setICCProfile(value))

    init {
        quality = 75
        subsampling = Subsampling.S420
    }

    /** Compresses packed pixels into a JPEG image. */
    fun compress(
        pixels: ByteArray,
        width: Int,
        height: Int,
        pixelFormat: PixelFormat = PixelFormat.RGB,
        pitch: Int = width * pixelFormat.bytesPerPixel,
    ): ByteArray {
        validatePixels(pixels, width, height, pixelFormat, pitch)
        return handle.requireBytes(
            handle.compress8(pixels, width, pitch, height, pixelFormat.value),
        )
    }

    /** Compresses a unified planar YUV image into a JPEG image. */
    fun compressFromYuv(
        yuv: ByteArray,
        width: Int,
        height: Int,
        subsampling: Subsampling = Subsampling.S420,
        align: Int = 1,
    ): ByteArray {
        require(width > 0 && height > 0) { "Image dimensions must be positive: ${width}x$height" }
        val expected = tjYUVBufSize(width, align, height, subsampling.value)
        require(expected > 0) { "Invalid YUV parameters: ${width}x$height align=$align $subsampling" }
        require(yuv.size.toLong() >= expected) {
            "YUV buffer too small: expected at least $expected bytes, got ${yuv.size}"
        }
        this.subsampling = subsampling
        return handle.requireBytes(
            handle.compressFromYUV8(yuv, width, align, height, subsampling.value),
        )
    }

    /** Encodes packed pixels into a unified planar YUV image. */
    fun encodeYuv(
        pixels: ByteArray,
        width: Int,
        height: Int,
        pixelFormat: PixelFormat = PixelFormat.RGB,
        subsampling: Subsampling = Subsampling.S420,
        pitch: Int = width * pixelFormat.bytesPerPixel,
        align: Int = 1,
    ): ByteArray {
        validatePixels(pixels, width, height, pixelFormat, pitch)
        this.subsampling = subsampling
        val size = requireIntSize(
            tjYUVBufSize(width, align, height, subsampling.value),
            "YUV buffer size",
        )
        val dst = ByteArray(size)
        handle.require(
            handle.encodeYUV8(pixels, width, pitch, height, pixelFormat.value, dst, align),
        )
        return dst
    }

    override fun close() = handle.destroy()
}

/**
 * A reusable TurboJPEG decompression instance.
 *
 * Use [Jpeg.decompress] for a one-shot operation. A decompressor instance
 * keeps the last header read in [readHeader]; [decompress] resets scaling and
 * cropping on every call, so previous calls do not leak state.
 */
class JpegDecompressor : AutoCloseable {
    private val handle = TurboJpegHandle(TJINIT_DECOMPRESS)

    var fastUpsample: Boolean
        get() = handle.getParam(TJPARAM_FASTUPSAMPLE) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_FASTUPSAMPLE, if (value) 1 else 0))

    var fastDct: Boolean
        get() = handle.getParam(TJPARAM_FASTDCT) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_FASTDCT, if (value) 1 else 0))

    var bottomUp: Boolean
        get() = handle.getParam(TJPARAM_BOTTOMUP) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_BOTTOMUP, if (value) 1 else 0))

    var stopOnWarning: Boolean
        get() = handle.getParam(TJPARAM_STOPONWARNING) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_STOPONWARNING, if (value) 1 else 0))

    var maxMemory: Int
        get() = handle.getParam(TJPARAM_MAXMEMORY)
        set(value) = handle.require(handle.setParam(TJPARAM_MAXMEMORY, value))

    var maxPixels: Int
        get() = handle.getParam(TJPARAM_MAXPIXELS)
        set(value) = handle.require(handle.setParam(TJPARAM_MAXPIXELS, value))

    /** 0 = no extra markers, 1 = comments only, 2 = all, 3 = all except ICC, 4 = ICC only. */
    var saveMarkers: Int
        get() = handle.getParam(TJPARAM_SAVEMARKERS)
        set(value) = handle.require(handle.setParam(TJPARAM_SAVEMARKERS, value))

    /**
     * Reads the JPEG header and returns its metadata. When [saveMarkers] is
     * 2 or 4 this also extracts the ICC profile, available from [iccProfile].
     */
    fun readHeader(jpeg: ByteArray): ImageInfo {
        handle.require(handle.decompressHeader(jpeg))
        return ImageInfo(
            width = handle.getParam(TJPARAM_JPEGWIDTH),
            height = handle.getParam(TJPARAM_JPEGHEIGHT),
            subsampling = intToSubsampling(handle.getParam(TJPARAM_SUBSAMP)),
            colorSpace = intToColorSpace(handle.getParam(TJPARAM_COLORSPACE)),
            precision = handle.getParam(TJPARAM_PRECISION),
            lossless = handle.getParam(TJPARAM_LOSSLESS) != 0,
        )
    }

    /** Extracts the ICC profile from the image passed to the last [readHeader]. */
    val iccProfile: ByteArray? get() = handle.getICCProfile()

    /**
     * Decompresses [jpeg] into a packed-pixel image.
     *
     * [scale] must be one of [Jpeg.scalingFactors]; [crop] is relative to the
     * scaled image. The returned pixel buffer has a tight row pitch.
     */
    fun decompress(
        jpeg: ByteArray,
        pixelFormat: PixelFormat = PixelFormat.RGB,
        scale: Scale? = null,
        crop: Crop? = null,
    ): DecodedImage {
        val factor = scale ?: Scale.UNSCALED
        handle.require(handle.setScalingFactor(factor.num, factor.denom))
        val info = readHeader(jpeg)
        val scaledWidth = factor.scaleDimension(info.width)
        val scaledHeight = factor.scaleDimension(info.height)

        val outWidth = if (crop != null && crop.width != 0) crop.width else scaledWidth - (crop?.x ?: 0)
        val outHeight = if (crop != null && crop.height != 0) crop.height else scaledHeight - (crop?.y ?: 0)
        if (outWidth <= 0 || outHeight <= 0) {
            throw JpegException(TJERR_FATAL, "Invalid destination size ${outWidth}x$outHeight")
        }

        handle.require(
            handle.setCroppingRegion(
                crop?.x ?: 0,
                crop?.y ?: 0,
                crop?.width ?: 0,
                crop?.height ?: 0,
            ),
        )

        val pitch = outWidth * pixelFormat.bytesPerPixel
        val size = outWidth.toLong() * outHeight * pixelFormat.bytesPerPixel
        val dst = ByteArray(requireIntSize(size, "Destination buffer size"))
        handle.require(handle.decompress8(jpeg, dst, pitch, pixelFormat.value))
        return DecodedImage(outWidth, outHeight, dst, pixelFormat)
    }

    /**
     * Decompresses a lossy JPEG image to a unified planar YUV image with the
     * image's own subsampling level. Use [Jpeg.yuvBufSize] (or the returned
     * size) to inspect the buffer layout.
     */
    fun decompressToYuv(
        jpeg: ByteArray,
        align: Int = 1,
        scale: Scale? = null,
    ): ByteArray {
        val factor = scale ?: Scale.UNSCALED
        handle.require(handle.setScalingFactor(factor.num, factor.denom))
        val info = readHeader(jpeg)
        val scaledWidth = factor.scaleDimension(info.width)
        val scaledHeight = factor.scaleDimension(info.height)
        val subsampling = info.subsampling ?: Subsampling.S444
        val size = requireIntSize(
            tjYUVBufSize(scaledWidth, align, scaledHeight, subsampling.value),
            "YUV buffer size",
        )
        handle.require(handle.setCroppingRegion(0, 0, 0, 0))
        val dst = ByteArray(size)
        handle.require(handle.decompressToYUV8(jpeg, dst, align))
        return dst
    }

    /** Decodes a unified planar YUV image into packed pixels. */
    fun decodeYuv(
        yuv: ByteArray,
        width: Int,
        height: Int,
        subsampling: Subsampling,
        pixelFormat: PixelFormat = PixelFormat.RGB,
        align: Int = 1,
        pitch: Int = width * pixelFormat.bytesPerPixel,
    ): ByteArray {
        require(width > 0 && height > 0) { "Image dimensions must be positive: ${width}x$height" }
        val minPitch = width.toLong() * pixelFormat.bytesPerPixel
        require(pitch.toLong() >= minPitch) {
            "pitch ($pitch) must be at least $minPitch for $pixelFormat"
        }
        val expected = tjYUVBufSize(width, align, height, subsampling.value)
        require(expected > 0) { "Invalid YUV parameters: ${width}x$height align=$align $subsampling" }
        require(yuv.size.toLong() >= expected) {
            "YUV buffer too small: expected at least $expected bytes, got ${yuv.size}"
        }
        val dst = ByteArray(requireIntSize(pitch.toLong() * height, "Decoded buffer size"))
        handle.require(handle.setParam(TJPARAM_SUBSAMP, subsampling.value))
        handle.require(
            handle.decodeYUV8(
                yuv,
                width,
                align,
                height,
                subsampling.value,
                dst,
                pitch,
                pixelFormat.value,
            ),
        )
        return dst
    }

    override fun close() = handle.destroy()
}

/** A reusable TurboJPEG lossless transformation instance. */
class JpegTransformer : AutoCloseable {
    private val handle = TurboJpegHandle(TJINIT_TRANSFORM)

    var stopOnWarning: Boolean
        get() = handle.getParam(TJPARAM_STOPONWARNING) != 0
        set(value) = handle.require(handle.setParam(TJPARAM_STOPONWARNING, if (value) 1 else 0))

    var maxMemory: Int
        get() = handle.getParam(TJPARAM_MAXMEMORY)
        set(value) = handle.require(handle.setParam(TJPARAM_MAXMEMORY, value))

    var maxPixels: Int
        get() = handle.getParam(TJPARAM_MAXPIXELS)
        set(value) = handle.require(handle.setParam(TJPARAM_MAXPIXELS, value))

    var saveMarkers: Int
        get() = handle.getParam(TJPARAM_SAVEMARKERS)
        set(value) = handle.require(handle.setParam(TJPARAM_SAVEMARKERS, value))

    /** Losslessly transforms [jpeg] according to [transform]. */
    fun transform(jpeg: ByteArray, transform: Transform): ByteArray {
        var options = transform.options.fold(0) { acc, option -> acc or option.flag }
        val crop = transform.crop
        if (crop != null) options = options or TJXOPT_CROP
        return handle.requireBytes(
            handle.transform(
                jpeg,
                crop?.x ?: 0,
                crop?.y ?: 0,
                crop?.width ?: 0,
                crop?.height ?: 0,
                transform.operation.value,
                options,
            ),
        )
    }

    override fun close() = handle.destroy()
}

/**
 * One-shot TurboJPEG operations plus instance factories.
 *
 * For repeated operations reuse [JpegCompressor], [JpegDecompressor] or
 * [JpegTransformer] instead.
 */
object Jpeg {
    /** Version string of the bundled libjpeg-turbo (e.g. `3.2.2`). */
    val version: String get() = tjVersionString()

    /** Numeric version of the bundled libjpeg-turbo (e.g. 3002000). */
    val versionNumber: Int get() = tjVersionNumber()

    /** Supported decompression scaling factors, in ascending order of size. */
    fun scalingFactors(): List<Scale> = tjScalingFactors()

    /** Maximum destination JPEG buffer size in bytes for the given parameters. */
    fun jpegBufSize(width: Int, height: Int, subsampling: Subsampling = Subsampling.S420): Long =
        tjJPEGBufSize(width, height, subsampling.value)

    /** Unified planar YUV buffer size in bytes for the given parameters. */
    fun yuvBufSize(
        width: Int,
        height: Int,
        subsampling: Subsampling = Subsampling.S420,
        align: Int = 1,
    ): Long = tjYUVBufSize(width, align, height, subsampling.value)

    /** Width in pixels of a YUV plane (0 = Y, 1 = U/Cb, 2 = V/Cr). */
    fun yuvPlaneWidth(componentId: Int, width: Int, subsampling: Subsampling): Int =
        tjYUVPlaneWidth(componentId, width, subsampling.value)

    /** Height in pixels of a YUV plane (0 = Y, 1 = U/Cb, 2 = V/Cr). */
    fun yuvPlaneHeight(componentId: Int, height: Int, subsampling: Subsampling): Int =
        tjYUVPlaneHeight(componentId, height, subsampling.value)

    /** Size in bytes of a YUV plane; stride 0 means the plane width. */
    fun yuvPlaneSize(
        componentId: Int,
        width: Int,
        stride: Int,
        height: Int,
        subsampling: Subsampling,
    ): Long = tjYUVPlaneSize(componentId, width, stride, height, subsampling.value)

    /** Reads metadata from a JPEG header without decoding pixels. */
    fun info(jpeg: ByteArray): ImageInfo = JpegDecompressor().use { it.readHeader(jpeg) }

    /** Extracts the ICC profile embedded in [jpeg], or null when there is none. */
    fun iccProfile(jpeg: ByteArray): ByteArray? = JpegDecompressor().use {
        it.saveMarkers = 2
        it.readHeader(jpeg)
        it.iccProfile
    }

    /** Compresses packed pixels into a JPEG image. */
    fun compress(
        pixels: ByteArray,
        width: Int,
        height: Int,
        pixelFormat: PixelFormat = PixelFormat.RGB,
        pitch: Int = width * pixelFormat.bytesPerPixel,
        quality: Int = 75,
        subsampling: Subsampling = Subsampling.S420,
        colorSpace: ColorSpace? = null,
        progressive: Boolean = false,
        optimize: Boolean = false,
        arithmetic: Boolean = false,
        restartBlocks: Int = 0,
        restartRows: Int = 0,
        xDensity: Int? = null,
        yDensity: Int? = null,
        densityUnits: Int? = null,
        maxMemory: Int? = null,
        maxPixels: Int? = null,
        iccProfile: ByteArray? = null,
    ): ByteArray = JpegCompressor().use { compressor ->
        compressor.quality = quality
        compressor.subsampling = subsampling
        if (colorSpace != null) compressor.colorSpace = colorSpace
        compressor.progressive = progressive
        compressor.optimize = optimize
        compressor.arithmetic = arithmetic
        if (restartBlocks != 0) compressor.restartBlocks = restartBlocks
        if (restartRows != 0) compressor.restartRows = restartRows
        if (xDensity != null) compressor.xDensity = xDensity
        if (yDensity != null) compressor.yDensity = yDensity
        if (densityUnits != null) compressor.densityUnits = densityUnits
        if (maxMemory != null) compressor.maxMemory = maxMemory
        if (maxPixels != null) compressor.maxPixels = maxPixels
        if (iccProfile != null) compressor.iccProfile = iccProfile
        compressor.compress(pixels, width, height, pixelFormat, pitch)
    }

    /** Compresses a unified planar YUV image into a JPEG image. */
    fun compressFromYuv(
        yuv: ByteArray,
        width: Int,
        height: Int,
        subsampling: Subsampling = Subsampling.S420,
        align: Int = 1,
        quality: Int = 75,
        progressive: Boolean = false,
        optimize: Boolean = false,
        arithmetic: Boolean = false,
    ): ByteArray = JpegCompressor().use { compressor ->
        compressor.quality = quality
        compressor.progressive = progressive
        compressor.optimize = optimize
        compressor.arithmetic = arithmetic
        compressor.compressFromYuv(yuv, width, height, subsampling, align)
    }

    /** Encodes packed pixels into a unified planar YUV image. */
    fun encodeYuv(
        pixels: ByteArray,
        width: Int,
        height: Int,
        pixelFormat: PixelFormat = PixelFormat.RGB,
        subsampling: Subsampling = Subsampling.S420,
        pitch: Int = width * pixelFormat.bytesPerPixel,
        align: Int = 1,
    ): ByteArray = JpegCompressor().use {
        it.encodeYuv(pixels, width, height, pixelFormat, subsampling, pitch, align)
    }

    /** Decodes a unified planar YUV image into packed pixels. */
    fun decodeYuv(
        yuv: ByteArray,
        width: Int,
        height: Int,
        subsampling: Subsampling,
        pixelFormat: PixelFormat = PixelFormat.RGB,
        align: Int = 1,
        pitch: Int = width * pixelFormat.bytesPerPixel,
    ): ByteArray = JpegDecompressor().use {
        it.decodeYuv(yuv, width, height, subsampling, pixelFormat, align, pitch)
    }

    /** Decompresses a JPEG image into packed pixels. */
    fun decompress(
        jpeg: ByteArray,
        pixelFormat: PixelFormat = PixelFormat.RGB,
        scale: Scale? = null,
        crop: Crop? = null,
        fastUpsample: Boolean = false,
        fastDct: Boolean = false,
        bottomUp: Boolean = false,
        stopOnWarning: Boolean = false,
        maxMemory: Int? = null,
        maxPixels: Int? = null,
    ): DecodedImage = JpegDecompressor().use { decompressor ->
        decompressor.fastUpsample = fastUpsample
        decompressor.fastDct = fastDct
        decompressor.bottomUp = bottomUp
        decompressor.stopOnWarning = stopOnWarning
        if (maxMemory != null) decompressor.maxMemory = maxMemory
        if (maxPixels != null) decompressor.maxPixels = maxPixels
        decompressor.decompress(jpeg, pixelFormat, scale, crop)
    }

    /** Decompresses a lossy JPEG image to a unified planar YUV image. */
    fun decompressToYuv(
        jpeg: ByteArray,
        align: Int = 1,
        scale: Scale? = null,
    ): ByteArray = JpegDecompressor().use { it.decompressToYuv(jpeg, align, scale) }

    /** Losslessly transforms a JPEG image. */
    fun transform(jpeg: ByteArray, transform: Transform): ByteArray =
        JpegTransformer().use { it.transform(jpeg, transform) }

    /** Losslessly transforms a JPEG image with a single operation. */
    fun transform(
        jpeg: ByteArray,
        operation: TransformOperation,
        options: Set<TransformOption> = emptySet(),
        crop: Crop? = null,
    ): ByteArray = transform(jpeg, Transform(operation, options, crop))
}
