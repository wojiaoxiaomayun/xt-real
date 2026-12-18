cmake_minimum_required(VERSION 3.22)
project(xt LANGUAGES C CXX)

add_library(xt SHARED bridge.c)
target_compile_options(xt PRIVATE -Wall -Wextra -Werror)
target_link_directories(xt PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}")
target_link_libraries(xt PRIVATE voxnexus-mt ggml)
target_link_options(xt PRIVATE "-Wl,-z,max-page-size=16384")

# Speech stays independent of the translation runtime and is loaded on demand.
add_library(xtspeech SHARED phonon.c)
target_compile_options(xtspeech PRIVATE -Wall -Wextra -Werror)
target_link_directories(xtspeech PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}")
target_link_libraries(xtspeech PRIVATE ptts_ffi)
target_link_options(xtspeech PRIVATE "-Wl,-z,max-page-size=16384")

# Standalone fastText inference, no C++ objects shared with the MT engine.
file(GLOB LID_SOURCES CONFIGURE_DEPENDS "fasttext/*.cc")
add_library(xtlid SHARED language_id.cpp ${LID_SOURCES})
target_compile_features(xtlid PRIVATE cxx_std_17)
target_compile_options(xtlid PRIVATE -fvisibility=hidden -ffunction-sections -fdata-sections)
target_link_options(xtlid PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,--gc-sections" "-Wl,--exclude-libs,ALL")
