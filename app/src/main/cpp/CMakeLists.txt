cmake_minimum_required(VERSION 3.22.1)
project(rafaeq_dsp CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Find or include Oboe if available or set up pure C++ DSP engine and JNI bridge
# If oboe is not locally fetched, we can use a standalone C++ implementation or download/include oboe if needed.
# For robust compilation, we provide the complete Biquad & Parametric EQ DSP engine in C++ with JNI bindings.

add_library(
        rafaeq_dsp
        SHARED
        native-lib.cpp
        dsp_engine.cpp
)

find_library(
        log-lib
        log
)

target_link_libraries(
        rafaeq_dsp
        ${log-lib}
)
