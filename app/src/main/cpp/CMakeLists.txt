cmake_minimum_required(VERSION 3.22.1)
# Speech and polish are separate shared libraries. Each keeps its own ggml.
project(voxlocal_speech)

# transcribe.cpp 0.6.0, commit fcdf11ce393741db1bf7a84c9d3b6d74c6684866.
# CPU only. armv8-a keeps the binary free of i8mm and SVE. No model file is fetched.
set(TRANSCRIBE_COMMIT "fcdf11ce393741db1bf7a84c9d3b6d74c6684866")
set(TRANSCRIBE_SHA256 "2549f11a50447b95db742844b0c1f7c9eb4a9fa9408aa23ff800e34aa7a1a8a2")

if(NOT CMAKE_TOOLCHAIN_FILE)
    message(FATAL_ERROR "The speech library requires the Android NDK toolchain")
endif()
if(NOT ANDROID_ABI)
    message(FATAL_ERROR "ANDROID_ABI is required")
endif()
if(NOT ANDROID_PLATFORM)
    if(ANDROID_NATIVE_API_LEVEL)
        set(ANDROID_PLATFORM "android-${ANDROID_NATIVE_API_LEVEL}")
    else()
        message(FATAL_ERROR "ANDROID_PLATFORM is required")
    endif()
endif()

include(ExternalProject)

# CMake 3.22, which AGP installs, has no DOWNLOAD_EXTRACT_TIMESTAMP keyword.
# Passing it there is appended to URL_HASH and configure fails.
set(TRANSCRIBE_DOWNLOAD_TIMESTAMP "")
if(CMAKE_VERSION VERSION_GREATER_EQUAL "3.24")
    set(TRANSCRIBE_DOWNLOAD_TIMESTAMP DOWNLOAD_EXTRACT_TIMESTAMP TRUE)
endif()

set(TRANSCRIBE_SOURCE "${CMAKE_BINARY_DIR}/transcribe-src")
set(TRANSCRIBE_BUILD "${CMAKE_BINARY_DIR}/transcribe-build")
set(TRANSCRIBE_PREFIX "${CMAKE_BINARY_DIR}/transcribe-prefix")
set(TRANSCRIBE_ARCHIVE "${TRANSCRIBE_PREFIX}/lib/libtranscribe.a")
set(GGML_ARCHIVE "${TRANSCRIBE_PREFIX}/lib/libggml.a")
set(GGML_CPU_ARCHIVE "${TRANSCRIBE_PREFIX}/lib/libggml-cpu.a")
set(GGML_BASE_ARCHIVE "${TRANSCRIBE_PREFIX}/lib/libggml-base.a")

ExternalProject_Add(transcribe_ep
    URL "https://github.com/handy-computer/transcribe.cpp/archive/${TRANSCRIBE_COMMIT}.tar.gz"
    URL_HASH "SHA256=${TRANSCRIBE_SHA256}"
    ${TRANSCRIBE_DOWNLOAD_TIMESTAMP}
    SOURCE_DIR "${TRANSCRIBE_SOURCE}"
    BINARY_DIR "${TRANSCRIBE_BUILD}"
    UPDATE_COMMAND ""
    CMAKE_ARGS
        -DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE}
        -DANDROID_ABI=${ANDROID_ABI}
        -DANDROID_PLATFORM=${ANDROID_PLATFORM}
        -DANDROID_STL=c++_static
        -DCMAKE_BUILD_TYPE=Release
        -DCMAKE_POSITION_INDEPENDENT_CODE=ON
        -DBUILD_SHARED_LIBS=OFF
        -DTRANSCRIBE_BUILD_SHARED=OFF
        -DTRANSCRIBE_BUILD_TESTS=OFF
        -DTRANSCRIBE_BUILD_EXAMPLES=OFF
        -DTRANSCRIBE_BUILD_TOOLS=OFF
        -DTRANSCRIBE_BUILD_REAL_MODEL_TESTS=OFF
        -DTRANSCRIBE_INSTALL=OFF
        -DTRANSCRIBE_USE_OPENMP=OFF
        -DTRANSCRIBE_USE_SYSTEM_BLAS=OFF
        -DTRANSCRIBE_METAL=OFF
        -DTRANSCRIBE_VULKAN=OFF
        -DTRANSCRIBE_CUDA=OFF
        -DTRANSCRIBE_HIP=OFF
        -DGGML_NATIVE=OFF
        -DGGML_OPENMP=OFF
        -DGGML_BACKEND_DL=OFF
        -DGGML_CPU_ARM_ARCH=armv8-a
    BUILD_COMMAND ${CMAKE_COMMAND} --build <BINARY_DIR> --target transcribe
    INSTALL_COMMAND ${CMAKE_COMMAND}
        -DBUILD_DIR=${TRANSCRIBE_BUILD}
        -DSOURCE_DIR=${TRANSCRIBE_SOURCE}
        -DPREFIX=${TRANSCRIBE_PREFIX}
        -P ${CMAKE_CURRENT_SOURCE_DIR}/install_transcribe.cmake
    BUILD_BYPRODUCTS
        "${TRANSCRIBE_ARCHIVE}"
        "${GGML_ARCHIVE}"
        "${GGML_CPU_ARCHIVE}"
        "${GGML_BASE_ARCHIVE}"
)

