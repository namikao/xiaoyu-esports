cmake_minimum_required(VERSION 3.21)

# libxycrypt：Crypt.s() 的 JNI 解密。只做这一件事，保持最小。
# 注意：app/src/main/cpp/CMakeLists.txt 是注入器（可执行文件），与本文件无关。
project(xycrypt LANGUAGES CXX)

add_library(xycrypt SHARED crypt.cpp)

target_compile_features(xycrypt PRIVATE cxx_std_17)

# 不用 STL/异常，libc++ 就不会被拉进来（体积 320KB -> 15KB）
target_compile_options(xycrypt PRIVATE
    -Os
    -fno-exceptions
    -fno-rtti
    -fvisibility=hidden
    -fvisibility-inlines-hidden
    -ffunction-sections
    -fdata-sections)

target_link_options(xycrypt PRIVATE
    -Wl,--gc-sections
    -Wl,--exclude-libs,ALL
    -Wl,--strip-all)
