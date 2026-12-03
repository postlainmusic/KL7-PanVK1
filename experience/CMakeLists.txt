add_library(postlain_experience STATIC
    src/abi.cpp
    rendering/src/frame.cpp
    motion/src/motion.cpp
    interaction/src/focus.cpp)
add_library(postlain::experience ALIAS postlain_experience)
target_compile_features(postlain_experience PUBLIC cxx_std_20)
target_include_directories(postlain_experience PUBLIC "$<BUILD_INTERFACE:${PROJECT_SOURCE_DIR}>")
if(MSVC)
    target_compile_options(postlain_experience PRIVATE /W4 /permissive-)
else()
    target_compile_options(postlain_experience PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
if(BUILD_TESTING)
    add_executable(postlain_experience_test tests/experience_test.c)
    target_link_libraries(postlain_experience_test PRIVATE postlain::experience)
    add_test(NAME postlain_experience_test COMMAND postlain_experience_test)
endif()
