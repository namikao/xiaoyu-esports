cmake_minimum_required(VERSION 3.21)

# 只产出可执行文件 andkittyinjector（arm64-v8a）。Gradle 不引用这个目录，
# 由 CI 用 NDK 独立编译后拷进 assets/injector/arm64-v8a/。
project(andkittyinjector LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

set(TP "${CMAKE_CURRENT_SOURCE_DIR}/third_party")
set(KME "${TP}/KittyMemoryEx/KittyMemoryEx")

file(GLOB KME_SRC "${KME}/*.cpp")
file(GLOB INJ_SRC
    "${TP}/AndKittyInjector/src/*.cpp"
    "${TP}/AndKittyInjector/src/Utils/*.cpp"
    "${TP}/AndKittyInjector/src/Injector/*.cpp")

add_executable(andkittyinjector ${INJ_SRC} ${KME_SRC})

target_include_directories(andkittyinjector PRIVATE "${KME}")

# Keystone 的静态库不随源码入库，汇编补丁功能关掉（不影响 dlopen 注入）。
target_compile_definitions(andkittyinjector PRIVATE kNO_KEYSTONE)

target_compile_options(andkittyinjector PRIVATE
    -fexceptions
    -fPIE
    $<$<CONFIG:Release>:-O2 -ffunction-sections -fdata-sections>)

target_link_options(andkittyinjector PRIVATE
    -pie
    $<$<CONFIG:Release>:-Wl,--gc-sections -Wl,--strip-all>)

target_link_libraries(andkittyinjector PRIVATE log)
