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

@file:OptIn(ExperimentalForeignApi::class)

package cn.enaium.jpeg

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import turbojpeg.jpeg_kmp_compress8
import turbojpeg.jpeg_kmp_compress_from_yuv8
import turbojpeg.jpeg_kmp_decode_yuv8
import turbojpeg.jpeg_kmp_decompress8
import turbojpeg.jpeg_kmp_decompress_header
import turbojpeg.jpeg_kmp_decompress_to_yuv8
import turbojpeg.jpeg_kmp_destroy
import turbojpeg.jpeg_kmp_encode_yuv8
import turbojpeg.jpeg_kmp_error_code
import turbojpeg.jpeg_kmp_error_str
import turbojpeg.jpeg_kmp_free
import turbojpeg.jpeg_kmp_get
import turbojpeg.jpeg_kmp_get_icc_profile
import turbojpeg.jpeg_kmp_init
import turbojpeg.jpeg_kmp_jpeg_buf_size
import turbojpeg.jpeg_kmp_scaling_factor
import turbojpeg.jpeg_kmp_scaling_factor_count
import turbojpeg.jpeg_kmp_set
import turbojpeg.jpeg_kmp_set_cropping_region
import turbojpeg.jpeg_kmp_set_icc_profile
import turbojpeg.jpeg_kmp_set_scaling_factor
import turbojpeg.jpeg_kmp_transform
import turbojpeg.jpeg_kmp_version_number
import turbojpeg.jpeg_kmp_version_string
import turbojpeg.jpeg_kmp_yuv_buf_size
import turbojpeg.jpeg_kmp_yuv_plane_height
import turbojpeg.jpeg_kmp_yuv_plane_size
import turbojpeg.jpeg_kmp_yuv_plane_width

private inline fun <T> ByteArray.pinBytes(block: (CPointer<UByteVar>?) -> T): T {
    if (isEmpty()) return block(null)
    return usePinned { pinned ->
        block(pinned.addressOf(0).reinterpret<UByteVar>())
    }
}

