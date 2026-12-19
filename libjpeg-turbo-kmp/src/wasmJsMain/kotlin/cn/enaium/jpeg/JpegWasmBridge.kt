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

@file:OptIn(kotlin.js.ExperimentalJsExport::class)

package cn.enaium.jpeg

import org.khronos.webgl.Int32Array
import org.khronos.webgl.Int8Array

/*
 * Declarations for the JS glue (libjpeg_kmp_glue.js, shipped in the
 * @enaium/libjpeg-turbo-kmp npm package) that wraps the Emscripten-compiled
 * libjpeg-turbo module. The glue is loaded and initialized by the host page
 * (or Node runner) BEFORE the Kotlin module runs, so these globals exist.
 */

internal external val jpegKmpResultI32: Int32Array

internal external fun jpegKmpResultI32Get(index: Int): Int

internal external fun jpegKmpVersionString(): String
internal external fun jpegKmpVersionNumber(): Int

internal external fun jpegKmpInit(initType: Int): Int
internal external fun jpegKmpDestroy(handle: Int)
internal external fun jpegKmpSet(handle: Int, param: Int, value: Int): Boolean
internal external fun jpegKmpGet(handle: Int, param: Int): Int
internal external fun jpegKmpErrorCode(handle: Int): Int
internal external fun jpegKmpErrorStr(handle: Int): String

internal external fun jpegKmpSetICCProfile(handle: Int, profile: Int8Array?): Boolean
internal external fun jpegKmpGetICCProfile(handle: Int): Int8Array?

internal external fun jpegKmpJPEGBufSize(width: Int, height: Int, subsampling: Int): Double
internal external fun jpegKmpYUVBufSize(width: Int, align: Int, height: Int, subsampling: Int): Double
internal external fun jpegKmpYUVPlaneSize(
    componentId: Int,
    width: Int,
    stride: Int,
    height: Int,
    subsampling: Int,
): Double

internal external fun jpegKmpYUVPlaneWidth(componentId: Int, width: Int, subsampling: Int): Int
internal external fun jpegKmpYUVPlaneHeight(componentId: Int, height: Int, subsampling: Int): Int
internal external fun jpegKmpScalingFactorCount(): Int
internal external fun jpegKmpScalingFactor(index: Int)

internal external fun jpegKmpCompress8(
    handle: Int,
    src: Int8Array,
    width: Int,
    pitch: Int,
    height: Int,
    pixelFormat: Int,
): Int8Array?

internal external fun jpegKmpCompressFromYUV8(
    handle: Int,
    src: Int8Array,
    width: Int,
    align: Int,
    height: Int,
    subsampling: Int,
): Int8Array?

internal external fun jpegKmpDecompressHeader(handle: Int, jpeg: Int8Array): Boolean

internal external fun jpegKmpDecompress8(
    handle: Int,
    jpeg: Int8Array,
    dstSize: Int,
    pitch: Int,
    pixelFormat: Int,
): Int8Array?

internal external fun jpegKmpDecompressToYUV8(
    handle: Int,
    jpeg: Int8Array,
    dstSize: Int,
    align: Int,
): Int8Array?

internal external fun jpegKmpEncodeYUV8(
    handle: Int,
    src: Int8Array,
    width: Int,
    pitch: Int,
    height: Int,
    pixelFormat: Int,
    dstSize: Int,
    align: Int,
): Int8Array?

internal external fun jpegKmpDecodeYUV8(
    handle: Int,
    src: Int8Array,
    width: Int,
    align: Int,
    height: Int,
    subsampling: Int,
    dstSize: Int,
    pitch: Int,
    pixelFormat: Int,
): Int8Array?

internal external fun jpegKmpSetScalingFactor(handle: Int, num: Int, denom: Int): Boolean
internal external fun jpegKmpSetCroppingRegion(
    handle: Int,
    x: Int,
    y: Int,
    width: Int,
    height: Int,
): Boolean

internal external fun jpegKmpTransform(
    handle: Int,
    jpeg: Int8Array,
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    operation: Int,
    options: Int,
): Int8Array?
