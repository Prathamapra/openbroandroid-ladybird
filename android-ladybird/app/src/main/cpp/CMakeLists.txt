cmake_minimum_required(VERSION 3.22.1)
project(openbro_ladybird LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

option(ENABLE_LADYBIRD_ENGINE "Link directly against upstream LadybirdBrowser/ladybird source" OFF)
set(LADYBIRD_SOURCE_DIR "" CACHE PATH "Path to official LadybirdBrowser/ladybird checkout")

find_library(ANDROID_LOG_LIB log REQUIRED)
find_library(ANDROID_LIB android REQUIRED)
find_library(ANDROID_EGL_LIB EGL REQUIRED)
find_library(ANDROID_GLES3_LIB GLESv3 REQUIRED)
find_library(ANDROID_AAUDIO_LIB aaudio REQUIRED)
find_library(ANDROID_MEDIANDK_LIB mediandk REQUIRED)
find_library(ANDROID_NATIVEWINDOW_LIB nativewindow REQUIRED)

add_library(openbro_ladybird SHARED
    android_platform_shims.cpp
    ladybird_android_bridge.cpp
)

target_include_directories(openbro_ladybird PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_link_libraries(openbro_ladybird PRIVATE
    ${ANDROID_LOG_LIB}
    ${ANDROID_LIB}
    ${ANDROID_EGL_LIB}
    ${ANDROID_GLES3_LIB}
    ${ANDROID_AAUDIO_LIB}
    ${ANDROID_MEDIANDK_LIB}
    ${ANDROID_NATIVEWINDOW_LIB}
)

if(ENABLE_LADYBIRD_ENGINE)
    if(NOT EXISTS "${LADYBIRD_SOURCE_DIR}/CMakeLists.txt")
        message(FATAL_ERROR
            "ENABLE_LADYBIRD_ENGINE=ON but LADYBIRD_SOURCE_DIR ('${LADYBIRD_SOURCE_DIR}') "
            "does not contain CMakeLists.txt. Run android-ladybird/scripts/fetch-ladybird.sh first."
        )
    endif()

    message(STATUS "Configuring upstream Ladybird engine from: ${LADYBIRD_SOURCE_DIR}")

    # Disable desktop UI toolkits, tests, and install rules when cross-compiling for Android.
    set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
    set(ENABLE_QT OFF CACHE BOOL "" FORCE)
    set(ENABLE_GUI_TARGETS OFF CACHE BOOL "" FORCE)
    set(LADYBIRD_ENABLE_INSTALL OFF CACHE BOOL "" FORCE)
    set(ENABLE_COMPILETIME_FORMAT_CHECK OFF CACHE BOOL "" FORCE)

    add_subdirectory("${LADYBIRD_SOURCE_DIR}" "${CMAKE_BINARY_DIR}/ladybird-upstream" EXCLUDE_FROM_ALL)

    target_compile_definitions(openbro_ladybird PRIVATE OPENBRO_HAS_UPSTREAM_LADYBIRD=1)
    target_include_directories(openbro_ladybird PRIVATE
        "${LADYBIRD_SOURCE_DIR}"
        "${LADYBIRD_SOURCE_DIR}/Libraries"
        "${LADYBIRD_SOURCE_DIR}/Services"
        "${CMAKE_BINARY_DIR}/ladybird-upstream"
    )

    # Link the upstream targets that exist in this Ladybird checkout.
    # Upstream renames/splits targets occasionally; check docs/LADYBIRD_ANDROID_PORT.md if a target fails to resolve.
    foreach(lb_target
        AK
        LibCore
        LibIPC
        LibGfx
        LibJS
        LibWeb
        LibWebView
        LibHTTP
        LibTLS
        LibUnicode
        LibMedia
    )
        if(TARGET ${lb_target})
            target_link_libraries(openbro_ladybird PRIVATE ${lb_target})
            message(STATUS "Linked upstream Ladybird target: ${lb_target}")
        else()
            message(WARNING "Upstream Ladybird target not found (verify commit layout): ${lb_target}")
        endif()
    endforeach()
else()
    target_compile_definitions(openbro_ladybird PRIVATE OPENBRO_HAS_UPSTREAM_LADYBIRD=0)
    message(STATUS "Building openbro_ladybird bridge shell (ENABLE_LADYBIRD_ENGINE=OFF)")
endif()
