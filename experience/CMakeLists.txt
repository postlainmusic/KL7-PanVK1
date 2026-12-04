add_library(postlain_experience STATIC src/experience.cpp)
add_library(postlain::experience ALIAS postlain_experience)
target_compile_features(postlain_experience PUBLIC cxx_std_20)
target_include_directories(postlain_experience PUBLIC "${PROJECT_SOURCE_DIR}")
target_link_libraries(postlain_experience PUBLIC postlain::platform)
if(MSVC)
  target_compile_options(postlain_experience PRIVATE /W4 /permissive-)
else()
  target_compile_options(postlain_experience PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
if(BUILD_TESTING)
  add_executable(postlain_experience_kernel_test tests/experience_kernel_test.c)
  target_link_libraries(postlain_experience_kernel_test PRIVATE postlain::experience)
  add_test(NAME postlain_experience_kernel_test COMMAND postlain_experience_kernel_test)
  add_executable(postlain_experience_kernel_soak_test tests/experience_kernel_soak_test.cpp)
  target_link_libraries(postlain_experience_kernel_soak_test PRIVATE postlain::experience)
  add_test(NAME postlain_experience_kernel_soak_test COMMAND postlain_experience_kernel_soak_test)
  add_executable(postlain_experience_kernel_edges_test tests/experience_kernel_edges_test.c)
  target_link_libraries(postlain_experience_kernel_edges_test PRIVATE postlain::experience)
  set_target_properties(postlain_experience_kernel_edges_test PROPERTIES C_STANDARD 99 C_STANDARD_REQUIRED YES C_EXTENSIONS NO)
  add_test(NAME postlain_experience_kernel_edges_test COMMAND postlain_experience_kernel_edges_test)
  add_executable(postlain_experience_abi_test tests/experience_abi_test.c)
  target_link_libraries(postlain_experience_abi_test PRIVATE postlain::experience)
  add_test(NAME postlain_experience_abi_test COMMAND postlain_experience_abi_test)
  add_executable(postlain_experience_stress_test tests/experience_stress_test.cpp)
  target_link_libraries(postlain_experience_stress_test PRIVATE postlain::experience)
  add_test(NAME postlain_experience_stress_test COMMAND postlain_experience_stress_test)
endif()

# The adaptive bridge is independent of Core/EE's ABI and only links upward:
# product -> bridge -> Experience -> Platform -> Controllers -> Foundation.
add_library(postlain_technology_bridge STATIC bridge/src/technology_bridge.cpp)
add_library(postlain::technology_bridge ALIAS postlain_technology_bridge)
target_compile_features(postlain_technology_bridge PUBLIC cxx_std_20)
target_include_directories(postlain_technology_bridge PUBLIC "${PROJECT_SOURCE_DIR}")
target_link_libraries(postlain_technology_bridge PUBLIC postlain::experience)
if(ANDROID)
  target_sources(postlain_technology_bridge PRIVATE
    bridge/src/android_gpu.cpp
    bridge/src/android_audio.cpp
    bridge/src/android_input.cpp)
  target_link_libraries(postlain_technology_bridge PRIVATE vulkan android aaudio)
  # Vulkan 1.0 scene SPIR-V is compiled reproducibly on the BUILD host, not
  # at app launch. Missing tool is a build error rather than silent CPU fallback.
  find_program(POSTLAIN_GLSLANG_VALIDATOR NAMES glslangValidator REQUIRED)
  find_program(POSTLAIN_SPIRV_VAL NAMES spirv-val REQUIRED)
  find_package(Python3 REQUIRED COMPONENTS Interpreter)
  set(POSTLAIN_SCENE_GENERATED "${CMAKE_CURRENT_BINARY_DIR}/postlain_scene_spirv.h")
  set(POSTLAIN_SCENE_VERT_SPV "${CMAKE_CURRENT_BINARY_DIR}/postlain_scene.vert.spv")
  set(POSTLAIN_SCENE_FRAG_SPV "${CMAKE_CURRENT_BINARY_DIR}/postlain_scene.frag.spv")
  add_custom_command(
    OUTPUT "${POSTLAIN_SCENE_GENERATED}"
    COMMAND "${POSTLAIN_GLSLANG_VALIDATOR}" -V --target-env vulkan1.0 -S vert
      -o "${POSTLAIN_SCENE_VERT_SPV}" "${PROJECT_SOURCE_DIR}/experience/bridge/shaders/scene.vert"
    COMMAND "${POSTLAIN_GLSLANG_VALIDATOR}" -V --target-env vulkan1.0 -S frag
      -o "${POSTLAIN_SCENE_FRAG_SPV}" "${PROJECT_SOURCE_DIR}/experience/bridge/shaders/scene.frag"
    COMMAND "${POSTLAIN_SPIRV_VAL}" --target-env vulkan1.0 "${POSTLAIN_SCENE_VERT_SPV}"
    COMMAND "${POSTLAIN_SPIRV_VAL}" --target-env vulkan1.0 "${POSTLAIN_SCENE_FRAG_SPV}"
    COMMAND "${Python3_EXECUTABLE}"
      "${PROJECT_SOURCE_DIR}/experience/bridge/tools/embed_scene_shaders.py"
      "${POSTLAIN_SCENE_VERT_SPV}" "${POSTLAIN_SCENE_FRAG_SPV}"
      "${POSTLAIN_SCENE_GENERATED}"
    DEPENDS "${PROJECT_SOURCE_DIR}/experience/bridge/shaders/scene.vert"
      "${PROJECT_SOURCE_DIR}/experience/bridge/shaders/scene.frag"
      "${PROJECT_SOURCE_DIR}/experience/bridge/tools/embed_scene_shaders.py"
    VERBATIM)
  add_custom_target(postlain_scene_shaders DEPENDS "${POSTLAIN_SCENE_GENERATED}")
  add_dependencies(postlain_technology_bridge postlain_scene_shaders)
  target_include_directories(postlain_technology_bridge PRIVATE "${CMAKE_CURRENT_BINARY_DIR}")
  # Cross-link all native NDK objects; no device execution claimed.
  add_executable(postlain_technology_bridge_android_link_test
    bridge/tests/technology_bridge_android_link_test.cpp)
  target_link_libraries(postlain_technology_bridge_android_link_test PRIVATE postlain::technology_bridge)
endif()
if(MSVC)
  target_compile_options(postlain_technology_bridge PRIVATE /W4 /permissive-)
else()
  target_compile_options(postlain_technology_bridge PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
if(BUILD_TESTING AND NOT ANDROID)
  add_executable(postlain_technology_bridge_contract_test
    bridge/tests/technology_bridge_contract_test.c)
  set_target_properties(postlain_technology_bridge_contract_test PROPERTIES
    C_STANDARD 99 C_STANDARD_REQUIRED YES C_EXTENSIONS NO)
  target_link_libraries(postlain_technology_bridge_contract_test PRIVATE postlain::technology_bridge)
  add_test(NAME postlain_technology_bridge_contract_test
    COMMAND postlain_technology_bridge_contract_test)
  add_executable(postlain_technology_bridge_thread_test
    bridge/tests/technology_bridge_thread_test.cpp)
  target_link_libraries(postlain_technology_bridge_thread_test PRIVATE postlain::technology_bridge)
  add_test(NAME postlain_technology_bridge_thread_test
    COMMAND postlain_technology_bridge_thread_test)
endif()

# EE stages 04-12: independently compiled native composition runtime.
# C++ SDK remains header-only, dependent only on the public C ABI.
add_library(postlain_composition_runtime STATIC
  composition/src/runtime.cpp
  composition/src/scene.cpp
  composition/src/renderer.cpp
  composition/src/gpu_scene.cpp
  composition/src/interaction.cpp
  composition/src/motion.cpp
  composition/src/visual.cpp
  composition/src/sonic.cpp
  composition/src/adaptive.cpp
  composition/src/sdk.cpp
  composition/src/qualification.cpp)
add_library(postlain::composition ALIAS postlain_composition_runtime)
target_compile_features(postlain_composition_runtime PUBLIC cxx_std_20)
target_include_directories(postlain_composition_runtime PUBLIC "${PROJECT_SOURCE_DIR}")
target_link_libraries(postlain_composition_runtime PUBLIC postlain::technology_bridge)
if(MSVC)
  target_compile_options(postlain_composition_runtime PRIVATE /W4 /permissive-)
else()
  target_compile_options(postlain_composition_runtime PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()

if(BUILD_TESTING AND NOT ANDROID)
  add_executable(postlain_composition_peak_contract_test
    composition/tests/composition_peak_contract_test.c)
  set_target_properties(postlain_composition_peak_contract_test PROPERTIES
    C_STANDARD 99 C_STANDARD_REQUIRED YES C_EXTENSIONS NO)
  target_link_libraries(postlain_composition_peak_contract_test PRIVATE postlain::composition)
  add_test(NAME postlain_composition_peak_contract_test COMMAND postlain_composition_peak_contract_test)
endif()
