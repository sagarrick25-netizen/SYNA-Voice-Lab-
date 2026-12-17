cmake_minimum_required(VERSION 3.22.1)
project(dhvaani LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Prebuilt MNN 3.6.1 ARM64 libraries are fetched by Gradle into
# app/src/main/jniLibs/arm64-v8a and packaged into the APK from there.
# Headers and the MNN Apache-2.0 LICENSE are pinned in app/src/main/cpp/mnn.
set(MNN_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/mnn")
set(MNN_LIB_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}")

if(NOT EXISTS "${MNN_ROOT}/include/MNN/expr/Module.hpp")
    message(FATAL_ERROR
        "MNN headers not found at ${MNN_ROOT}/include. "
        "Keep app/src/main/cpp/mnn/include committed or run scripts/fetch-mnn-android.sh.")
endif()

foreach(lib libMNN.so libMNN_Express.so libc++_shared.so)
    if(NOT EXISTS "${MNN_LIB_DIR}/${lib}")
        message(FATAL_ERROR
            "Missing ${MNN_LIB_DIR}/${lib}. "
            "Run scripts/fetch-mnn-android.sh or let the Gradle downloadMnnLibs task fetch the pinned MNN 3.6.1 archive.")
    endif()
endforeach()

add_library(MNN SHARED IMPORTED)
set_target_properties(MNN PROPERTIES
    IMPORTED_LOCATION "${MNN_LIB_DIR}/libMNN.so"
    IMPORTED_NO_SONAME TRUE)

add_library(MNN_Express SHARED IMPORTED)
set_target_properties(MNN_Express PROPERTIES
    IMPORTED_LOCATION "${MNN_LIB_DIR}/libMNN_Express.so"
    IMPORTED_NO_SONAME TRUE)

add_library(dhvaani SHARED
    dhvaani.cpp
    dhvaani_jni.cpp
)

target_include_directories(dhvaani PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${MNN_ROOT}/include
)

target_compile_options(dhvaani PRIVATE
    -O3 -ffast-math -fvisibility=hidden -Wall -Wextra -Wno-unused-parameter
)

if(ANDROID_ABI STREQUAL "arm64-v8a")
    target_compile_options(dhvaani PRIVATE -march=armv8.2-a+fp16+dotprod)
endif()

target_link_libraries(dhvaani
    MNN
    MNN_Express
    android
    log
)
