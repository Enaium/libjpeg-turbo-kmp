# Copyright (c) 2026 Enaium
#
# Permission is hereby granted, free of charge, to any person obtaining a copy
# of this software and associated documentation files (the "Software"), to deal
# in the Software without restriction, including without limitation the rights
# to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
# copies of the Software, and to permit persons to whom the Software is
# furnished to do so, subject to the following conditions:
#
# The above copyright notice and this permission notice shall be included in all
# copies or substantial portions of the Software.
#
# THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
# IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
# FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
# AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
# LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
# OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
# SOFTWARE.

# Builds libjpeg_jni (JNI bridge + bundled libjpeg-turbo static library) as a
# shared library for the JVM/Android target.
#
# libjpeg-turbo forbids add_subdirectory(), so its static library is built as a
# separate CMake project by Gradle and passed in via TURBOJPEG_LIB.

cmake_minimum_required(VERSION 3.21)
project(libjpeg_turbo_kmp_jni C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

if(NOT DEFINED TURBOJPEG_LIB)
    message(FATAL_ERROR "TURBOJPEG_LIB must point at the built libturbojpeg.a")
endif()
if(NOT DEFINED TURBOJPEG_INCLUDE_DIR)
    set(TURBOJPEG_INCLUDE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../libjpeg-turbo/src")
endif()
if(NOT DEFINED JPEG_TURBO_KMP_DIR)
    set(JPEG_TURBO_KMP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../libjpeg-turbo-kmp")
endif()

add_library(turbojpeg_kmp STATIC IMPORTED)
set_target_properties(turbojpeg_kmp PROPERTIES IMPORTED_LOCATION "${TURBOJPEG_LIB}")

add_library(jpeg_jni SHARED
    turbojpeg_jni.c
    ${JPEG_TURBO_KMP_DIR}/native/jpeg_kmp_helpers.c
)

if(UNIX AND NOT APPLE AND NOT ANDROID)
    target_sources(jpeg_jni PRIVATE ${JPEG_TURBO_KMP_DIR}/native/glibc_compat.c)
endif()

target_include_directories(jpeg_jni PRIVATE
    ${JPEG_TURBO_KMP_DIR}/native
    ${TURBOJPEG_INCLUDE_DIR}
)

if(ANDROID_JNI)
    # The NDK sysroot ships jni.h on the compiler's default include path; the
    # host JDK's headers are wrong for cross-compilation.
elseif(JNI_INCLUDE_DIR)
    target_include_directories(jpeg_jni PRIVATE ${JNI_INCLUDE_DIR})
    if(JNI_INCLUDE_DIR_PLATFORM)
        target_include_directories(jpeg_jni PRIVATE ${JNI_INCLUDE_DIR_PLATFORM})
    endif()
else()
    find_package(JNI REQUIRED)
    target_include_directories(jpeg_jni PRIVATE ${JNI_INCLUDE_DIRS})
endif()

target_link_libraries(jpeg_jni PRIVATE turbojpeg_kmp)
if(NOT WIN32)
    target_link_libraries(jpeg_jni PRIVATE m)
endif()

if(WIN32)
    set_target_properties(jpeg_jni PROPERTIES PREFIX "")
endif()
