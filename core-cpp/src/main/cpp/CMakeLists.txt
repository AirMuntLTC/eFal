cmake_minimum_required(VERSION 3.22.1)
project(efal_cpp LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    efal_cpp
    SHARED
    efal_engine.cpp
    media_pipeline.cpp
    feed_buffer.cpp
    simd_neon_ops.cpp
)

target_include_directories(efal_cpp PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})

target_compile_options(efal_cpp PRIVATE
    -O3
    -ffast-math
    -fvisibility=hidden
    -Wall
    -Wextra
)

find_library(log-lib log)
target_link_libraries(efal_cpp PRIVATE ${log-lib})
