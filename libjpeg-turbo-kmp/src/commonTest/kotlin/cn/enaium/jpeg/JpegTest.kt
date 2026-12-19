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

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class JpegTest {

    private val width = 32
    private val height = 32

    private fun quadrantPixels(w: Int = width, h: Int = height, pixelFormat: PixelFormat = PixelFormat.RGB): ByteArray {
        val bpp = pixelFormat.bytesPerPixel
        val buf = ByteArray(w * h * bpp)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val left = x < w / 2
                val top = y < h / 2
                val r: Int
                val g: Int
                val b: Int
                when {
                    left && top -> { r = 220; g = 30; b = 30 }      // red
                    !left && top -> { r = 30; g = 220; b = 30 }     // green
                    left && !top -> { r = 30; g = 30; b = 220 }     // blue
                    else -> { r = 220; g = 220; b = 30 }            // yellow
                }
                val offset = (y * w + x) * bpp
                when (pixelFormat) {
                    PixelFormat.GRAY -> buf[offset] = ((r + g + b) / 3).toByte()
                    PixelFormat.RGB -> { buf[offset] = r.toByte(); buf[offset + 1] = g.toByte(); buf[offset + 2] = b.toByte() }
                    PixelFormat.BGR -> { buf[offset] = b.toByte(); buf[offset + 1] = g.toByte(); buf[offset + 2] = r.toByte() }
                    PixelFormat.RGBA -> {
                        buf[offset] = r.toByte(); buf[offset + 1] = g.toByte()
                        buf[offset + 2] = b.toByte(); buf[offset + 3] = 255.toByte()
                    }
                    PixelFormat.BGRA -> {
                        buf[offset] = b.toByte(); buf[offset + 1] = g.toByte()
                        buf[offset + 2] = r.toByte(); buf[offset + 3] = 255.toByte()
                    }
                    else -> error("Unsupported test pixel format: $pixelFormat")
                }
            }
        }
        return buf
    }

    private fun assertColor(
        pixels: ByteArray,
        offset: Int,
        r: Int,
        g: Int,
        b: Int,
        tolerance: Int = 70,
        message: String = "",
    ) {
        val ar = pixels[offset].toInt() and 0xFF
        val ag = pixels[offset + 1].toInt() and 0xFF
        val ab = pixels[offset + 2].toInt() and 0xFF
        assertTrue(
            abs(ar - r) <= tolerance && abs(ag - g) <= tolerance && abs(ab - b) <= tolerance,
            "$message expected ~($r,$g,$b) got ($ar,$ag,$ab)",
        )
    }

    @Test
    fun version() {
        assertEquals(LIBJPEG_TURBO_VERSION_NUMBER, Jpeg.versionNumber)
        assertEquals(LIBJPEG_TURBO_VERSION, Jpeg.version)
        assertEquals(3002002, Jpeg.versionNumber)
        assertEquals("3.2.2", Jpeg.version)
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val pixels = quadrantPixels()
        val jpeg = Jpeg.compress(pixels, width, height, quality = 95, subsampling = Subsampling.S444)
        assertTrue(jpeg.size > 100, "unexpectedly small JPEG: ${jpeg.size}")
        assertEquals(0xFF, jpeg[0].toInt() and 0xFF)
        assertEquals(0xD8, jpeg[1].toInt() and 0xFF)

        val info = Jpeg.info(jpeg)
        assertEquals(width, info.width)
        assertEquals(height, info.height)
        assertEquals(Subsampling.S444, info.subsampling)
        assertEquals(ColorSpace.YCBCR, info.colorSpace)
        assertEquals(8, info.precision)
        assertFalse(info.lossless)

        val decoded = Jpeg.decompress(jpeg)
        assertEquals(width, decoded.width)
        assertEquals(height, decoded.height)
        assertEquals(PixelFormat.RGB, decoded.pixelFormat)
        assertEquals(width * height * 3, decoded.pixels.size)
        assertColor(decoded.pixels, (8 * width + 8) * 3, 220, 30, 30, message = "top-left")
        assertColor(decoded.pixels, (8 * width + 24) * 3, 30, 220, 30, message = "top-right")
        assertColor(decoded.pixels, (24 * width + 8) * 3, 30, 30, 220, message = "bottom-left")
        assertColor(decoded.pixels, (24 * width + 24) * 3, 220, 220, 30, message = "bottom-right")
    }

    @Test
    fun losslessCompression() {
        val pixels = quadrantPixels()
        val jpeg = JpegCompressor().use { compressor ->
            compressor.lossless = true
            compressor.subsampling = Subsampling.S444
            compressor.compress(pixels, width, height)
        }
        val info = Jpeg.info(jpeg)
        assertTrue(info.lossless)
        assertEquals(width, info.width)
        assertEquals(height, info.height)
        val decoded = Jpeg.decompress(jpeg)
        assertEquals(PixelFormat.RGB, decoded.pixelFormat)
        assertContentEquals(pixels, decoded.pixels)
    }

    @Test
    fun progressiveAndOptimized() {
        val pixels = quadrantPixels()
        val baseline = Jpeg.compress(pixels, width, height, quality = 90, subsampling = Subsampling.S420)
        val progressive = Jpeg.compress(
            pixels,
            width,
            height,
            quality = 90,
            subsampling = Subsampling.S420,
            progressive = true,
            optimize = true,
        )
        assertTrue(progressive.isNotEmpty())
        val info = Jpeg.info(progressive)
        assertEquals(width, info.width)
        assertEquals(height, info.height)
        val decoded = Jpeg.decompress(progressive, PixelFormat.RGB)
        assertColor(decoded.pixels, (8 * width + 8) * 3, 220, 30, 30)

        val baselineDecoded = Jpeg.decompress(baseline, PixelFormat.RGB)
        assertEquals(width, baselineDecoded.width)
        assertEquals(height, baselineDecoded.height)
    }

    @Test
    fun grayscaleCompression() {
        val pixels = quadrantPixels()
        val jpeg = Jpeg.compress(pixels, width, height, quality = 90, subsampling = Subsampling.GRAY)
        val info = Jpeg.info(jpeg)
        assertEquals(Subsampling.GRAY, info.subsampling)
        assertEquals(ColorSpace.GRAY, info.colorSpace)

        val gray = Jpeg.decompress(jpeg, PixelFormat.GRAY)
        assertEquals(width * height, gray.pixels.size)
        val redLuma = gray.pixels[8 * width + 8].toInt() and 0xFF
        val greenLuma = gray.pixels[8 * width + 24].toInt() and 0xFF
        val blueLuma = gray.pixels[24 * width + 8].toInt() and 0xFF
        assertTrue(greenLuma > blueLuma + 40, "green=$greenLuma blue=$blueLuma")
        assertTrue(redLuma > blueLuma + 10, "red=$redLuma blue=$blueLuma")
    }

    @Test
    fun pixelFormatConversions() {
        val rgba = quadrantPixels(pixelFormat = PixelFormat.RGBA)
        val jpeg = Jpeg.compress(rgba, width, height, PixelFormat.RGBA, quality = 95, subsampling = Subsampling.S444)

        val decoded = Jpeg.decompress(jpeg, PixelFormat.BGRX)
        assertEquals(width * height * 4, decoded.pixels.size)
        val offset = (8 * width + 8) * 4
        // BGRX: B, G, R, X
        assertColor(decoded.pixels, offset, 30, 30, 220)

        val decodedRgba = Jpeg.decompress(jpeg, PixelFormat.RGBA)
        assertColor(decodedRgba.pixels, offset, 220, 30, 30)

        val gray = Jpeg.decompress(jpeg, PixelFormat.GRAY)
        assertEquals(width * height, gray.pixels.size)
    }

    @Test
    fun compressionAndDecompressionHandlesReuse() {
        val pixels = quadrantPixels()
        JpegCompressor().use { compressor ->
            assertEquals(75, compressor.quality)
            compressor.quality = 92
            assertEquals(92, compressor.quality)
            compressor.subsampling = Subsampling.S422
            assertEquals(Subsampling.S422, compressor.subsampling)
            compressor.progressive = true
            assertTrue(compressor.progressive)
            compressor.optimize = true
            assertTrue(compressor.optimize)
            compressor.arithmetic = false
            assertFalse(compressor.arithmetic)
            compressor.bottomUp = false
            assertFalse(compressor.bottomUp)
            compressor.stopOnWarning = false
            assertFalse(compressor.stopOnWarning)
            compressor.fastDct = false
            assertFalse(compressor.fastDct)
            compressor.maxMemory = 0
            assertEquals(0, compressor.maxMemory)
            compressor.maxPixels = 0
            assertEquals(0, compressor.maxPixels)
            compressor.xDensity = 72
            compressor.yDensity = 72
            compressor.densityUnits = 1
            assertEquals(72, compressor.xDensity)
            assertEquals(72, compressor.yDensity)
            assertEquals(1, compressor.densityUnits)

            val jpeg = compressor.compress(pixels, width, height)
            val info = Jpeg.info(jpeg)
            assertEquals(width, info.width)
            assertEquals(Subsampling.S422, info.subsampling)

            val second = compressor.compress(pixels, width, height, PixelFormat.RGB, pitch = width * 3)
            assertTrue(second.isNotEmpty())
        }

        val jpeg = Jpeg.compress(pixels, width, height, quality = 95, subsampling = Subsampling.S444)
        JpegDecompressor().use { decompressor ->
            decompressor.saveMarkers = 2
            decompressor.maxMemory = 0
            decompressor.maxPixels = 0
            decompressor.fastUpsample = false
            decompressor.fastDct = false
            decompressor.bottomUp = false
            decompressor.stopOnWarning = false

            val info = decompressor.readHeader(jpeg)
            assertEquals(width, info.width)

            val half = decompressor.decompress(jpeg, PixelFormat.RGB, scale = Scale(1, 2))
            assertEquals(16, half.width)
            assertColor(half.pixels, (4 * 16 + 4) * 3, 220, 30, 30)

            val cropped = decompressor.decompress(jpeg, PixelFormat.RGB, crop = Crop(16, 16, 16, 16))
            assertEquals(16, cropped.width)
            assertColor(cropped.pixels, (8 * 16 + 8) * 3, 220, 220, 30)

            // Scaling/cropping state from previous calls must not leak.
            val full = decompressor.decompress(jpeg, PixelFormat.RGB)
            assertEquals(width, full.width)
            assertEquals(height, full.height)
            assertEquals(width * height * 3, full.pixels.size)
        }
    }

    @Test
    fun scalingAndCropping() {
        val pixels = quadrantPixels()
        val jpeg = Jpeg.compress(pixels, width, height, quality = 95, subsampling = Subsampling.S444)

        val factors = Jpeg.scalingFactors()
        assertTrue(factors.isNotEmpty())
        assertTrue(factors.contains(Scale(1, 1)))
        assertTrue(factors.any { it == Scale(1, 2) || it == Scale(1, 4) || it == Scale(1, 8) })
        assertEquals(8, Scale(1, 4).scaleDimension(32))
        assertEquals(32, Scale(1, 1).scaleDimension(32))

        val half = Jpeg.decompress(jpeg, scale = Scale(1, 2))
        assertEquals(16, half.width)
        assertEquals(16, half.height)
        assertEquals(16 * 16 * 3, half.pixels.size)
        assertColor(half.pixels, (4 * 16 + 4) * 3, 220, 30, 30)
        assertColor(half.pixels, (4 * 16 + 12) * 3, 30, 220, 30)
        assertColor(half.pixels, (12 * 16 + 4) * 3, 30, 30, 220)
        assertColor(half.pixels, (12 * 16 + 12) * 3, 220, 220, 30)

        val cropped = Jpeg.decompress(jpeg, crop = Crop(16, 16, 16, 16))
        assertEquals(16, cropped.width)
        assertEquals(16, cropped.height)
        assertColor(cropped.pixels, (8 * 16 + 8) * 3, 220, 220, 30)

        val openCrop = Jpeg.decompress(jpeg, crop = Crop(16, 16))
        assertEquals(16, openCrop.width)
        assertEquals(16, openCrop.height)
        assertColor(openCrop.pixels, (8 * 16 + 8) * 3, 220, 220, 30)

        val scaledCrop = Jpeg.decompress(jpeg, scale = Scale(1, 2), crop = Crop(8, 8, 8, 8))
        assertEquals(8, scaledCrop.width)
        assertEquals(8, scaledCrop.height)
        assertColor(scaledCrop.pixels, (4 * 8 + 4) * 3, 220, 220, 30)
    }

    @Test
    fun losslessTransforms() {
        val w = 32
        val h = 24
        val pixels = quadrantPixels(w, h)
        val jpeg = Jpeg.compress(pixels, w, h, quality = 95, subsampling = Subsampling.S444)

        fun dims(operation: TransformOperation): Pair<Int, Int> {
            val transformed = Jpeg.transform(jpeg, operation)
            val info = Jpeg.info(transformed)
            return info.width to info.height
        }

        assertEquals(w to h, dims(TransformOperation.NONE))
        assertEquals(w to h, dims(TransformOperation.HFLIP))
        assertEquals(w to h, dims(TransformOperation.VFLIP))
        assertEquals(h to w, dims(TransformOperation.TRANSPOSE))
        assertEquals(h to w, dims(TransformOperation.TRANSVERSE))
        assertEquals(h to w, dims(TransformOperation.ROT90))
        assertEquals(w to h, dims(TransformOperation.ROT180))
        assertEquals(h to w, dims(TransformOperation.ROT270))

        // ROT90 maps top-left (red) to top-right, top-right (green) to
        // bottom-right, bottom-left (blue) to top-left, bottom-right (yellow)
        // to bottom-left.
        val rotated = Jpeg.transform(jpeg, TransformOperation.ROT90)
        val decoded = Jpeg.decompress(rotated)
        assertEquals(h, decoded.width)
        assertEquals(w, decoded.height)
        assertColor(decoded.pixels, (8 * h + 18) * 3, 220, 30, 30, message = "red")
        assertColor(decoded.pixels, (24 * h + 18) * 3, 30, 220, 30, message = "green")
        assertColor(decoded.pixels, (8 * h + 6) * 3, 30, 30, 220, message = "blue")
        assertColor(decoded.pixels, (24 * h + 6) * 3, 220, 220, 30, message = "yellow")

        val square = Jpeg.compress(quadrantPixels(w, w), w, w, quality = 95, subsampling = Subsampling.S444)
        val cropped = Jpeg.transform(square, TransformOperation.NONE, crop = Crop(8, 8, 16, 16))
        val croppedInfo = Jpeg.info(cropped)
        assertEquals(16, croppedInfo.width)
        assertEquals(16, croppedInfo.height)

        val gray = Jpeg.transform(square, TransformOperation.NONE, options = setOf(TransformOption.GRAY))
        assertEquals(ColorSpace.GRAY, Jpeg.info(gray).colorSpace)

        // 35x35 has partial iMCUs, so a perfect 90-degree rotation is impossible.
        val oddPixels = ByteArray(35 * 35 * 3) { 128.toByte() }
        val odd = Jpeg.compress(oddPixels, 35, 35, quality = 90, subsampling = Subsampling.S444)
        assertFailsWith<JpegException> {
            Jpeg.transform(odd, TransformOperation.ROT90, options = setOf(TransformOption.PERFECT))
        }
        val trimmed = Jpeg.transform(odd, TransformOperation.ROT90, options = setOf(TransformOption.TRIM))
        assertTrue(Jpeg.info(trimmed).width > 0)
    }

    @Test
    fun yuvOperations() {
        val w = 32
        val h = 24
        val pixels = quadrantPixels(w, h)

        assertEquals(32, Jpeg.yuvPlaneWidth(0, w, Subsampling.S420))
        assertEquals(16, Jpeg.yuvPlaneWidth(1, w, Subsampling.S420))
        assertEquals(24, Jpeg.yuvPlaneHeight(0, h, Subsampling.S420))
        assertEquals(12, Jpeg.yuvPlaneHeight(1, h, Subsampling.S420))
        assertEquals(32L * 24L, Jpeg.yuvPlaneSize(0, w, 0, h, Subsampling.S420))
        assertEquals(16L * 12L, Jpeg.yuvPlaneSize(1, w, 0, h, Subsampling.S420))

        val expectedSize = Jpeg.yuvBufSize(w, h, Subsampling.S420)
        assertEquals(32L * 24L + 16L * 12L * 2L, expectedSize)
        assertTrue(Jpeg.jpegBufSize(w, h, Subsampling.S420) > 0)

        val yuv = Jpeg.encodeYuv(pixels, w, h, PixelFormat.RGB, Subsampling.S420)
        assertEquals(expectedSize.toInt(), yuv.size)

        val decoded = Jpeg.decodeYuv(yuv, w, h, Subsampling.S420)
        assertEquals(w * h * 3, decoded.size)
        assertColor(decoded, (6 * w + 8) * 3, 220, 30, 30, tolerance = 80)
        assertColor(decoded, (6 * w + 24) * 3, 30, 220, 30, tolerance = 80)
        assertColor(decoded, (18 * w + 8) * 3, 30, 30, 220, tolerance = 80)
        assertColor(decoded, (18 * w + 24) * 3, 220, 220, 30, tolerance = 80)

        val jpeg = Jpeg.compressFromYuv(yuv, w, h, Subsampling.S420)
        val info = Jpeg.info(jpeg)
        assertEquals(w, info.width)
        assertEquals(h, info.height)
        assertEquals(Subsampling.S420, info.subsampling)

        val decompressedYuv = Jpeg.decompressToYuv(jpeg)
        assertEquals(expectedSize.toInt(), decompressedYuv.size)
        val roundTrip = Jpeg.decodeYuv(decompressedYuv, w, h, Subsampling.S420)
        assertColor(roundTrip, (6 * w + 8) * 3, 220, 30, 30, tolerance = 90)

        val scaledYuv = Jpeg.decompressToYuv(jpeg, scale = Scale(1, 2))
        assertEquals(Jpeg.yuvBufSize(w / 2, h / 2, Subsampling.S420).toInt(), scaledYuv.size)
    }

    @Test
    fun iccProfileRoundTrip() {
        val profile = ByteArray(256) { (it * 7 + 3).toByte() }
        val pixels = quadrantPixels()
        val jpeg = Jpeg.compress(
            pixels,
            width,
            height,
            quality = 90,
            subsampling = Subsampling.S444,
            iccProfile = profile,
        )
        val extracted = Jpeg.iccProfile(jpeg)
        assertNotNull(extracted)
        assertContentEquals(profile, extracted)

        JpegCompressor().use { compressor ->
            assertTrue(compressor.iccProfile == null)
            compressor.iccProfile = profile
            assertContentEquals(profile, compressor.iccProfile)
            val encoded = compressor.compress(pixels, width, height)
            assertContentEquals(profile, Jpeg.iccProfile(encoded))
        }

        val plain = Jpeg.compress(pixels, width, height, quality = 90)
        assertTrue(Jpeg.iccProfile(plain) == null)
    }

    @Test
    fun errors() {
        val invalid = "not a jpeg image at all".encodeToByteArray()
        val decodeError = assertFailsWith<JpegException> { Jpeg.decompress(invalid) }
        assertTrue(decodeError.isFatal)
        assertTrue(!decodeError.message.isNullOrEmpty())

        val infoError = assertFailsWith<JpegException> { Jpeg.info(ByteArray(4)) }
        assertTrue(infoError.isFatal)

        val pixels = quadrantPixels()
        assertFailsWith<JpegException> {
            Jpeg.compress(pixels, width, height, quality = 0)
        }
        assertFailsWith<JpegException> {
            Jpeg.compress(pixels, width, height, subsampling = Subsampling.S420, maxMemory = -1)
        }
        assertFailsWith<IllegalArgumentException> {
            Jpeg.compress(ByteArray(10), width, height)
        }
        assertFailsWith<IllegalArgumentException> {
            Jpeg.compress(pixels, 0, height)
        }
        assertFailsWith<IllegalArgumentException> {
            Jpeg.decodeYuv(ByteArray(4), width, height, Subsampling.S420)
        }

        JpegCompressor().use { compressor ->
            compressor.close()
            assertFailsWith<IllegalStateException> {
                compressor.compress(pixels, width, height)
            }
        }
    }

    @Test
    fun transformHandleReuse() {
        val pixels = quadrantPixels()
        val jpeg = Jpeg.compress(pixels, width, height, quality = 95, subsampling = Subsampling.S444)
        JpegTransformer().use { transformer ->
            transformer.maxMemory = 0
            transformer.maxPixels = 0
            transformer.saveMarkers = 2
            transformer.stopOnWarning = false
            val rotated = transformer.transform(jpeg, Transform(TransformOperation.ROT90))
            assertEquals(width, Jpeg.info(rotated).width)
            val flipped = transformer.transform(jpeg, Transform(TransformOperation.HFLIP))
            assertEquals(width, Jpeg.info(flipped).width)
            assertEquals(height, Jpeg.info(flipped).height)
        }
    }
}
