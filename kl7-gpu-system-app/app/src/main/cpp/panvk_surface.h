#pragma once
#include <android/native_window.h>
#include <vulkan/vulkan.h>
#include <string>

std::string runPanvkSurfaceProbe(PFN_vkGetInstanceProcAddr gipa,
                                VkInstance instance,
                                VkPhysicalDevice physical,
                                VkDevice device,
                                VkQueue queue,
                                uint32_t queueFamily,
                                VkSurfaceKHR surface,
                                ANativeWindow *window);
