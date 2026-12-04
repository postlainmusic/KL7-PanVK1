add_library(postlain_platform_runtime STATIC
  src/platform_runtime.cpp
  adapters/host/postlain_host_adapter.cpp
  adapters/host/postlain_process_isolation.cpp
  adapters/host/postlain_host_resources.cpp
  adapters/android/postlain_android_adapter.cpp
  adapters/android/postlain_android_intelligence.cpp
  adapters/android/postlain_android_energy.cpp
  active/postlain_active_intelligence.cpp
  active/postlain_deep_intelligence.cpp
  active/postlain_io_probe.cpp
  active/postlain_gpu_probe.cpp
  active/postlain_gpu_compute.cpp
  active/postlain_gpu_render.cpp
  ultimate/postlain_ultimate_runtime.cpp
  ultimate/postlain_unified_coordinator.cpp)
add_library(postlain::platform ALIAS postlain_platform_runtime)
target_compile_features(postlain_platform_runtime PUBLIC cxx_std_20)
target_include_directories(postlain_platform_runtime PUBLIC "$<BUILD_INTERFACE:${PROJECT_SOURCE_DIR}>")
target_link_libraries(postlain_platform_runtime PUBLIC postlain::controller)
if(ANDROID)
  target_link_libraries(postlain_platform_runtime PRIVATE vulkan)
endif()
if(MSVC)
  target_compile_options(postlain_platform_runtime PRIVATE /W4 /permissive-)
else()
  target_compile_options(postlain_platform_runtime PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()

if(BUILD_TESTING)
  add_executable(postlain_platform_host_resources_test tests/platform_host_resources_test.c)
  target_link_libraries(postlain_platform_host_resources_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_host_resources_test COMMAND postlain_platform_host_resources_test)

  add_executable(postlain_platform_process_isolation_test tests/platform_process_isolation_test.cpp)
  target_link_libraries(postlain_platform_process_isolation_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_process_isolation_test COMMAND postlain_platform_process_isolation_test)

  add_executable(postlain_platform_host_adapter_test tests/platform_host_adapter_test.c)
  target_link_libraries(postlain_platform_host_adapter_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_host_adapter_test COMMAND postlain_platform_host_adapter_test)

  add_executable(postlain_platform_sdk_integration_test tests/platform_sdk_integration_test.cpp)
  target_link_libraries(postlain_platform_sdk_integration_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_sdk_integration_test COMMAND postlain_platform_sdk_integration_test)

  add_executable(postlain_platform_test tests/platform_test.c)
  target_link_libraries(postlain_platform_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_test COMMAND postlain_platform_test)

  add_executable(postlain_platform_fault_test tests/platform_fault_test.cpp)
  target_link_libraries(postlain_platform_fault_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_fault_test COMMAND postlain_platform_fault_test)

  add_executable(postlain_platform_android_energy_test tests/platform_android_energy_test.c)
  target_link_libraries(postlain_platform_android_energy_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_android_energy_test COMMAND postlain_platform_android_energy_test)

  add_executable(postlain_platform_intelligence_test tests/platform_intelligence_test.c)
  target_link_libraries(postlain_platform_intelligence_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_intelligence_test COMMAND postlain_platform_intelligence_test)

  add_executable(postlain_platform_active_test tests/platform_active_test.c)
  target_link_libraries(postlain_platform_active_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_active_test COMMAND postlain_platform_active_test)

  add_executable(postlain_platform_render_spirv_test tests/platform_render_spirv_test.cpp)
  target_link_libraries(postlain_platform_render_spirv_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_render_spirv_test COMMAND postlain_platform_render_spirv_test)

  add_executable(postlain_platform_compute_spirv_test tests/platform_compute_spirv_test.cpp)
  target_link_libraries(postlain_platform_compute_spirv_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_compute_spirv_test COMMAND postlain_platform_compute_spirv_test)

  add_executable(postlain_platform_ultimate_test tests/platform_ultimate_test.cpp)
  target_link_libraries(postlain_platform_ultimate_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_ultimate_test COMMAND postlain_platform_ultimate_test)

  add_executable(postlain_platform_ultimate_fault_soak_test tests/platform_ultimate_fault_soak_test.cpp)
  target_link_libraries(postlain_platform_ultimate_fault_soak_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_ultimate_fault_soak_test COMMAND postlain_platform_ultimate_fault_soak_test)

  add_executable(postlain_platform_ultimate_soak_test tests/platform_ultimate_soak_test.cpp)
  target_link_libraries(postlain_platform_ultimate_soak_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_ultimate_soak_test COMMAND postlain_platform_ultimate_soak_test)

  add_executable(postlain_platform_ultimate_buffered_test tests/platform_ultimate_buffered_test.cpp)
  target_link_libraries(postlain_platform_ultimate_buffered_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_ultimate_buffered_test COMMAND postlain_platform_ultimate_buffered_test)

  add_executable(postlain_platform_unified_coordinator_test tests/platform_unified_coordinator_test.cpp)
  target_link_libraries(postlain_platform_unified_coordinator_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_unified_coordinator_test COMMAND postlain_platform_unified_coordinator_test)

  add_executable(postlain_platform_unified_coordinator_c_test tests/platform_unified_coordinator_c_test.c)
  target_link_libraries(postlain_platform_unified_coordinator_c_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_unified_coordinator_c_test COMMAND postlain_platform_unified_coordinator_c_test)

  add_executable(postlain_platform_ultimate_c_test tests/platform_ultimate_c_test.c)
  target_link_libraries(postlain_platform_ultimate_c_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_ultimate_c_test COMMAND postlain_platform_ultimate_c_test)

  add_executable(postlain_platform_soak_test tests/platform_soak_test.cpp)
  target_link_libraries(postlain_platform_soak_test PRIVATE postlain::platform)
  add_test(NAME postlain_platform_soak_test COMMAND postlain_platform_soak_test)
endif()
