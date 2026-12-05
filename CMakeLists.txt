cmake_minimum_required(VERSION 3.21)
project(PostlainCore LANGUAGES C CXX)

# Three Core layers plus independently compiled Experience contract layer.
# No app shell, installer or permanent build workflow.
include(CTest)
add_subdirectory(foundation)
add_subdirectory(controllers)
add_subdirectory(platform)
add_subdirectory(experience)

# Owner-approved Framework groups: source first, qualifications deferred.
add_subdirectory(framework)

add_subdirectory(tools/windows_diagnostic)

# Owner-authorized Native Product Layer.
add_subdirectory(product)
