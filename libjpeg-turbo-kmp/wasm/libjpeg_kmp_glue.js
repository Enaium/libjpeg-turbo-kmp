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

/*
 * Glue between the Emscripten-compiled libjpeg-turbo module (libjpeg_wasm.js)
 * and Kotlin/Wasm. Instantiates the module and exposes every jpeg_kmp_* helper
 * as a global function that Kotlin's external declarations call.
 *
 * Marshaling conventions:
 *   - scalars pass straight through (numbers);
 *   - strings are converted with UTF8ToString;
 *   - 64-bit sizes cross as JS BigInt arguments (WASM_BIGINT=1); returned
 *     sizes are converted to JS numbers (all wasm32 buffers fit in 32 bits)
 *   - byte arrays are copied into the Emscripten heap before a call and
 *     returned as fresh Int8Array copies.
 */

export async function initLibJpegKmp() {
    const mod = await import('./libjpeg_wasm.js');
    const loadLibJpeg = typeof mod.default === 'function' ? mod.default : mod;
    const Module = await loadLibJpeg({});

    const R32 = new Int32Array(16);
    globalThis.jpegKmpResultI32 = R32;
    globalThis.jpegKmpResultI32Get = (index) => R32[index];

    const UTF8 = (p) => (p ? Module.UTF8ToString(p) : '');
    const malloc = (n) => Module._malloc(Math.max(n, 1));
    const free = (p) => { if (p) Module._free(p); };

    const pushBytes = (bytes) => {
        const len = bytes ? bytes.length : 0;
        const ptr = malloc(len);
        if (len > 0) Module.HEAPU8.set(bytes, ptr);
        return { ptr, len };
    };

    const readBytes = (ptr, len) => {
        const out = new Int8Array(len);
        out.set(Module.HEAPU8.subarray(ptr, ptr + len));
        return out;
    };

    /* Calls a helper that returns out through (unsigned char **out, long long *size). */
    const withOutBuffer = (status, outPtrPtr, outSizePtr) => {
        const outPtr = Module.HEAPU32[outPtrPtr >> 2];
        const outSize = Module.HEAPU32[outSizePtr >> 2];
        let result = null;
        if (outPtr) {
            if (status === 0 && outSize > 0) {
                result = readBytes(outPtr, outSize);
            }
            Module._jpeg_kmp_free(outPtr);
        }
        free(outPtrPtr);
        free(outSizePtr);
        return result;
    };

    const newOutSlot = () => {
        const outPtrPtr = Module._malloc(4);
        const outSizePtr = Module._malloc(8);
        Module.HEAPU32[outPtrPtr >> 2] = 0;
        Module.HEAPU32[outSizePtr >> 2] = 0;
        Module.HEAPU32[(outSizePtr + 4) >> 2] = 0;
        return { outPtrPtr, outSizePtr };
    };

    /* ------------------------------------------------------------------
     * Version and instance management
     * ------------------------------------------------------------------ */
    globalThis.jpegKmpVersionString = () => UTF8(Module._jpeg_kmp_version_string());
    globalThis.jpegKmpVersionNumber = () => Module._jpeg_kmp_version_number();
    globalThis.jpegKmpInit = (initType) => Module._jpeg_kmp_init(initType);
    globalThis.jpegKmpDestroy = (handle) => { Module._jpeg_kmp_destroy(handle); };
    globalThis.jpegKmpSet = (handle, param, value) => Module._jpeg_kmp_set(handle, param, value) === 0;
    globalThis.jpegKmpGet = (handle, param) => Module._jpeg_kmp_get(handle, param);
    globalThis.jpegKmpErrorCode = (handle) => Module._jpeg_kmp_error_code(handle);
    globalThis.jpegKmpErrorStr = (handle) => UTF8(Module._jpeg_kmp_error_str(handle));

    /* ------------------------------------------------------------------
     * ICC profile
     * ------------------------------------------------------------------ */
    globalThis.jpegKmpSetICCProfile = (handle, profile) => {
        if (!profile || profile.length === 0) {
            return Module._jpeg_kmp_set_icc_profile(handle, 0, 0n) === 0;
        }
        const input = pushBytes(profile);
        const status = Module._jpeg_kmp_set_icc_profile(handle, input.ptr, BigInt(input.len));
        free(input.ptr);
        return status === 0;
    };

    globalThis.jpegKmpGetICCProfile = (handle) => {
        const sizePtr = Module._malloc(8);
        Module.HEAPU32[sizePtr >> 2] = 0;
        Module.HEAPU32[(sizePtr + 4) >> 2] = 0;
        Module._jpeg_kmp_get_icc_profile(handle, 0, sizePtr);
        const size = Module.HEAPU32[sizePtr >> 2];
        if (!size) {
            free(sizePtr);
            return null;
        }
        const ptrPtr = Module._malloc(4);
        Module.HEAPU32[ptrPtr >> 2] = 0;
        const status = Module._jpeg_kmp_get_icc_profile(handle, ptrPtr, sizePtr);
        const outPtr = Module.HEAPU32[ptrPtr >> 2];
        const outSize = Module.HEAPU32[sizePtr >> 2];
        let result = null;
        if (status === 0 && outPtr && outSize) {
            result = readBytes(outPtr, outSize);
        }
        if (outPtr) Module._jpeg_kmp_free(outPtr);
        free(ptrPtr);
        free(sizePtr);
        return result;
    };

    /* ------------------------------------------------------------------
     * Buffer sizes and scaling factors
     * ------------------------------------------------------------------ */
    globalThis.jpegKmpJPEGBufSize = (width, height, subsampling) =>
        Number(Module._jpeg_kmp_jpeg_buf_size(width, height, subsampling));
    globalThis.jpegKmpYUVBufSize = (width, align, height, subsampling) =>
        Number(Module._jpeg_kmp_yuv_buf_size(width, align, height, subsampling));
    globalThis.jpegKmpYUVPlaneSize = (componentId, width, stride, height, subsampling) =>
        Number(Module._jpeg_kmp_yuv_plane_size(componentId, width, stride, height, subsampling));
    globalThis.jpegKmpYUVPlaneWidth = (componentId, width, subsampling) =>
        Module._jpeg_kmp_yuv_plane_width(componentId, width, subsampling);
    globalThis.jpegKmpYUVPlaneHeight = (componentId, height, subsampling) =>
        Module._jpeg_kmp_yuv_plane_height(componentId, height, subsampling);
    globalThis.jpegKmpScalingFactorCount = () => Module._jpeg_kmp_scaling_factor_count();
    globalThis.jpegKmpScalingFactor = (index) => {
        const buf = Module._malloc(8);
        const status = Module._jpeg_kmp_scaling_factor(index, buf, buf + 4);
        R32[0] = Module.HEAP32[buf >> 2];
        R32[1] = Module.HEAP32[(buf + 4) >> 2];
        R32[2] = status;
        free(buf);
    };

    /* ------------------------------------------------------------------
     * Compression / decompression
     * ------------------------------------------------------------------ */
    globalThis.jpegKmpCompress8 = (handle, src, width, pitch, height, pixelFormat) => {
        const input = pushBytes(src);
        const { outPtrPtr, outSizePtr } = newOutSlot();
        const status = Module._jpeg_kmp_compress8(
            handle, input.ptr, width, pitch, height, pixelFormat, outPtrPtr, outSizePtr,
        );
        free(input.ptr);
        return withOutBuffer(status, outPtrPtr, outSizePtr);
    };

    globalThis.jpegKmpCompressFromYUV8 = (handle, src, width, align, height, subsampling) => {
        const input = pushBytes(src);
        const { outPtrPtr, outSizePtr } = newOutSlot();
        const status = Module._jpeg_kmp_compress_from_yuv8(
            handle, input.ptr, width, align, height, subsampling, outPtrPtr, outSizePtr,
        );
        free(input.ptr);
        return withOutBuffer(status, outPtrPtr, outSizePtr);
    };

    globalThis.jpegKmpDecompressHeader = (handle, jpeg) => {
        const input = pushBytes(jpeg);
        const status = Module._jpeg_kmp_decompress_header(handle, input.ptr, BigInt(input.len));
        free(input.ptr);
        return status === 0;
    };

    globalThis.jpegKmpDecompress8 = (handle, jpeg, dstSize, pitch, pixelFormat) => {
        const input = pushBytes(jpeg);
        const dst = malloc(dstSize);
        const status = Module._jpeg_kmp_decompress8(
            handle, input.ptr, BigInt(input.len), dst, pitch, pixelFormat,
        );
        let result = null;
        if (status === 0) result = readBytes(dst, dstSize);
        free(input.ptr);
        free(dst);
        return result;
    };

    globalThis.jpegKmpDecompressToYUV8 = (handle, jpeg, dstSize, align) => {
        const input = pushBytes(jpeg);
        const dst = malloc(dstSize);
        const status = Module._jpeg_kmp_decompress_to_yuv8(
            handle, input.ptr, BigInt(input.len), dst, align,
        );
        let result = null;
        if (status === 0) result = readBytes(dst, dstSize);
        free(input.ptr);
        free(dst);
        return result;
    };

    globalThis.jpegKmpEncodeYUV8 = (handle, src, width, pitch, height, pixelFormat, dstSize, align) => {
        const input = pushBytes(src);
        const dst = malloc(dstSize);
        const status = Module._jpeg_kmp_encode_yuv8(
            handle, input.ptr, width, pitch, height, pixelFormat, dst, align,
        );
        let result = null;
        if (status === 0) result = readBytes(dst, dstSize);
        free(input.ptr);
        free(dst);
        return result;
    };

    globalThis.jpegKmpDecodeYUV8 = (
        handle, src, width, align, height, subsampling, dstSize, pitch, pixelFormat,
    ) => {
        const input = pushBytes(src);
        const dst = malloc(dstSize);
        const status = Module._jpeg_kmp_decode_yuv8(
            handle, input.ptr, width, align, height, subsampling, dst, pitch, pixelFormat,
        );
        let result = null;
        if (status === 0) result = readBytes(dst, dstSize);
        free(input.ptr);
        free(dst);
        return result;
    };

    globalThis.jpegKmpSetScalingFactor = (handle, num, denom) =>
        Module._jpeg_kmp_set_scaling_factor(handle, num, denom) === 0;
    globalThis.jpegKmpSetCroppingRegion = (handle, x, y, width, height) =>
        Module._jpeg_kmp_set_cropping_region(handle, x, y, width, height) === 0;

    globalThis.jpegKmpTransform = (handle, jpeg, x, y, width, height, operation, options) => {
        const input = pushBytes(jpeg);
        const { outPtrPtr, outSizePtr } = newOutSlot();
        const status = Module._jpeg_kmp_transform(
            handle, input.ptr, BigInt(input.len), x, y, width, height, operation, options, outPtrPtr, outSizePtr,
        );
        free(input.ptr);
        return withOutBuffer(status, outPtrPtr, outSizePtr);
    };

    return Module;
}
