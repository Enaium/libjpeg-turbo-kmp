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

/**
 * JNI bridge for the JVM and Android targets.
 *
 * Every `external fun` maps 1:1 to a `Java_cn_enaium_jpeg_Jni_<name>` function
 * in `jni/turbojpeg_jni.c`. Members are public (no `internal` modifier) so the
 * JVM names are not mangled. Only scalars, arrays, strings and opaque handle
 * addresses cross this boundary.
 */
internal object Jni {

    init {
        NativeLoader.load()
    }

    external fun nativeVersionNumber(): Int
    external fun nativeVersionString(): String

    external fun nativeInit(initType: Int): Long
    external fun nativeDestroy(handle: Long)

    external fun nativeSet(handle: Long, param: Int, value: Int): Boolean
    external fun nativeGet(handle: Long, param: Int): Int
    external fun nativeErrorCode(handle: Long): Int
    external fun nativeErrorString(handle: Long): String

    external fun nativeSetICCProfile(handle: Long, profile: ByteArray?): Boolean
    external fun nativeGetICCProfile(handle: Long): ByteArray?

    external fun nativeJPEGBufSize(width: Int, height: Int, subsampling: Int): Long
    external fun nativeYUVBufSize(width: Int, align: Int, height: Int, subsampling: Int): Long
    external fun nativeYUVPlaneSize(
        componentId: Int,
        width: Int,
        stride: Int,
        height: Int,
        subsampling: Int,
    ): Long

    external fun nativeYUVPlaneWidth(componentId: Int, width: Int, subsampling: Int): Int
    external fun nativeYUVPlaneHeight(componentId: Int, height: Int, subsampling: Int): Int
    external fun nativeScalingFactors(): IntArray

    external fun nativeCompress8(
        handle: Long,
        src: ByteArray,
        width: Int,
        pitch: Int,
        height: Int,
        pixelFormat: Int,
    ): ByteArray?

    external fun nativeCompressFromYUV8(
        handle: Long,
        src: ByteArray,
        width: Int,
        align: Int,
        height: Int,
        subsampling: Int,
    ): ByteArray?

    external fun nativeDecompressHeader(handle: Long, jpeg: ByteArray): Boolean
    external fun nativeDecompress8(
        handle: Long,
        jpeg: ByteArray,
        dst: ByteArray,
        pitch: Int,
        pixelFormat: Int,
    ): Boolean

    external fun nativeDecompressToYUV8(
        handle: Long,
        jpeg: ByteArray,
        dst: ByteArray,
        align: Int,
    ): Boolean

    external fun nativeEncodeYUV8(
        handle: Long,
        src: ByteArray,
        width: Int,
        pitch: Int,
        height: Int,
        pixelFormat: Int,
        dst: ByteArray,
        align: Int,
    ): Boolean

    external fun nativeDecodeYUV8(
        handle: Long,
        src: ByteArray,
        width: Int,
        align: Int,
        height: Int,
        subsampling: Int,
        dst: ByteArray,
        pitch: Int,
        pixelFormat: Int,
    ): Boolean

    external fun nativeSetScalingFactor(handle: Long, num: Int, denom: Int): Boolean
    external fun nativeSetCroppingRegion(
        handle: Long,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
    ): Boolean

    external fun nativeTransform(
        handle: Long,
        jpeg: ByteArray,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        operation: Int,
        options: Int,
    ): ByteArray?
}
