cmake_minimum_required(VERSION 3.21)
project(PostlainCore LANGUAGES C CXX)

# Owner-approved Foundation + Controllers + Platform Runtime baseline.
# No app shell, Experience, installer, or permanent build workflow.
include(CTest)
add_subdirectory(foundation)
add_subdirectory(controllers)
add_subdirectory(platform)
