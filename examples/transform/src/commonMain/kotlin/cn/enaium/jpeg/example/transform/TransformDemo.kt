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

package cn.enaium.jpeg.example.transform

import cn.enaium.jpeg.Crop
import cn.enaium.jpeg.Jpeg
import cn.enaium.jpeg.PixelFormat
import cn.enaium.jpeg.Subsampling
import cn.enaium.jpeg.TransformOperation
import cn.enaium.jpeg.TransformOption

/**
 * Lossless transform and YUV demo: rotates/flips/crops in the DCT domain and
 * converts through planar YUV without touching the pixel values.
 */
fun runTransformDemo(): String {
    val width = 40
    val height = 24
    val pixels = ByteArray(width * height * 3)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val i = (y * width + x) * 3
            pixels[i] = (x * 255 / (width - 1)).toByte()
            pixels[i + 1] = (y * 255 / (height - 1)).toByte()
            pixels[i + 2] = 128.toByte()
        }
    }

    val jpeg = Jpeg.compress(pixels, width, height, quality = 90, subsampling = Subsampling.S444)
    val rot90 = Jpeg.transform(jpeg, TransformOperation.ROT90)
    val flip = Jpeg.transform(jpeg, TransformOperation.HFLIP)
    val cropped = Jpeg.transform(jpeg, TransformOperation.NONE, crop = Crop(8, 8, 16, 8))
    val gray = Jpeg.transform(jpeg, TransformOperation.NONE, options = setOf(TransformOption.GRAY))
    val progressive = Jpeg.transform(
        jpeg,
        TransformOperation.ROT180,
        options = setOf(TransformOption.PROGRESSIVE, TransformOption.OPTIMIZE),
    )

    val yuv = Jpeg.encodeYuv(pixels, width, height, PixelFormat.RGB, Subsampling.S420)
    val yuvJpeg = Jpeg.compressFromYuv(yuv, width, height, Subsampling.S420)
    val decodedYuv = Jpeg.decompressToYuv(yuvJpeg)
    val rgbFromYuv = Jpeg.decodeYuv(yuv, width, height, Subsampling.S420)

    return buildString {
        appendLine("libjpeg-turbo-kmp ${Jpeg.version} transform demo")
        appendLine("source: $width x $height, ${jpeg.size} bytes")
        appendLine("ROT90: ${Jpeg.info(rot90)}")
        appendLine("HFLIP: ${Jpeg.info(flip)}")
        appendLine("crop 16x8: ${Jpeg.info(cropped)}")
        appendLine("grayscale: colorspace=${Jpeg.info(gray).colorSpace}")
        appendLine("ROT180 progressive+optimize: ${progressive.size} bytes")
        appendLine("planar YUV: ${yuv.size} bytes, Y plane ${Jpeg.yuvPlaneWidth(0, width, Subsampling.S420)}x${Jpeg.yuvPlaneHeight(0, height, Subsampling.S420)}, Y plane size ${Jpeg.yuvPlaneSize(0, width, 0, height, Subsampling.S420)} bytes")
        appendLine("YUV -> JPEG: ${yuvJpeg.size} bytes, ${Jpeg.info(yuvJpeg)}")
        appendLine("JPEG -> YUV: ${decodedYuv.size} bytes")
        appendLine("YUV -> RGB: ${rgbFromYuv.size} bytes")
        appendLine("jpeg buffer size: ${Jpeg.jpegBufSize(width, height, Subsampling.S444)} bytes")
        appendLine("scaling factors: ${Jpeg.scalingFactors().joinToString { "${it.num}/${it.denom}" }}")
    }.trimEnd()
}
