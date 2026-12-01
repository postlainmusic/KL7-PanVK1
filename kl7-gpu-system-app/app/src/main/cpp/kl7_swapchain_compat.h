#pragma once

#include <cstdint>
#include <vector>
#include <vulkan/vulkan.h>

namespace kl7 {

// App-side enumeration helper. The caller must opt in to using this code.
// Packaging it beside an ICD does not override Android's Vulkan loader.
// Never hides VK_INCOMPLETE, truncates handles or remaps presentation indices.
inline VkResult getSwapchainImages(PFN_vkGetSwapchainImagesKHR get_images,
                                   VkDevice device,
                                   VkSwapchainKHR swapchain,
                                   std::vector<VkImage>& images,
                                   uint32_t* attempts = nullptr) {
    images.clear();
    if (attempts) *attempts = 0;
    if (!get_images || device == VK_NULL_HANDLE || swapchain == VK_NULL_HANDLE)
        return VK_ERROR_INITIALIZATION_FAILED;

    constexpr uint32_t kMaxImages = 4096;
    constexpr uint32_t kMaxAttempts = 8;
    uint32_t capacity = 0;
    for (uint32_t attempt = 0; attempt < kMaxAttempts; ++attempt) {
        uint32_t reported = 0;
        VkResult status = get_images(device, swapchain, &reported, nullptr);
        if (status != VK_SUCCESS) return status;
        if (reported == 0 || reported > kMaxImages)
            return VK_ERROR_INITIALIZATION_FAILED;

        if (capacity < reported) capacity = reported;
        std::vector<VkImage> candidate(capacity, VK_NULL_HANDLE);
        uint32_t received = capacity;
        if (attempts) ++*attempts;
        status = get_images(device, swapchain, &received, candidate.data());
        if (status == VK_SUCCESS) {
            if (received == 0 || received > capacity)
                return VK_ERROR_INITIALIZATION_FAILED;
            candidate.resize(received);
            images.swap(candidate);
            return VK_SUCCESS;
        }
        if (status != VK_INCOMPLETE) return status;
        // Vulkan reports images WRITTEN on an incomplete data query.
        // Query the actual total again. Growing capacity prevents tight loops
        // if the native-window buffer count changes between the two calls.
        if (capacity == kMaxImages) return VK_INCOMPLETE;
        uint32_t increased = capacity + capacity / 2 + 1;
        capacity = increased < capacity || increased > kMaxImages
                       ? kMaxImages : increased;
    }
    return VK_INCOMPLETE;
}

} // namespace kl7
