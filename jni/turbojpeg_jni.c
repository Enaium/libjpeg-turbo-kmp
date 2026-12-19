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

// JNI bridge for the JVM and Android targets. Every exported function maps 1:1
// to an `external fun` on cn.enaium.jpeg.Jni and delegates to the stable
// wrapper in libjpeg-turbo-kmp/native/jpeg_kmp_helpers.h.

#include <jni.h>
#include <limits.h>
#include <stdint.h>
#include <stdlib.h>

#include "jpeg_kmp_helpers.h"

static void *handle_of(jlong handle) {
    return (void *) (intptr_t) handle;
}

static unsigned char *copy_array(JNIEnv *env, jbyteArray array, jsize *length) {
    jsize len;
    unsigned char *buf;

    if (array == NULL) {
        *length = 0;
        return NULL;
    }
    len = (*env)->GetArrayLength(env, array);
    buf = (unsigned char *) malloc((size_t) (len > 0 ? len : 1));
    if (buf == NULL) {
        *length = 0;
        return NULL;
    }
    if (len > 0) {
        (*env)->GetByteArrayRegion(env, array, 0, len, (jbyte *) buf);
    }
    *length = len;
    return buf;
}

static jbyteArray new_array(JNIEnv *env, const unsigned char *buf, jlong len) {
    jbyteArray array;

    if (buf == NULL || len < 0 || len > INT_MAX) {
        return NULL;
    }
    array = (*env)->NewByteArray(env, (jsize) len);
    if (array == NULL) {
        return NULL;
    }
    if (len > 0) {
        (*env)->SetByteArrayRegion(env, array, 0, (jsize) len, (const jbyte *) buf);
    }
    return array;
}

static jstring new_string(JNIEnv *env, const char *str) {
    return (*env)->NewStringUTF(env, str != NULL ? str : "Unknown error");
}

JNIEXPORT jint JNICALL Java_cn_enaium_jpeg_Jni_nativeVersionNumber(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    return (jint) jpeg_kmp_version_number();
}

JNIEXPORT jstring JNICALL Java_cn_enaium_jpeg_Jni_nativeVersionString(JNIEnv *env, jobject thiz) {
    (void) thiz;
    return new_string(env, jpeg_kmp_version_string());
}

JNIEXPORT jlong JNICALL Java_cn_enaium_jpeg_Jni_nativeInit(JNIEnv *env, jobject thiz,
                                                            jint init_type) {
    (void) env;
    (void) thiz;
    return (jlong) (intptr_t) jpeg_kmp_init((int) init_type);
}

JNIEXPORT void JNICALL Java_cn_enaium_jpeg_Jni_nativeDestroy(JNIEnv *env, jobject thiz,
                                                             jlong handle) {
    (void) env;
    (void) thiz;
    jpeg_kmp_destroy(handle_of(handle));
}