add_library(voxlocal_speech SHARED voxlocal_speech.cpp)
add_dependencies(voxlocal_speech transcribe_ep)
target_include_directories(voxlocal_speech PRIVATE "${TRANSCRIBE_PREFIX}/include")
target_compile_features(voxlocal_speech PRIVATE cxx_std_17)
target_compile_options(voxlocal_speech PRIVATE -fvisibility=hidden)

find_library(LOG_LIB log REQUIRED)
target_link_libraries(voxlocal_speech PRIVATE
    -Wl,--whole-archive "${TRANSCRIBE_ARCHIVE}" -Wl,--no-whole-archive
    -Wl,--start-group
    "${GGML_ARCHIVE}"
    "${GGML_CPU_ARCHIVE}"
    "${GGML_BASE_ARCHIVE}"
    -Wl,--end-group
    ${LOG_LIB}
    dl
    m
    atomic
)
target_link_options(voxlocal_speech PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,--no-undefined"
    "-Wl,--exclude-libs,ALL"
)
set_target_properties(voxlocal_speech PROPERTIES
    LINK_DEPENDS "${TRANSCRIBE_ARCHIVE};${GGML_ARCHIVE};${GGML_CPU_ARCHIVE};${GGML_BASE_ARCHIVE}"
)

# llama.cpp v1.2.0, commit 7b923e60af99239b876f33c192b736623ab573cf.
# CPU only. armv8-a keeps the binary free of i8mm and SVE. No model file is fetched.
set(LLAMA_COMMIT "7b923e60af99239b876f33c192b736623ab573cf")
set(LLAMA_SHA256 "f9de435f3b356d0be32198a3db551c100dcf2f6a4c85afb9c0f69a986a422fc0")

set(LLAMA_DOWNLOAD_TIMESTAMP "")
if(CMAKE_VERSION VERSION_GREATER_EQUAL "3.24")
    set(LLAMA_DOWNLOAD_TIMESTAMP DOWNLOAD_EXTRACT_TIMESTAMP TRUE)
endif()

set(LLAMA_SOURCE "${CMAKE_BINARY_DIR}/llama-src")
set(LLAMA_BUILD "${CMAKE_BINARY_DIR}/llama-build")
set(LLAMA_PREFIX "${CMAKE_BINARY_DIR}/llama-prefix")
set(LLAMA_ARCHIVE "${LLAMA_PREFIX}/lib/libllama.a")
set(LLAMA_GGML_ARCHIVE "${LLAMA_PREFIX}/lib/libggml.a")
set(LLAMA_GGML_CPU_ARCHIVE "${LLAMA_PREFIX}/lib/libggml-cpu.a")
set(LLAMA_GGML_BASE_ARCHIVE "${LLAMA_PREFIX}/lib/libggml-base.a")

