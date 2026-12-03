cmake_minimum_required(VERSION 3.21)
project(PostlainCore LANGUAGES C CXX)

# Owner-approved core-only baseline. No product, Experience, platform or service.
include(CTest)
add_subdirectory(foundation)
add_subdirectory(controllers)
