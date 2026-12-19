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
 * Stable, fixed-width wrapper around the TurboJPEG 3 API.
 *
 * Kotlin/Native, JNI and Emscripten all consume this header, so the ABI does
 * not depend on platform-specific size_t widths or on cinterop having to map
 * TurboJPEG's struct types. Handles are opaque void pointers.
 */

#ifndef JPEG_KMP_HELPERS_H
#define JPEG_KMP_HELPERS_H

#ifdef __cplusplus
extern "C" {
#endif

/* Must match the pinned libjpeg-turbo submodule release. */
#define JPEG_KMP_TURBOJPEG_VERSION "3.2.2"
#define JPEG_KMP_TURBOJPEG_VERSION_NUMBER 3002002

int jpeg_kmp_version_number(void);
const char *jpeg_kmp_version_string(void);

void *jpeg_kmp_init(int init_type);
void jpeg_kmp_destroy(void *handle);
int jpeg_kmp_set(void *handle, int param, int value);
int jpeg_kmp_get(void *handle, int param);
int jpeg_kmp_error_code(void *handle);
const char *jpeg_kmp_error_str(void *handle);

int jpeg_kmp_set_icc_profile(void *handle, const unsigned char *buf, long long size);
int jpeg_kmp_get_icc_profile(void *handle, unsigned char **buf, long long *size);

long long jpeg_kmp_jpeg_buf_size(int width, int height, int subsamp);
long long jpeg_kmp_yuv_buf_size(int width, int align, int height, int subsamp);
long long jpeg_kmp_yuv_plane_size(int component_id, int width, int stride,
                                  int height, int subsamp);
int jpeg_kmp_yuv_plane_width(int component_id, int width, int subsamp);
int jpeg_kmp_yuv_plane_height(int component_id, int height, int subsamp);

int jpeg_kmp_scaling_factor_count(void);
int jpeg_kmp_scaling_factor(int index, int *num, int *denom);

int jpeg_kmp_compress8(void *handle, const unsigned char *src, int width,
                       int pitch, int height, int pixel_format,
                       unsigned char **out, long long *out_size);
int jpeg_kmp_compress_from_yuv8(void *handle, const unsigned char *src,
                                int width, int align, int height, int subsamp,
                                unsigned char **out, long long *out_size);
int jpeg_kmp_decompress_header(void *handle, const unsigned char *jpeg,
                               long long size);
int jpeg_kmp_decompress8(void *handle, const unsigned char *jpeg,
                         long long size, unsigned char *dst, int pitch,
                         int pixel_format);
int jpeg_kmp_decompress_to_yuv8(void *handle, const unsigned char *jpeg,
                                long long size, unsigned char *dst,
                                int align);
int jpeg_kmp_set_scaling_factor(void *handle, int num, int denom);
int jpeg_kmp_set_cropping_region(void *handle, int x, int y, int width,
                                 int height);
int jpeg_kmp_encode_yuv8(void *handle, const unsigned char *src, int width,
                         int pitch, int height, int pixel_format,
                         unsigned char *dst, int align);
int jpeg_kmp_decode_yuv8(void *handle, const unsigned char *src, int width,
                         int align, int height, int subsamp,
                         unsigned char *dst, int pitch, int pixel_format);
int jpeg_kmp_transform(void *handle, const unsigned char *jpeg, long long size,
                       int x, int y, int width, int height, int op,
                       int options, unsigned char **out, long long *out_size);
void jpeg_kmp_free(void *buf);

#ifdef __cplusplus
}
#endif

#endif /* JPEG_KMP_HELPERS_H */
