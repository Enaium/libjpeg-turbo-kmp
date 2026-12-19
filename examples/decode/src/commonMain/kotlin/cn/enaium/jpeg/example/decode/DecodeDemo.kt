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

package cn.enaium.jpeg.example.decode

import cn.enaium.jpeg.Crop
import cn.enaium.jpeg.Jpeg
import cn.enaium.jpeg.PixelFormat
import cn.enaium.jpeg.Scale
import cn.enaium.jpeg.Subsampling

/**
 * Decompression demo: encodes a synthetic image once, then exercises the
 * different pixel formats, decompression scaling, cropping and error handling.
 */
fun runDecodeDemo(): String {
    val width = 40
    val height = 32
    val pixels = ByteArray(width * height * 3)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val i = (y * width + x) * 3
            val checker = ((x / 8) + (y / 8)) % 2 == 0
            pixels[i] = (if (checker) 220 else 40).toByte()
            pixels[i + 1] = (x * 255 / (width - 1)).toByte()
            pixels[i + 2] = (if (checker) 40 else 220).toByte()
        }
    }

    val jpeg = Jpeg.compress(pixels, width, height, quality = 90, subsampling = Subsampling.S444)
    val info = Jpeg.info(jpeg)

    val rgb = Jpeg.decompress(jpeg, PixelFormat.RGB)
    val bgr = Jpeg.decompress(jpeg, PixelFormat.BGR)
    val rgba = Jpeg.decompress(jpeg, PixelFormat.RGBA)
    val gray = Jpeg.decompress(jpeg, PixelFormat.GRAY)
    val half = Jpeg.decompress(jpeg, PixelFormat.RGB, scale = Scale(1, 2))
    val cropped = Jpeg.decompress(jpeg, PixelFormat.RGB, crop = Crop(8, 8, 16, 16))

    val invalid = runCatching {
        Jpeg.decompress("not a jpeg".encodeToByteArray())
    }.exceptionOrNull()

    return buildString {
        appendLine("libjpeg-turbo-kmp ${Jpeg.version} decode demo")
        appendLine("header: $info")
        appendLine("RGB: $rgb")
        appendLine("BGR: $bgr")
        appendLine("RGBA: $rgba")
        appendLine("GRAY: $gray")
        appendLine("scaled 1/2: $half")
        appendLine("cropped 16x16: $cropped")
        val o = (8 * rgb.width + 8) * 3
        appendLine(
            "rgb pixel (8,8): rgb(${rgb.pixels[o].toInt() and 0xFF}, " +
                "${rgb.pixels[o + 1].toInt() and 0xFF}, ${rgb.pixels[o + 2].toInt() and 0xFF})",
        )
        appendLine("invalid input error: ${invalid?.message}")
    }.trimEnd()
}