JNIEXPORT jboolean JNICALL Java_cn_enaium_jpeg_Jni_nativeSet(JNIEnv *env, jobject thiz,
                                                             jlong handle, jint param,
                                                             jint value) {
    (void) env;
    (void) thiz;
    return jpeg_kmp_set(handle_of(handle), (int) param, (int) value) == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL Java_cn_enaium_jpeg_Jni_nativeGet(JNIEnv *env, jobject thiz,
                                                        jlong handle, jint param) {
    (void) env;
    (void) thiz;
    return (jint) jpeg_kmp_get(handle_of(handle), (int) param);
}

JNIEXPORT jint JNICALL Java_cn_enaium_jpeg_Jni_nativeErrorCode(JNIEnv *env, jobject thiz,
                                                              jlong handle) {
    (void) env;
    (void) thiz;
    return (jint) jpeg_kmp_error_code(handle_of(handle));
}

JNIEXPORT jstring JNICALL Java_cn_enaium_jpeg_Jni_nativeErrorString(JNIEnv *env, jobject thiz,
                                                                    jlong handle) {
    (void) thiz;
    return new_string(env, jpeg_kmp_error_str(handle_of(handle)));
}

JNIEXPORT jboolean JNICALL Java_cn_enaium_jpeg_Jni_nativeSetICCProfile(JNIEnv *env, jobject thiz,
                                                                       jlong handle,
                                                                       jbyteArray profile) {
    void *h = handle_of(handle);
    unsigned char *buf;
    jsize len;
    int status;

    (void) thiz;
    if (profile == NULL) {
        return jpeg_kmp_set_icc_profile(h, NULL, 0) == 0 ? JNI_TRUE : JNI_FALSE;
    }
    buf = copy_array(env, profile, &len);
    if (buf == NULL) {
        return JNI_FALSE;
    }
    status = jpeg_kmp_set_icc_profile(h, buf, (long long) len);
    free(buf);
    return status == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jbyteArray JNICALL Java_cn_enaium_jpeg_Jni_nativeGetICCProfile(JNIEnv *env,
                                                                         jobject thiz,
                                                                         jlong handle) {
    void *h = handle_of(handle);
    long long size = 0;
    unsigned char *buf = NULL;
    jbyteArray result;

    (void) thiz;
    jpeg_kmp_get_icc_profile(h, NULL, &size);
    if (size <= 0 || size > INT_MAX) {
        return NULL;
    }
    if (jpeg_kmp_get_icc_profile(h, &buf, &size) != 0 || buf == NULL) {
        if (buf != NULL) {
            jpeg_kmp_free(buf);
        }
        return NULL;
    }
    result = new_array(env, buf, size);
    jpeg_kmp_free(buf);
    return result;
}

JNIEXPORT jlong JNICALL Java_cn_enaium_jpeg_Jni_nativeJPEGBufSize(JNIEnv *env, jobject thiz,
                                                                  jint width, jint height,
                                                                  jint subsampling) {
    (void) env;
    (void) thiz;
    return (jlong) jpeg_kmp_jpeg_buf_size((int) width, (int) height, (int) subsampling);
}

JNIEXPORT jlong JNICALL Java_cn_enaium_jpeg_Jni_nativeYUVBufSize(JNIEnv *env, jobject thiz,
                                                                 jint width, jint align,
                                                                 jint height, jint subsampling) {
    (void) env;
    (void) thiz;
    return (jlong) jpeg_kmp_yuv_buf_size((int) width, (int) align, (int) height,
                                         (int) subsampling);
}

JNIEXPORT jlong JNICALL Java_cn_enaium_jpeg_Jni_nativeYUVPlaneSize(JNIEnv *env, jobject thiz,
                                                                   jint component_id, jint width,
                                                                   jint stride, jint height,
                                                                   jint subsampling) {
    (void) env;
    (void) thiz;
    return (jlong) jpeg_kmp_yuv_plane_size((int) component_id, (int) width, (int) stride,
                                           (int) height, (int) subsampling);
}

JNIEXPORT jint JNICALL Java_cn_enaium_jpeg_Jni_nativeYUVPlaneWidth(JNIEnv *env, jobject thiz,
                                                                   jint component_id, jint width,
                                                                   jint subsampling) {
    (void) env;
    (void) thiz;
    return (jint) jpeg_kmp_yuv_plane_width((int) component_id, (int) width, (int) subsampling);
}

JNIEXPORT jint JNICALL Java_cn_enaium_jpeg_Jni_nativeYUVPlaneHeight(JNIEnv *env, jobject thiz,
                                                                    jint component_id,
                                                                    jint height,
                                                                    jint subsampling) {
    (void) env;
    (void) thiz;
    return (jint) jpeg_kmp_yuv_plane_height((int) component_id, (int) height, (int) subsampling);
}

JNIEXPORT jintArray JNICALL Java_cn_enaium_jpeg_Jni_nativeScalingFactors(JNIEnv *env,
                                                                          jobject thiz) {
    jint count = (jint) jpeg_kmp_scaling_factor_count();
    jintArray array;
    jint *values;
    jint i;

    (void) thiz;
    if (count <= 0) {
        return (*env)->NewIntArray(env, 0);
    }
    array = (*env)->NewIntArray(env, count * 2);
    if (array == NULL) {
        return NULL;
    }
    values = (jint *) malloc((size_t) (count * 2) * sizeof(jint));
    if (values == NULL) {
        return NULL;
    }
    for (i = 0; i < count; i++) {
        int num = 0;
        int denom = 1;
        jpeg_kmp_scaling_factor((int) i, &num, &denom);
        values[i * 2] = (jint) num;
        values[i * 2 + 1] = (jint) denom;
    }
    (*env)->SetIntArrayRegion(env, array, 0, count * 2, values);
    free(values);
    return array;
}

JNIEXPORT jbyteArray JNICALL Java_cn_enaium_jpeg_Jni_nativeCompress8(
    JNIEnv *env, jobject thiz, jlong handle, jbyteArray src, jint width, jint pitch,
    jint height, jint pixel_format) {
    unsigned char *src_buf;
    unsigned char *out = NULL;
    long long out_size = 0;
    jsize src_len = 0;
    jbyteArray result;
    int status;

    (void) thiz;
    src_buf = copy_array(env, src, &src_len);
    if (src_buf == NULL) {
        return NULL;
    }
    status = jpeg_kmp_compress8(handle_of(handle), src_buf, (int) width, (int) pitch,
                                (int) height, (int) pixel_format, &out, &out_size);
    free(src_buf);
    if (status != 0 || out == NULL) {
        if (out != NULL) {
            jpeg_kmp_free(out);
        }
        return NULL;
    }
    result = new_array(env, out, out_size);
    jpeg_kmp_free(out);
    return result;
}

JNIEXPORT jbyteArray JNICALL Java_cn_enaium_jpeg_Jni_nativeCompressFromYUV8(
    JNIEnv *env, jobject thiz, jlong handle, jbyteArray src, jint width, jint align,
    jint height, jint subsampling) {
    unsigned char *src_buf;
    unsigned char *out = NULL;
    long long out_size = 0;
    jsize src_len = 0;
    jbyteArray result;
    int status;

    (void) thiz;
    src_buf = copy_array(env, src, &src_len);
    if (src_buf == NULL) {
        return NULL;
    }
    status = jpeg_kmp_compress_from_yuv8(handle_of(handle), src_buf, (int) width, (int) align,
                                         (int) height, (int) subsampling, &out, &out_size);
    free(src_buf);
    if (status != 0 || out == NULL) {
        if (out != NULL) {
            jpeg_kmp_free(out);
        }
        return NULL;
    }
    result = new_array(env, out, out_size);
    jpeg_kmp_free(out);
    return result;
}

JNIEXPORT jboolean JNICALL Java_cn_enaium_jpeg_Jni_nativeDecompressHeader(
    JNIEnv *env, jobject thiz, jlong handle, jbyteArray jpeg) {
    unsigned char *jpeg_buf;
    jsize jpeg_len = 0;
    int status;

    (void) thiz;
    jpeg_buf = copy_array(env, jpeg, &jpeg_len);
    if (jpeg_buf == NULL) {
        return JNI_FALSE;
    }
    status = jpeg_kmp_decompress_header(handle_of(handle), jpeg_buf, (long long) jpeg_len);
    free(jpeg_buf);
    return status == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_cn_enaium_jpeg_Jni_nativeDecompress8(
    JNIEnv *env, jobject thiz, jlong handle, jbyteArray jpeg, jbyteArray dst, jint pitch,
    jint pixel_format) {
    unsigned char *jpeg_buf;
    jsize jpeg_len = 0;
    jbyte *dst_ptr;
    int status;

    (void) thiz;
    jpeg_buf = copy_array(env, jpeg, &jpeg_len);
    if (jpeg_buf == NULL) {
        return JNI_FALSE;
    }
    dst_ptr = (*env)->GetByteArrayElements(env, dst, NULL);
    if (dst_ptr == NULL) {
        free(jpeg_buf);
        return JNI_FALSE;
    }
    status = jpeg_kmp_decompress8(handle_of(handle), jpeg_buf, (long long) jpeg_len,
                                  (unsigned char *) dst_ptr, (int) pitch, (int) pixel_format);
    (*env)->ReleaseByteArrayElements(env, dst, dst_ptr, 0);
    free(jpeg_buf);
    return status == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_cn_enaium_jpeg_Jni_nativeDecompressToYUV8(
    JNIEnv *env, jobject thiz, jlong handle, jbyteArray jpeg, jbyteArray dst, jint align) {
    unsigned char *jpeg_buf;
    jsize jpeg_len = 0;
    jbyte *dst_ptr;
    int status;

    (void) thiz;
    jpeg_buf = copy_array(env, jpeg, &jpeg_len);
    if (jpeg_buf == NULL) {
        return JNI_FALSE;
    }
    dst_ptr = (*env)->GetByteArrayElements(env, dst, NULL);
    if (dst_ptr == NULL) {
        free(jpeg_buf);
        return JNI_FALSE;
    }
    status = jpeg_kmp_decompress_to_yuv8(handle_of(handle), jpeg_buf, (long long) jpeg_len,
                                         (unsigned char *) dst_ptr, (int) align);
    (*env)->ReleaseByteArrayElements(env, dst, dst_ptr, 0);
    free(jpeg_buf);
    return status == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_cn_enaium_jpeg_Jni_nativeEncodeYUV8(
    JNIEnv *env, jobject thiz, jlong handle, jbyteArray src, jint width, jint pitch,
    jint height, jint pixel_format, jbyteArray dst, jint align) {
    unsigned char *src_buf;
    jsize src_len = 0;
    jbyte *dst_ptr;
    int status;

    (void) thiz;
    src_buf = copy_array(env, src, &src_len);
    if (src_buf == NULL) {
        return JNI_FALSE;
    }
    dst_ptr = (*env)->GetByteArrayElements(env, dst, NULL);
    if (dst_ptr == NULL) {
        free(src_buf);
        return JNI_FALSE;
    }
    status = jpeg_kmp_encode_yuv8(handle_of(handle), src_buf, (int) width, (int) pitch,
                                  (int) height, (int) pixel_format,
                                  (unsigned char *) dst_ptr, (int) align);
    (*env)->ReleaseByteArrayElements(env, dst, dst_ptr, 0);
    free(src_buf);
    return status == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_cn_enaium_jpeg_Jni_nativeDecodeYUV8(
    JNIEnv *env, jobject thiz, jlong handle, jbyteArray src, jint width, jint align,
    jint height, jint subsampling, jbyteArray dst, jint pitch, jint pixel_format) {
    unsigned char *src_buf;
    jsize src_len = 0;
    jbyte *dst_ptr;
    int status;

    (void) thiz;
    src_buf = copy_array(env, src, &src_len);
    if (src_buf == NULL) {
        return JNI_FALSE;
    }
    dst_ptr = (*env)->GetByteArrayElements(env, dst, NULL);
    if (dst_ptr == NULL) {
        free(src_buf);
        return JNI_FALSE;
    }
    status = jpeg_kmp_decode_yuv8(handle_of(handle), src_buf, (int) width, (int) align,
                                  (int) height, (int) subsampling,
                                  (unsigned char *) dst_ptr, (int) pitch, (int) pixel_format);
    (*env)->ReleaseByteArrayElements(env, dst, dst_ptr, 0);
    free(src_buf);
    return status == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_cn_enaium_jpeg_Jni_nativeSetScalingFactor(
    JNIEnv *env, jobject thiz, jlong handle, jint num, jint denom) {
    (void) env;
    (void) thiz;
    return jpeg_kmp_set_scaling_factor(handle_of(handle), (int) num, (int) denom) == 0
           ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_cn_enaium_jpeg_Jni_nativeSetCroppingRegion(
    JNIEnv *env, jobject thiz, jlong handle, jint x, jint y, jint width, jint height) {
    (void) env;
    (void) thiz;
    return jpeg_kmp_set_cropping_region(handle_of(handle), (int) x, (int) y, (int) width,
                                        (int) height) == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jbyteArray JNICALL Java_cn_enaium_jpeg_Jni_nativeTransform(
    JNIEnv *env, jobject thiz, jlong handle, jbyteArray jpeg, jint x, jint y, jint width,
    jint height, jint operation, jint options) {
    unsigned char *jpeg_buf;
    unsigned char *out = NULL;
    long long out_size = 0;
    jsize jpeg_len = 0;
    jbyteArray result;
    int status;

    (void) thiz;
    jpeg_buf = copy_array(env, jpeg, &jpeg_len);
    if (jpeg_buf == NULL) {
        return NULL;
    }
    status = jpeg_kmp_transform(handle_of(handle), jpeg_buf, (long long) jpeg_len, (int) x,
                                (int) y, (int) width, (int) height, (int) operation,
                                (int) options, &out, &out_size);
    free(jpeg_buf);
    if (status != 0 || out == NULL) {
        if (out != NULL) {
            jpeg_kmp_free(out);
        }
        return NULL;
    }
    result = new_array(env, out, out_size);
    jpeg_kmp_free(out);
    return result;
}
