cmake_minimum_required(VERSION 3.22.1)
project(ebooknative C)

# Third-party sources are pinned and downloaded at build time, so the repo stays small.
# libmobi (LGPL-3.0): Kindle formats. libarchive (BSD): RAR and 7Z,
# with liblzma (0BSD), which nearly every 7Z needs. ZIP is handled by the platform.
include(FetchContent)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_POLICY_DEFAULT_CMP0077 NEW)

FetchContent_Declare(libmobi
    GIT_REPOSITORY https://github.com/bfabiszewski/libmobi.git
    GIT_TAG 906274205c11944b628da1c553b255acb1af7c55)
FetchContent_Declare(libarchive
    URL https://github.com/libarchive/libarchive/releases/download/v3.8.9/libarchive-3.8.9.tar.gz
    URL_HASH SHA256=f5a6539059cf5e597dbeda37bfa4874b1e8dea063c8d93bf85a2b44af90a5bd4)

FetchContent_Declare(xz
    URL https://github.com/tukaani-project/xz/releases/download/v5.8.3/xz-5.8.3.tar.gz
    URL_HASH SHA256=3d3a1b973af218114f4f889bbaa2f4c037deaae0c8e815eec381c3d546b974a0)

# DRM support is left out on purpose: protected books are reported, never opened.
set(USE_ENCRYPTION OFF CACHE BOOL "" FORCE)
set(USE_LIBXML2 OFF CACHE BOOL "" FORCE)
set(USE_XMLWRITER ON CACHE BOOL "" FORCE)
set(USE_ZLIB ON CACHE BOOL "" FORCE)

foreach(opt MBEDTLS NETTLE OPENSSL LIBB2 LZ4 LZO ZSTD BZip2 LIBXML2 EXPAT WIN32_XMLLITE PCREPOSIX
        PCRE2POSIX CNG ACL XATTR ICONV TEST TAR CPIO CAT UNZIP INSTALL WERROR)
    set(ENABLE_${opt} OFF CACHE BOOL "" FORCE)
endforeach()

# Only what reads 7Z.
foreach(opt NLS DOC LZIP_DECODER MICROLZMA_ENCODER MICROLZMA_DECODER TOOL_XZDEC TOOL_LZMADEC TOOL_LZMAINFO TOOL_XZ TOOL_SCRIPTS)
    set(XZ_${opt} OFF CACHE BOOL "" FORCE)
endforeach()
set(XZ_THREADS no CACHE STRING "" FORCE)
set(XZ_CHECKS crc32 CACHE STRING "" FORCE)
set(XZ_ENCODERS "" CACHE STRING "" FORCE)
set(XZ_DECODERS lzma1 lzma2 delta x86 CACHE STRING "" FORCE)

FetchContent_GetProperties(xz)
if(NOT xz_POPULATED)
    FetchContent_Populate(xz)
endif()
add_subdirectory(${xz_SOURCE_DIR} ${xz_BINARY_DIR} EXCLUDE_FROM_ALL)
# libarchive looks for an installed library. This one is not built yet, so the answers are given here.
set(ENABLE_LZMA ON CACHE BOOL "" FORCE)
set(LIBLZMA_INCLUDE_DIR ${xz_SOURCE_DIR}/src/liblzma/api CACHE PATH "" FORCE)
set(LIBLZMA_LIBRARY liblzma CACHE STRING "" FORCE)
foreach(answer LIBLZMA_HAS_AUTO_DECODER LIBLZMA_HAS_EASY_ENCODER LIBLZMA_HAS_LZMA_PRESET WITHOUT_LZMA_API_STATIC)
    set(${answer} 1 CACHE INTERNAL "")
endforeach()
set(HAVE_LZMA_STREAM_ENCODER_MT 0 CACHE INTERNAL "")

FetchContent_GetProperties(libmobi)
if(NOT libmobi_POPULATED)
    FetchContent_Populate(libmobi)
endif()
add_subdirectory(${libmobi_SOURCE_DIR} ${libmobi_BINARY_DIR} EXCLUDE_FROM_ALL)
FetchContent_GetProperties(libarchive)
if(NOT libarchive_POPULATED)
    FetchContent_Populate(libarchive)
endif()
add_subdirectory(${libarchive_SOURCE_DIR} ${libarchive_BINARY_DIR} EXCLUDE_FROM_ALL)

add_library(ebooknative SHARED kindle.c archive.c jni.c)
target_include_directories(ebooknative PRIVATE ${libmobi_SOURCE_DIR}/src ${libarchive_SOURCE_DIR}/libarchive)
target_compile_options(ebooknative PRIVATE -Os -ffunction-sections -fdata-sections -fvisibility=hidden)
target_link_libraries(ebooknative PRIVATE mobi archive_static)
target_link_options(ebooknative PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL)
if(NOT ANDROID)
    find_package(JNI REQUIRED)
    target_include_directories(ebooknative PRIVATE ${JNI_INCLUDE_DIRS})
endif()
