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

@file:OptIn(
    kotlin.js.ExperimentalJsExport::class,
    kotlin.ExperimentalStdlibApi::class,
)

package cn.enaium.jpeg

import org.khronos.webgl.Int8Array
import org.khronos.webgl.toByteArray
import org.khronos.webgl.toInt8Array

internal actual class TurboJpegHandle actual constructor(initType: Int) {
    private var handle: Int = jpegKmpInit(initType)

    init {
        if (handle == 0) {
            throw JpegException(TJERR_FATAL, "Failed to initialize TurboJPEG instance")
        }
    }

    private fun requireHandle(): Int {
        check(handle != 0) { "TurboJPEG handle is closed" }
        return handle
    }

    actual val lastError: String
        get() = jpegKmpErrorStr(requireHandle())

    actual val lastErrorCode: Int
        get() = jpegKmpErrorCode(requireHandle())

    actual fun destroy() {
        val h = handle
        if (h != 0) {
            handle = 0
            jpegKmpDestroy(h)
        }
    }

    actual fun setParam(param: Int, value: Int): Boolean =
        jpegKmpSet(requireHandle(), param, value)

    actual fun getParam(param: Int): Int = jpegKmpGet(requireHandle(), param)

    actual fun setICCProfile(profile: ByteArray?): Boolean = jpegKmpSetICCProfile(
        requireHandle(),
        profile?.takeIf { it.isNotEmpty() }?.toInt8Array(),
    )

    actual fun getICCProfile(): ByteArray? =
        jpegKmpGetICCProfile(requireHandle())?.toByteArray()

    actual fun compress8(
        src: ByteArray,
        width: Int,
        pitch: Int,
        height: Int,
        pixelFormat: Int,
    ): ByteArray? = jpegKmpCompress8(
        requireHandle(),
        src.toInt8Array(),
        width,
        pitch,
        height,
        pixelFormat,
    )?.toByteArray()

    actual fun compressFromYUV8(
        src: ByteArray,
        width: Int,
        align: Int,
        height: Int,
        subsampling: Int,
    ): ByteArray? = jpegKmpCompressFromYUV8(
        requireHandle(),
        src.toInt8Array(),
        width,
        align,
        height,
        subsampling,
    )?.toByteArray()

    actual fun decompressHeader(jpeg: ByteArray): Boolean =
        jpegKmpDecompressHeader(requireHandle(), jpeg.toInt8Array())

    actual fun decompress8(
        jpeg: ByteArray,
        dst: ByteArray,
        pitch: Int,
        pixelFormat: Int,
    ): Boolean {
        val out = jpegKmpDecompress8(
            requireHandle(),
            jpeg.toInt8Array(),
            dst.size,
            pitch,
            pixelFormat,
        ) ?: return false
        out.toByteArray().copyInto(dst, 0, 0, minOf(out.length, dst.size))
        return true
    }

    actual fun decompressToYUV8(jpeg: ByteArray, dst: ByteArray, align: Int): Boolean {
        val out = jpegKmpDecompressToYUV8(
            requireHandle(),
            jpeg.toInt8Array(),
            dst.size,
            align,
        ) ?: return false
        out.toByteArray().copyInto(dst, 0, 0, minOf(out.length, dst.size))
        return true
    }

    actual fun encodeYUV8(
        src: ByteArray,
        width: Int,
        pitch: Int,
        height: Int,
        pixelFormat: Int,
        dst: ByteArray,
        align: Int,
    ): Boolean {
        val out = jpegKmpEncodeYUV8(
            requireHandle(),
            src.toInt8Array(),
            width,
            pitch,
            height,
            pixelFormat,
            dst.size,
            align,
        ) ?: return false
        out.toByteArray().copyInto(dst, 0, 0, minOf(out.length, dst.size))
        return true
    }

    actual fun decodeYUV8(
        src: ByteArray,
        width: Int,
        align: Int,
        height: Int,
        subsampling: Int,
        dst: ByteArray,
        pitch: Int,
        pixelFormat: Int,
    ): Boolean {
        val out = jpegKmpDecodeYUV8(
            requireHandle(),
            src.toInt8Array(),
            width,
            align,
            height,
            subsampling,
            dst.size,
            pitch,
            pixelFormat,
        ) ?: return false
        out.toByteArray().copyInto(dst, 0, 0, minOf(out.length, dst.size))
        return true
    }

    actual fun setScalingFactor(num: Int, denom: Int): Boolean =
        jpegKmpSetScalingFactor(requireHandle(), num, denom)

    actual fun setCroppingRegion(x: Int, y: Int, width: Int, height: Int): Boolean =
        jpegKmpSetCroppingRegion(requireHandle(), x, y, width, height)

    actual fun transform(
        jpeg: ByteArray,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        op: Int,
        options: Int,
    ): ByteArray? = jpegKmpTransform(
        requireHandle(),
        jpeg.toInt8Array(),
        x,
        y,
        width,
        height,
        op,
        options,
    )?.toByteArray()
}

internal actual fun tjVersionString(): String = jpegKmpVersionString()

internal actual fun tjVersionNumber(): Int = jpegKmpVersionNumber()

internal actual fun tjJPEGBufSize(width: Int, height: Int, subsampling: Int): Long =
    jpegKmpJPEGBufSize(width, height, subsampling).toLong()

internal actual fun tjYUVBufSize(
    width: Int,
    align: Int,
    height: Int,
    subsampling: Int,
): Long = jpegKmpYUVBufSize(width, align, height, subsampling).toLong()

internal actual fun tjYUVPlaneSize(
    componentId: Int,
    width: Int,
    stride: Int,
    height: Int,
    subsampling: Int,
): Long = jpegKmpYUVPlaneSize(componentId, width, stride, height, subsampling).toLong()

internal actual fun tjYUVPlaneWidth(componentId: Int, width: Int, subsampling: Int): Int =
    jpegKmpYUVPlaneWidth(componentId, width, subsampling)

internal actual fun tjYUVPlaneHeight(componentId: Int, height: Int, subsampling: Int): Int =
    jpegKmpYUVPlaneHeight(componentId, height, subsampling)

internal actual fun tjScalingFactors(): List<Scale> {
    val count = jpegKmpScalingFactorCount()
    return List(count) { index ->
        jpegKmpScalingFactor(index)
        Scale(jpegKmpResultI32Get(0), jpegKmpResultI32Get(1))
    }
}
