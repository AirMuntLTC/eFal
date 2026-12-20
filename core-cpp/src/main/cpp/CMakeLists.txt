cmake_minimum_required(VERSION 3.22.1)
project(efal_cpp LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(efal_cpp SHARED efal_engine.cpp)
find_library(log-lib log)
target_link_libraries(efal_cpp ${log-lib})
