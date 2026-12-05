cmake_minimum_required(VERSION 3.21)
project(KL7Probe LANGUAGES C CXX)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
add_subdirectory(../../.. core)
add_library(kl7probe SHARED probe.cpp)
target_link_libraries(kl7probe PRIVATE postlain::platform)
target_compile_features(kl7probe PRIVATE cxx_std_20)
# Owner-approved real-device EE diagnostic, separate from original Platform fixture.
add_library(eediagnostic SHARED ee_diagnostic.cpp)
target_compile_features(eediagnostic PRIVATE cxx_std_20)
target_include_directories(eediagnostic PRIVATE "${CMAKE_SOURCE_DIR}/../../..")
target_link_libraries(eediagnostic PRIVATE
  postlain::composition postlain::platform android log vulkan aaudio)
target_compile_options(eediagnostic PRIVATE -Wall -Wextra -Wpedantic -Werror)

# Real on-device Framework C ABI smoke, explicitly not release acceptance.
add_library(frameworkdiagnostic SHARED framework_diagnostic.cpp framework_diagnostic_extended.cpp framework_diagnostic_policy.cpp)
target_compile_features(frameworkdiagnostic PRIVATE cxx_std_20)
target_include_directories(frameworkdiagnostic PRIVATE "${CMAKE_SOURCE_DIR}/../../..")
execute_process(COMMAND git rev-parse HEAD WORKING_DIRECTORY "${CMAKE_SOURCE_DIR}/../../.." OUTPUT_VARIABLE POSTLAIN_DIAGNOSTIC_SHA OUTPUT_STRIP_TRAILING_WHITESPACE ERROR_QUIET)
if(NOT POSTLAIN_DIAGNOSTIC_SHA MATCHES "^[0-9a-fA-F]+$")
  set(POSTLAIN_DIAGNOSTIC_SHA "unknown")
endif()
target_compile_definitions(frameworkdiagnostic PRIVATE POSTLAIN_GIT_SHA="${POSTLAIN_DIAGNOSTIC_SHA}")
target_link_libraries(frameworkdiagnostic PRIVATE
  postlain::information postlain::resource postlain::navigation
  postlain::localization postlain::developer postlain::ecosystem
  postlain::ecosystem_trust postlain::ecosystem_governance
  postlain::ecosystem_identity android log
  postlain::application postlain::module postlain::data postlain::activity
  postlain::ui postlain::interaction postlain::design postlain::sensory
  postlain::accessibility postlain::settings postlain::adaptive
  postlain::integration postlain::reliability
  postlain::ecosystem_local postlain::ecosystem_distribution
  postlain::ecosystem_social postlain::ecosystem_orchestration)
target_compile_options(frameworkdiagnostic PRIVATE -Wall -Wextra -Wpedantic -Werror)