ExternalProject_Add(llama_ep
    URL "https://github.com/ggml-org/llama.cpp/archive/${LLAMA_COMMIT}.tar.gz"
    URL_HASH "SHA256=${LLAMA_SHA256}"
    ${LLAMA_DOWNLOAD_TIMESTAMP}
    SOURCE_DIR "${LLAMA_SOURCE}"
    BINARY_DIR "${LLAMA_BUILD}"
    UPDATE_COMMAND ""
    CMAKE_ARGS
        -DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE}
        -DANDROID_ABI=${ANDROID_ABI}
        -DANDROID_PLATFORM=${ANDROID_PLATFORM}
        -DANDROID_STL=c++_static
        -DCMAKE_BUILD_TYPE=Release
        -DCMAKE_POSITION_INDEPENDENT_CODE=ON
        -DBUILD_SHARED_LIBS=OFF
        -DLLAMA_BUILD_IS_DEV=OFF
        -DLLAMA_BUILD_COMMON=OFF
        -DLLAMA_BUILD_TESTS=OFF
        -DLLAMA_BUILD_TOOLS=OFF
        -DLLAMA_BUILD_EXAMPLES=OFF
        -DLLAMA_BUILD_SERVER=OFF
        -DLLAMA_BUILD_APP=OFF
        -DLLAMA_BUILD_UI=OFF
        -DLLAMA_BUILD_MTMD=OFF
        -DLLAMA_OPENSSL=OFF
        -DGGML_NATIVE=OFF
        -DGGML_OPENMP=OFF
        -DGGML_BACKEND_DL=OFF
        -DGGML_CPU_ARM_ARCH=armv8-a
        -DGGML_CPU_KLEIDIAI=OFF
        -DGGML_BLAS=OFF
        -DGGML_LLAMAFILE=OFF
        -DGGML_ACCELERATE=OFF
        -DGGML_METAL=OFF
        -DGGML_VULKAN=OFF
        -DGGML_CUDA=OFF
        -DGGML_HIP=OFF
        -DGGML_OPENCL=OFF
        -DGGML_RPC=OFF
        -DGGML_SYCL=OFF
        -DGGML_WEBGPU=OFF
        -DGGML_CCACHE=OFF
    BUILD_COMMAND ${CMAKE_COMMAND} --build <BINARY_DIR> --target llama
    INSTALL_COMMAND ${CMAKE_COMMAND}
        -DBUILD_DIR=${LLAMA_BUILD}
        -DSOURCE_DIR=${LLAMA_SOURCE}
        -DPREFIX=${LLAMA_PREFIX}
        -P ${CMAKE_CURRENT_SOURCE_DIR}/install_llama.cmake
    BUILD_BYPRODUCTS
        "${LLAMA_ARCHIVE}"
        "${LLAMA_GGML_ARCHIVE}"
        "${LLAMA_GGML_CPU_ARCHIVE}"
        "${LLAMA_GGML_BASE_ARCHIVE}"
)

add_library(voxlocal_polish SHARED voxlocal_polish.cpp)
add_dependencies(voxlocal_polish llama_ep)
target_include_directories(voxlocal_polish PRIVATE "${LLAMA_PREFIX}/include")
target_compile_features(voxlocal_polish PRIVATE cxx_std_17)
target_compile_options(voxlocal_polish PRIVATE -fvisibility=hidden)
target_link_libraries(voxlocal_polish PRIVATE
    -Wl,--whole-archive "${LLAMA_ARCHIVE}" -Wl,--no-whole-archive
    -Wl,--start-group
    "${LLAMA_GGML_ARCHIVE}"
    "${LLAMA_GGML_CPU_ARCHIVE}"
    "${LLAMA_GGML_BASE_ARCHIVE}"
    -Wl,--end-group
    ${LOG_LIB}
    dl
    m
    atomic
)
target_link_options(voxlocal_polish PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,--no-undefined"
    "-Wl,--exclude-libs,ALL"
)
set_target_properties(voxlocal_polish PROPERTIES
    LINK_DEPENDS "${LLAMA_ARCHIVE};${LLAMA_GGML_ARCHIVE};${LLAMA_GGML_CPU_ARCHIVE};${LLAMA_GGML_BASE_ARCHIVE}"
)
