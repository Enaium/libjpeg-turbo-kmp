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

#include "jpeg_kmp_helpers.h"

#include <stdio.h>
#include <string.h>

#include "turbojpeg.h"

int jpeg_kmp_version_number(void) {
    return JPEG_KMP_TURBOJPEG_VERSION_NUMBER;
}

const char *jpeg_kmp_version_string(void) {
    return JPEG_KMP_TURBOJPEG_VERSION;
}

void *jpeg_kmp_init(int init_type) {
    return (void *) tj3Init(init_type);
}

void jpeg_kmp_destroy(void *handle) {
    if (handle != NULL) {
        tj3Destroy((tjhandle) handle);
    }
}

int jpeg_kmp_set(void *handle, int param, int value) {
    return tj3Set((tjhandle) handle, param, value);
}

int jpeg_kmp_get(void *handle, int param) {
    return tj3Get((tjhandle) handle, param);
}

int jpeg_kmp_error_code(void *handle) {
    return tj3GetErrorCode((tjhandle) handle);
}

const char *jpeg_kmp_error_str(void *handle) {
    return tj3GetErrorStr((tjhandle) handle);
}

int jpeg_kmp_set_icc_profile(void *handle, const unsigned char *buf,
                             long long size) {
    if (size < 0) {
        return -1;
    }
    return tj3SetICCProfile((tjhandle) handle, (unsigned char *) buf,
                            (size_t) size);
}

int jpeg_kmp_get_icc_profile(void *handle, unsigned char **buf,
                             long long *size) {
    size_t len = 0;
    int retval;

    retval = tj3GetICCProfile((tjhandle) handle, buf ? buf : NULL, &len);
    if (size != NULL) {
        *size = (long long) len;
    }
    return retval;
}

long long jpeg_kmp_jpeg_buf_size(int width, int height, int subsamp) {
    return (long long) tj3JPEGBufSize(width, height, subsamp);
}

long long jpeg_kmp_yuv_buf_size(int width, int align, int height, int subsamp) {
    return (long long) tj3YUVBufSize(width, align, height, subsamp);
}

long long jpeg_kmp_yuv_plane_size(int component_id, int width, int stride,
                                  int height, int subsamp) {
    return (long long) tj3YUVPlaneSize(component_id, width, stride, height,
                                       subsamp);
}

int jpeg_kmp_yuv_plane_width(int component_id, int width, int subsamp) {
    return tj3YUVPlaneWidth(component_id, width, subsamp);
}

int jpeg_kmp_yuv_plane_height(int component_id, int height, int subsamp) {
    return tj3YUVPlaneHeight(component_id, height, subsamp);
}

int jpeg_kmp_scaling_factor_count(void) {
    int count = 0;
    tj3GetScalingFactors(&count);
    return count;
}

int jpeg_kmp_scaling_factor(int index, int *num, int *denom) {
    int count = 0;
    tjscalingfactor *factors = tj3GetScalingFactors(&count);
    if (factors == NULL || index < 0 || index >= count) {
        return -1;
    }
    if (num != NULL) {
        *num = factors[index].num;
    }
    if (denom != NULL) {
        *denom = factors[index].denom;
    }
    return 0;
}

int jpeg_kmp_compress8(void *handle, const unsigned char *src, int width,
                       int pitch, int height, int pixel_format,
                       unsigned char **out, long long *out_size) {
    size_t size = 0;
    int retval = tj3Compress8((tjhandle) handle, src, width, pitch, height,
                              pixel_format, out, &size);
    if (out_size != NULL) {
        *out_size = (long long) size;
    }
    return retval;
}

int jpeg_kmp_compress_from_yuv8(void *handle, const unsigned char *src,
                                int width, int align, int height, int subsamp,
                                unsigned char **out, long long *out_size) {
    size_t size = 0;
    int retval;

    /* tj3CompressFromYUV8() takes the subsampling level from the instance. */
    if (tj3Set((tjhandle) handle, TJPARAM_SUBSAMP, subsamp) != 0) {
        return -1;
    }
    retval = tj3CompressFromYUV8((tjhandle) handle, src, width, align, height,
                                 out, &size);
    if (out_size != NULL) {
        *out_size = (long long) size;
    }
    return retval;
}

int jpeg_kmp_decompress_header(void *handle, const unsigned char *jpeg,
                               long long size) {
    if (size < 0) {
        return -1;
    }
    return tj3DecompressHeader((tjhandle) handle, jpeg, (size_t) size);
}

int jpeg_kmp_decompress8(void *handle, const unsigned char *jpeg,
                         long long size, unsigned char *dst, int pitch,
                         int pixel_format) {
    if (size < 0) {
        return -1;
    }
    return tj3Decompress8((tjhandle) handle, jpeg, (size_t) size, dst, pitch,
                          pixel_format);
}

int jpeg_kmp_decompress_to_yuv8(void *handle, const unsigned char *jpeg,
                                long long size, unsigned char *dst,
                                int align) {
    if (size < 0) {
        return -1;
    }
    return tj3DecompressToYUV8((tjhandle) handle, jpeg, (size_t) size, dst,
                               align);
}

int jpeg_kmp_set_scaling_factor(void *handle, int num, int denom) {
    tjscalingfactor factor;
    factor.num = num;
    factor.denom = denom;
    return tj3SetScalingFactor((tjhandle) handle, factor);
}

int jpeg_kmp_set_cropping_region(void *handle, int x, int y, int width,
                                 int height) {
    tjregion region;
    region.x = x;
    region.y = y;
    region.w = width;
    region.h = height;
    return tj3SetCroppingRegion((tjhandle) handle, region);
}

int jpeg_kmp_encode_yuv8(void *handle, const unsigned char *src, int width,
                         int pitch, int height, int pixel_format,
                         unsigned char *dst, int align) {
    return tj3EncodeYUV8((tjhandle) handle, src, width, pitch, height,
                         pixel_format, dst, align);
}

int jpeg_kmp_decode_yuv8(void *handle, const unsigned char *src, int width,
                         int align, int height, int subsamp,
                         unsigned char *dst, int pitch, int pixel_format) {
    return tj3DecodeYUV8((tjhandle) handle, src, align, dst, width, pitch,
                         height, pixel_format);
}

int jpeg_kmp_transform(void *handle, const unsigned char *jpeg, long long size,
                       int x, int y, int width, int height, int op,
                       int options, unsigned char **out, long long *out_size) {
    tjtransform transform;
    unsigned char *dst = NULL;
    size_t dst_size = 0;
    int retval;

    if (size < 0) {
        return -1;
    }
    memset(&transform, 0, sizeof(transform));
    transform.r.x = x;
    transform.r.y = y;
    transform.r.w = width;
    transform.r.h = height;
    transform.op = op;
    transform.options = options;

    retval = tj3Transform((tjhandle) handle, jpeg, (size_t) size, 1, &dst,
                          &dst_size, &transform);
    if (retval == 0 && out != NULL) {
        *out = dst;
    }
    if (out_size != NULL) {
        *out_size = (long long) dst_size;
    }
    return retval;
}

void jpeg_kmp_free(void *buf) {
    tj3Free(buf);
}
