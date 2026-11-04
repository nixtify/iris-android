cmake_minimum_required(VERSION 3.22.1)

# Iris: upstream also builds the vendored Open JTalk (Japanese) frontend into libopenjtalk-jni.so
# (~8.7 MB). Iris speaks English and German only, so that target is dropped here. Everything else is
# upstream's marmalade-tts-android src/main/cpp/CMakeLists.txt.
project("marmalade-native" LANGUAGES C CXX)

# espeak-ng built from the pinned submodule into libespeak-ng.so (GPL-3.0-or-later).
add_subdirectory(espeak-ng)

# espeak-jni: tiny JNI shim that dlopens libespeak-ng.so from the APK's native-library directory.
add_library(espeak-jni SHARED
        espeak_jni.c
)
find_library(log-lib log)
target_link_libraries(espeak-jni
        ${log-lib}
        dl
)
