cmake_minimum_required(VERSION 3.22)
project(ezmunim_llama C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Size-first compile for on-device inference (llama/ggml sources included).
add_compile_options(-Os)

# Cap parallel C/C++ compile jobs so containers that report the host CPU count
# (but have a lower quota) do not oversubscribe wildly. Override with -DEZ_NATIVE_JOBS=N.
set(EZ_NATIVE_JOBS "4" CACHE STRING "Maximum parallel native compile jobs")
set(CMAKE_JOB_POOLS "compile=${EZ_NATIVE_JOBS};link=1")
set(CMAKE_JOB_POOL_COMPILE compile)
set(CMAKE_JOB_POOL_LINK link)

# llama.cpp is NOT vendored in the repository: it is fetched at a pinned commit
# (GitHub source archive + SHA-256) so builds are reproducible without a submodule.
include(FetchContent)
FetchContent_Declare(
    llama_cpp
    URL https://github.com/ggml-org/llama.cpp/archive/a1798caa4710c4e0a59bdad63f2e8aae69e1b65f.zip
    URL_HASH SHA256=1d25af657c4c5ad2baf994bd6a0225bc3953c449f9b57a17b48f1b5c512149c7
)

# Minimal CPU-only build: core libraries + common chat/template helpers only.
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON ON CACHE BOOL "" FORCE)
set(LLAMA_BUILD_MTMD OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL OFF CACHE BOOL "" FORCE)
set(LLAMA_LLGUIDANCE OFF CACHE BOOL "" FORCE)
set(LLAMA_SUBPROCESS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LTO ON CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)

FetchContent_MakeAvailable(llama_cpp)

add_library(ezmunim_llama SHARED ezmunim_llama.cpp)
target_link_libraries(ezmunim_llama PRIVATE llama-common llama log)
target_link_options(ezmunim_llama PRIVATE -Wl,--exclude-libs,ALL -Wl,--gc-sections)
target_compile_options(ezmunim_llama PRIVATE -O2)
set_target_properties(ezmunim_llama PROPERTIES CXX_VISIBILITY_PRESET hidden)
