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

// TurboJPEG 3.2.2 enum values (src/turbojpeg.h). Kept numeric so the same
// values can be passed to JNI, cinterop and the Emscripten glue unchanged.

internal const val TJINIT_COMPRESS = 0
internal const val TJINIT_DECOMPRESS = 1
internal const val TJINIT_TRANSFORM = 2

internal const val TJPARAM_STOPONWARNING = 0
internal const val TJPARAM_BOTTOMUP = 1
internal const val TJPARAM_NOREALLOC = 2
internal const val TJPARAM_QUALITY = 3
internal const val TJPARAM_SUBSAMP = 4
internal const val TJPARAM_JPEGWIDTH = 5
internal const val TJPARAM_JPEGHEIGHT = 6
internal const val TJPARAM_PRECISION = 7
internal const val TJPARAM_COLORSPACE = 8
internal const val TJPARAM_FASTUPSAMPLE = 9
internal const val TJPARAM_FASTDCT = 10
internal const val TJPARAM_OPTIMIZE = 11
internal const val TJPARAM_PROGRESSIVE = 12
internal const val TJPARAM_SCANLIMIT = 13
internal const val TJPARAM_ARITHMETIC = 14
internal const val TJPARAM_LOSSLESS = 15
internal const val TJPARAM_LOSSLESSPSV = 16
internal const val TJPARAM_LOSSLESSPT = 17
internal const val TJPARAM_RESTARTBLOCKS = 18
internal const val TJPARAM_RESTARTROWS = 19
internal const val TJPARAM_XDENSITY = 20
internal const val TJPARAM_YDENSITY = 21
internal const val TJPARAM_DENSITYUNITS = 22
internal const val TJPARAM_MAXMEMORY = 23
internal const val TJPARAM_MAXPIXELS = 24
internal const val TJPARAM_SAVEMARKERS = 25

internal const val TJXOPT_PERFECT = 1 shl 0
internal const val TJXOPT_TRIM = 1 shl 1
internal const val TJXOPT_CROP = 1 shl 2
internal const val TJXOPT_GRAY = 1 shl 3
internal const val TJXOPT_NOOUTPUT = 1 shl 4
internal const val TJXOPT_PROGRESSIVE = 1 shl 5
internal const val TJXOPT_COPYNONE = 1 shl 6
internal const val TJXOPT_ARITHMETIC = 1 shl 7
internal const val TJXOPT_OPTIMIZE = 1 shl 8

internal const val TJERR_WARNING = 0
internal const val TJERR_FATAL = 1

/**
 * Platform bridge to a TurboJPEG instance handle.
 *
 * The public API in [Jpeg], [JpegCompressor], [JpegDecompressor] and
 * [JpegTransformer] is implemented once in commonMain on top of this class.
 */
internal expect class TurboJpegHandle(initType: Int) {
    val lastError: String
    val lastErrorCode: Int

    fun destroy()

    fun setParam(param: Int, value: Int): Boolean
    fun getParam(param: Int): Int

    fun setICCProfile(profile: ByteArray?): Boolean
    fun getICCProfile(): ByteArray?

    fun compress8(src: ByteArray, width: Int, pitch: Int, height: Int, pixelFormat: Int): ByteArray?
    fun compressFromYUV8(
        src: ByteArray,
        width: Int,
        align: Int,
        height: Int,
        subsampling: Int,
    ): ByteArray?

    fun decompressHeader(jpeg: ByteArray): Boolean
    fun decompress8(jpeg: ByteArray, dst: ByteArray, pitch: Int, pixelFormat: Int): Boolean
    fun decompressToYUV8(jpeg: ByteArray, dst: ByteArray, align: Int): Boolean

    fun encodeYUV8(
        src: ByteArray,
        width: Int,
        pitch: Int,
        height: Int,
        pixelFormat: Int,
        dst: ByteArray,
        align: Int,
    ): Boolean

    fun decodeYUV8(
        src: ByteArray,
        width: Int,
        align: Int,
        height: Int,
        subsampling: Int,
        dst: ByteArray,
        pitch: Int,
        pixelFormat: Int,
    ): Boolean

    fun setScalingFactor(num: Int, denom: Int): Boolean
    fun setCroppingRegion(x: Int, y: Int, width: Int, height: Int): Boolean

    fun transform(
        jpeg: ByteArray,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        op: Int,
        options: Int,
    ): ByteArray?
}

internal expect fun tjVersionString(): String
internal expect fun tjVersionNumber(): Int
internal expect fun tjJPEGBufSize(width: Int, height: Int, subsampling: Int): Long
internal expect fun tjYUVBufSize(width: Int, align: Int, height: Int, subsampling: Int): Long
internal expect fun tjYUVPlaneSize(
    componentId: Int,
    width: Int,
    stride: Int,
    height: Int,
    subsampling: Int,
): Long

internal expect fun tjYUVPlaneWidth(componentId: Int, width: Int, subsampling: Int): Int
internal expect fun tjYUVPlaneHeight(componentId: Int, height: Int, subsampling: Int): Int
internal expect fun tjScalingFactors(): List<Scale>
