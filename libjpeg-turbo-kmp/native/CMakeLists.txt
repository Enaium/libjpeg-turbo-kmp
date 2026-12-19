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

# Compiles the fixed-width helper wrapper and merges it into a copy of the
# statically built TurboJPEG archive produced from the libjpeg-turbo submodule
# (libjpeg-turbo forbids add_subdirectory(), so Gradle configures it as a
# standalone CMake project first and passes the resulting archive in via
# TURBOJPEG_LIB).
#
# Output: TURBOJPEG_KMP_OUTPUT_DIR/libturbojpeg-kmp.a, which the cinterop
# definition embeds into every native klib.

cmake_minimum_required(VERSION 3.21)
project(libjpeg_turbo_kmp_helpers C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

if(NOT DEFINED JPEG_TURBO_SOURCE_DIR)
    set(JPEG_TURBO_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../libjpeg-turbo")
endif()
if(NOT DEFINED TURBOJPEG_LIB)
    message(FATAL_ERROR "TURBOJPEG_LIB must point at the built libturbojpeg.a")
endif()
if(NOT DEFINED TURBOJPEG_KMP_OUTPUT_DIR)
    set(TURBOJPEG_KMP_OUTPUT_DIR "${CMAKE_CURRENT_BINARY_DIR}/out")
endif()

add_library(jpeg_kmp_helpers OBJECT jpeg_kmp_helpers.c)
target_include_directories(jpeg_kmp_helpers PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${JPEG_TURBO_SOURCE_DIR}/src
)

# Linux: provide __isoc23_sscanf for binaries linked against older glibc
# (including Kotlin/Native's bundled sysroot).
if(CMAKE_SYSTEM_NAME STREQUAL "Linux")
    target_sources(jpeg_kmp_helpers PRIVATE glibc_compat.c)
endif()

set(TURBOJPEG_KMP_MERGED "${TURBOJPEG_KMP_OUTPUT_DIR}/libturbojpeg-kmp.a")

add_custom_command(
    OUTPUT ${TURBOJPEG_KMP_MERGED}
    COMMAND ${CMAKE_COMMAND} -E make_directory ${TURBOJPEG_KMP_OUTPUT_DIR}
    COMMAND ${CMAKE_COMMAND} -E copy_if_different ${TURBOJPEG_LIB} ${TURBOJPEG_KMP_MERGED}
    COMMAND ${CMAKE_AR} rcs ${TURBOJPEG_KMP_MERGED} $<TARGET_OBJECTS:jpeg_kmp_helpers>
    DEPENDS ${TURBOJPEG_LIB} $<TARGET_OBJECTS:jpeg_kmp_helpers>
    COMMENT "Merging libjpeg-turbo-kmp helpers into libturbojpeg-kmp.a"
    COMMAND_EXPAND_LISTS
    VERBATIM
)
add_custom_target(turbojpeg-kmp-merged ALL DEPENDS ${TURBOJPEG_KMP_MERGED})
