#pragma once
#include <vulkan/vulkan.h>
#include <string>
std::string runPanvkComputeProbe(PFN_vkGetInstanceProcAddr gipa, VkInstance instance,
                                 VkPhysicalDevice physical, VkDevice device, VkQueue queue,
                                 uint32_t family, const std::string &shaderPath);