internal actual class TurboJpegHandle actual constructor(initType: Int) {
    private var handle: COpaquePointer? = jpeg_kmp_init(initType)

    init {
        if (handle == null) {
            throw JpegException(TJERR_FATAL, "Failed to initialize TurboJPEG instance")
        }
    }

    private fun requireHandle(): COpaquePointer =
        handle ?: error("TurboJPEG handle is closed")

    actual val lastError: String
        get() = jpeg_kmp_error_str(requireHandle())?.toKString() ?: ""

    actual val lastErrorCode: Int
        get() = jpeg_kmp_error_code(requireHandle())

    actual fun destroy() {
        val h = handle
        if (h != null) {
            handle = null
            jpeg_kmp_destroy(h)
        }
    }

    actual fun setParam(param: Int, value: Int): Boolean =
        jpeg_kmp_set(requireHandle(), param, value) == 0

    actual fun getParam(param: Int): Int = jpeg_kmp_get(requireHandle(), param)

    actual fun setICCProfile(profile: ByteArray?): Boolean {
        val h = requireHandle()
        if (profile == null || profile.isEmpty()) {
            return jpeg_kmp_set_icc_profile(h, null, 0L) == 0
        }
        return profile.pinBytes { ptr ->
            jpeg_kmp_set_icc_profile(h, ptr, profile.size.convert()) == 0
        }
    }

    actual fun getICCProfile(): ByteArray? {
        val h = requireHandle()
        return memScoped {
            val size = alloc<LongVar>()
            size.value = 0L
            jpeg_kmp_get_icc_profile(h, null, size.ptr)
            if (size.value <= 0L) return@memScoped null
            val buf = alloc<CPointerVar<UByteVar>>()
            buf.value = null
            val status = jpeg_kmp_get_icc_profile(h, buf.ptr, size.ptr)
            val ptr = buf.value
            if (status != 0 || ptr == null) return@memScoped null
            val bytes = ptr.readBytes(size.value.toInt())
            jpeg_kmp_free(ptr)
            bytes
        }
    }

    actual fun compress8(
        src: ByteArray,
        width: Int,
        pitch: Int,
        height: Int,
        pixelFormat: Int,
    ): ByteArray? {
        val h = requireHandle()
        return src.pinBytes { srcPtr ->
            memScoped {
                val out = alloc<CPointerVar<UByteVar>>()
                out.value = null
                val outSize = alloc<LongVar>()
                outSize.value = 0L
                val status = jpeg_kmp_compress8(
                    h, srcPtr, width, pitch, height, pixelFormat, out.ptr, outSize.ptr,
                )
                val ptr = out.value
                if (status != 0 || ptr == null) {
                    if (ptr != null) jpeg_kmp_free(ptr)
                    return@memScoped null
                }
                val bytes = ptr.readBytes(outSize.value.toInt())
                jpeg_kmp_free(ptr)
                bytes
            }
        }
    }

    actual fun compressFromYUV8(
        src: ByteArray,
        width: Int,
        align: Int,
        height: Int,
        subsampling: Int,
    ): ByteArray? {
        val h = requireHandle()
        return src.pinBytes { srcPtr ->
            memScoped {
                val out = alloc<CPointerVar<UByteVar>>()
                out.value = null
                val outSize = alloc<LongVar>()
                outSize.value = 0L
                val status = jpeg_kmp_compress_from_yuv8(
                    h, srcPtr, width, align, height, subsampling, out.ptr, outSize.ptr,
                )
                val ptr = out.value
                if (status != 0 || ptr == null) {
                    if (ptr != null) jpeg_kmp_free(ptr)
                    return@memScoped null
                }
                val bytes = ptr.readBytes(outSize.value.toInt())
                jpeg_kmp_free(ptr)
                bytes
            }
        }
    }

    actual fun decompressHeader(jpeg: ByteArray): Boolean {
        val h = requireHandle()
        return jpeg.pinBytes { ptr ->
            jpeg_kmp_decompress_header(h, ptr, jpeg.size.convert()) == 0
        }
    }

    actual fun decompress8(
        jpeg: ByteArray,
        dst: ByteArray,
        pitch: Int,
        pixelFormat: Int,
    ): Boolean {
        val h = requireHandle()
        return jpeg.pinBytes { jpegPtr ->
            dst.pinBytes { dstPtr ->
                jpeg_kmp_decompress8(
                    h, jpegPtr, jpeg.size.convert(), dstPtr, pitch, pixelFormat,
                ) == 0
            }
        }
    }

    actual fun decompressToYUV8(jpeg: ByteArray, dst: ByteArray, align: Int): Boolean {
        val h = requireHandle()
        return jpeg.pinBytes { jpegPtr ->
            dst.pinBytes { dstPtr ->
                jpeg_kmp_decompress_to_yuv8(
                    h, jpegPtr, jpeg.size.convert(), dstPtr, align,
                ) == 0
            }
        }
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
        val h = requireHandle()
        return src.pinBytes { srcPtr ->
            dst.pinBytes { dstPtr ->
                jpeg_kmp_encode_yuv8(
                    h, srcPtr, width, pitch, height, pixelFormat, dstPtr, align,
                ) == 0
            }
        }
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
        val h = requireHandle()
        return src.pinBytes { srcPtr ->
            dst.pinBytes { dstPtr ->
                jpeg_kmp_decode_yuv8(
                    h, srcPtr, width, align, height, subsampling, dstPtr, pitch, pixelFormat,
                ) == 0
            }
        }
    }

    actual fun setScalingFactor(num: Int, denom: Int): Boolean =
        jpeg_kmp_set_scaling_factor(requireHandle(), num, denom) == 0

    actual fun setCroppingRegion(x: Int, y: Int, width: Int, height: Int): Boolean =
        jpeg_kmp_set_cropping_region(requireHandle(), x, y, width, height) == 0

    actual fun transform(
        jpeg: ByteArray,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        op: Int,
        options: Int,
    ): ByteArray? {
        val h = requireHandle()
        return jpeg.pinBytes { jpegPtr ->
            memScoped {
                val out = alloc<CPointerVar<UByteVar>>()
                out.value = null
                val outSize = alloc<LongVar>()
                outSize.value = 0L
                val status = jpeg_kmp_transform(
                    h, jpegPtr, jpeg.size.convert(), x, y, width, height, op, options,
                    out.ptr, outSize.ptr,
                )
                val ptr = out.value
                if (status != 0 || ptr == null) {
                    if (ptr != null) jpeg_kmp_free(ptr)
                    return@memScoped null
                }
                val bytes = ptr.readBytes(outSize.value.toInt())
                jpeg_kmp_free(ptr)
                bytes
            }
        }
    }
}

internal actual fun tjVersionString(): String =
    jpeg_kmp_version_string()?.toKString() ?: LIBJPEG_TURBO_VERSION

internal actual fun tjVersionNumber(): Int = jpeg_kmp_version_number()

internal actual fun tjJPEGBufSize(width: Int, height: Int, subsampling: Int): Long =
    jpeg_kmp_jpeg_buf_size(width, height, subsampling)

internal actual fun tjYUVBufSize(
    width: Int,
    align: Int,
    height: Int,
    subsampling: Int,
): Long = jpeg_kmp_yuv_buf_size(width, align, height, subsampling)

internal actual fun tjYUVPlaneSize(
    componentId: Int,
    width: Int,
    stride: Int,
    height: Int,
    subsampling: Int,
): Long = jpeg_kmp_yuv_plane_size(componentId, width, stride, height, subsampling)

internal actual fun tjYUVPlaneWidth(componentId: Int, width: Int, subsampling: Int): Int =
    jpeg_kmp_yuv_plane_width(componentId, width, subsampling)

internal actual fun tjYUVPlaneHeight(componentId: Int, height: Int, subsampling: Int): Int =
    jpeg_kmp_yuv_plane_height(componentId, height, subsampling)

internal actual fun tjScalingFactors(): List<Scale> = memScoped {
    val count = jpeg_kmp_scaling_factor_count()
    val num = alloc<IntVar>()
    val denom = alloc<IntVar>()
    val result = ArrayList<Scale>(count)
    for (index in 0 until count) {
        if (jpeg_kmp_scaling_factor(index, num.ptr, denom.ptr) == 0) {
            result.add(Scale(num.value, denom.value))
        }
    }
    result
}
