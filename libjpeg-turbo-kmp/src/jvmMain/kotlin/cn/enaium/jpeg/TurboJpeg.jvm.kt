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

internal actual class TurboJpegHandle actual constructor(initType: Int) {
    private var handle: Long = Jni.nativeInit(initType)

    init {
        if (handle == 0L) {
            throw JpegException(TJERR_FATAL, "Failed to initialize TurboJPEG instance")
        }
    }

    private fun requireHandle(): Long {
        check(handle != 0L) { "TurboJPEG handle is closed" }
        return handle
    }

    actual val lastError: String
        get() = Jni.nativeErrorString(requireHandle())

    actual val lastErrorCode: Int
        get() = Jni.nativeErrorCode(requireHandle())

    actual fun destroy() {
        val h = handle
        if (h != 0L) {
            handle = 0L
            Jni.nativeDestroy(h)
        }
    }

    actual fun setParam(param: Int, value: Int): Boolean =
        Jni.nativeSet(requireHandle(), param, value)

    actual fun getParam(param: Int): Int = Jni.nativeGet(requireHandle(), param)

    actual fun setICCProfile(profile: ByteArray?): Boolean =
        Jni.nativeSetICCProfile(requireHandle(), profile)

    actual fun getICCProfile(): ByteArray? = Jni.nativeGetICCProfile(requireHandle())

    actual fun compress8(
        src: ByteArray,
        width: Int,
        pitch: Int,
        height: Int,
        pixelFormat: Int,
    ): ByteArray? = Jni.nativeCompress8(requireHandle(), src, width, pitch, height, pixelFormat)

    actual fun compressFromYUV8(
        src: ByteArray,
        width: Int,
        align: Int,
        height: Int,
        subsampling: Int,
    ): ByteArray? =
        Jni.nativeCompressFromYUV8(requireHandle(), src, width, align, height, subsampling)

    actual fun decompressHeader(jpeg: ByteArray): Boolean =
        Jni.nativeDecompressHeader(requireHandle(), jpeg)

    actual fun decompress8(
        jpeg: ByteArray,
        dst: ByteArray,
        pitch: Int,
        pixelFormat: Int,
    ): Boolean = Jni.nativeDecompress8(requireHandle(), jpeg, dst, pitch, pixelFormat)

    actual fun decompressToYUV8(jpeg: ByteArray, dst: ByteArray, align: Int): Boolean =
        Jni.nativeDecompressToYUV8(requireHandle(), jpeg, dst, align)

    actual fun encodeYUV8(
        src: ByteArray,
        width: Int,
        pitch: Int,
        height: Int,
        pixelFormat: Int,
        dst: ByteArray,
        align: Int,
    ): Boolean =
        Jni.nativeEncodeYUV8(requireHandle(), src, width, pitch, height, pixelFormat, dst, align)

    actual fun decodeYUV8(
        src: ByteArray,
        width: Int,
        align: Int,
        height: Int,
        subsampling: Int,
        dst: ByteArray,
        pitch: Int,
        pixelFormat: Int,
    ): Boolean = Jni.nativeDecodeYUV8(
        requireHandle(),
        src,
        width,
        align,
        height,
        subsampling,
        dst,
        pitch,
        pixelFormat,
    )

    actual fun setScalingFactor(num: Int, denom: Int): Boolean =
        Jni.nativeSetScalingFactor(requireHandle(), num, denom)

    actual fun setCroppingRegion(x: Int, y: Int, width: Int, height: Int): Boolean =
        Jni.nativeSetCroppingRegion(requireHandle(), x, y, width, height)

    actual fun transform(
        jpeg: ByteArray,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        op: Int,
        options: Int,
    ): ByteArray? =
        Jni.nativeTransform(requireHandle(), jpeg, x, y, width, height, op, options)
}

internal actual fun tjVersionString(): String = Jni.nativeVersionString()

internal actual fun tjVersionNumber(): Int = Jni.nativeVersionNumber()

internal actual fun tjJPEGBufSize(width: Int, height: Int, subsampling: Int): Long =
    Jni.nativeJPEGBufSize(width, height, subsampling)

internal actual fun tjYUVBufSize(
    width: Int,
    align: Int,
    height: Int,
    subsampling: Int,
): Long = Jni.nativeYUVBufSize(width, align, height, subsampling)

internal actual fun tjYUVPlaneSize(
    componentId: Int,
    width: Int,
    stride: Int,
    height: Int,
    subsampling: Int,
): Long = Jni.nativeYUVPlaneSize(componentId, width, stride, height, subsampling)

internal actual fun tjYUVPlaneWidth(componentId: Int, width: Int, subsampling: Int): Int =
    Jni.nativeYUVPlaneWidth(componentId, width, subsampling)

internal actual fun tjYUVPlaneHeight(componentId: Int, height: Int, subsampling: Int): Int =
    Jni.nativeYUVPlaneHeight(componentId, height, subsampling)

internal actual fun tjScalingFactors(): List<Scale> {
    val raw = Jni.nativeScalingFactors()
    return List(raw.size / 2) { index -> Scale(raw[index * 2], raw[index * 2 + 1]) }
}
