cmake_minimum_required(VERSION 3.22.1)
project("vani_audio" LANGUAGES CXX)
​find_package(oboe REQUIRED CONFIG)
find_library(log-lib log)
​add_library(
vani_audio
SHARED
oboe_mic_pipe.cpp
energy_vad.cpp
jni_bridge.cpp
)
​target_include_directories(vani_audio PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
​target_compile_options(vani_audio PRIVATE
-O3
-ffast-math
-fno-exceptions
-fno-rtti
-Wall
-Wextra
)
​target_link_libraries(
vani_audio
oboe::oboe
${log-lib}
)
