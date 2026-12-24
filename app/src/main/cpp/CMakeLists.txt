cmake_minimum_required(VERSION 3.22.1)
project("miharmidiplayer")

set(FLUIDSYNTH_DIR ${CMAKE_CURRENT_SOURCE_DIR}/fluidsynth)

add_library(fluidsynth SHARED IMPORTED)
set_target_properties(fluidsynth PROPERTIES
    IMPORTED_LOCATION ${FLUIDSYNTH_DIR}/lib/${ANDROID_ABI}/libfluidsynth.so
)

file(GLOB LAME_SOURCES "${CMAKE_CURRENT_SOURCE_DIR}/lame/*.c")
add_library(mp3lame STATIC ${LAME_SOURCES})
target_include_directories(mp3lame PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}/lame")
target_compile_definitions(mp3lame PRIVATE
    STDC_HEADERS
    HAVE_STDINT_H=1
    HAVE_INTTYPES_H=1
    HAVE_STRCHR=1
    HAVE_MEMCPY=1
)

add_library(miharmidiengine SHARED
    midi_engine.cpp
)

target_include_directories(miharmidiengine PRIVATE
    ${FLUIDSYNTH_DIR}/include
    ${CMAKE_CURRENT_SOURCE_DIR}/lame
)

find_library(log-lib log)

target_link_libraries(miharmidiengine
    fluidsynth
    mp3lame
    ${log-lib}
)
