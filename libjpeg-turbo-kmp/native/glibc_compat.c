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
 * glibc compatibility shim, Linux only.
 *
 * libjpeg-turbo built on a modern distro (glibc >= 2.38) redirects sscanf()
 * (used by jmemmgr.c to parse JPEGMEM) to the C23-semantics symbol
 * __isoc23_sscanf, which the Kotlin/Native bundled Linux sysroot (glibc 2.19)
 * and older runtime glibc do not provide. The asm label calls the classic
 * vsscanf directly so the wrapper cannot recurse into the C23 name.
 *
 * This object is only pulled from the archive when referenced, so it is
 * harmless on systems where the real symbol exists.
 */

#define _GNU_SOURCE 1
#include <stdarg.h>
#include <stdio.h>

extern int jpeg_kmp_glibc_vsscanf(const char *s, const char *format, va_list ap)
    __asm__("vsscanf");

int __isoc23_sscanf(const char *s, const char *format, ...)
{
    va_list ap;
    int result;
    va_start(ap, format);
    result = jpeg_kmp_glibc_vsscanf(s, format, ap);
    va_end(ap);
    return result;
}
