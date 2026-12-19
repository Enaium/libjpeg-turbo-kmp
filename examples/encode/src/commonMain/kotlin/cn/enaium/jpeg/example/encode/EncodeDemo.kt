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

package cn.enaium.jpeg.example.encode

import cn.enaium.jpeg.Jpeg
import cn.enaium.jpeg.Subsampling

/**
 * Compression demo: builds a synthetic RGB gradient and encodes it with
 * several quality/subsampling/coding options via the one-shot API.
 */
fun runEncodeDemo(): String {
    val width = 64
    val height = 48
    val pixels = ByteArray(width * height * 3)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val i = (y * width + x) * 3
            pixels[i] = (x * 255 / (width - 1)).toByte()
            pixels[i + 1] = (y * 255 / (height - 1)).toByte()
            pixels[i + 2] = ((x + y) * 255 / (width + height - 2)).toByte()
        }
    }

    val baseline = Jpeg.compress(pixels, width, height, quality = 80, subsampling = Subsampling.S420)
    val highQuality = Jpeg.compress(pixels, width, height, quality = 95, subsampling = Subsampling.S444)
    val progressive = Jpeg.compress(
        pixels,
        width,
        height,
        quality = 80,
        subsampling = Subsampling.S420,
        progressive = true,
        optimize = true,
    )
    val grayscale = Jpeg.compress(pixels, width, height, quality = 80, subsampling = Subsampling.GRAY)
    val profile = ByteArray(128) { (it * 3).toByte() }
    val withProfile = Jpeg.compress(pixels, width, height, quality = 80, iccProfile = profile)
    val embeddedProfile = Jpeg.iccProfile(withProfile)
    val decoded = Jpeg.decompress(baseline)

    val cx = width / 2
    val cy = height / 2
    val o = (cy * decoded.width + cx) * 3
    val r = decoded.pixels[o].toInt() and 0xFF
    val g = decoded.pixels[o + 1].toInt() and 0xFF
    val b = decoded.pixels[o + 2].toInt() and 0xFF

    return buildString {
        appendLine("libjpeg-turbo-kmp ${Jpeg.version} encode demo")
        appendLine("source: ${width}x$height RGB (${pixels.size} bytes)")
        appendLine("baseline 4:2:0 q80: ${baseline.size} bytes, ${Jpeg.info(baseline)}")
        appendLine("high quality 4:4:4 q95: ${highQuality.size} bytes")
        appendLine("progressive+optimize: ${progressive.size} bytes")
        appendLine("grayscale: ${grayscale.size} bytes, colorspace=${Jpeg.info(grayscale).colorSpace}")
        appendLine("ICC profile: ${withProfile.size} bytes, embedded=${embeddedProfile?.contentEquals(profile) == true}")
        appendLine("decoded: $decoded, center rgb($r, $g, $b)")
    }.trimEnd()
}
