#include "kl7_swapchain_compat.h"
#include <cassert>
#include <cstdint>
#include <cstdio>

namespace {
uint32_t count = 10;
uint32_t calls = 0;
bool grow = false;
bool error = false;

VkResult VKAPI_PTR mockImages(VkDevice, VkSwapchainKHR, uint32_t* count_out,
                             VkImage* out) {
    if (error) return VK_ERROR_DEVICE_LOST;
    if (!out) {
        *count_out = count;
        return VK_SUCCESS;
    }
    ++calls;
    if (grow && calls == 1) count = 10;
    const uint32_t capacity = *count_out;
    const uint32_t n = capacity < count ? capacity : count;
    for (uint32_t i = 0; i < n; ++i)
        out[i] = (VkImage)(uintptr_t)(i + 1);
    *count_out = n;
    return n < count ? VK_INCOMPLETE : VK_SUCCESS;
}
}

int main() {
    VkDevice device = (VkDevice)(uintptr_t)1;
    VkSwapchainKHR chain = (VkSwapchainKHR)(uintptr_t)1;
    std::vector<VkImage> images;
    uint32_t attempts = 0;
    assert(kl7::getSwapchainImages(mockImages, device, chain, images, &attempts) == VK_SUCCESS);
    assert(images.size() == 10 && attempts == 1);
    for (uint32_t i = 0; i < 10; ++i)
        assert(images[i] == (VkImage)(uintptr_t)(i + 1));

    count = 3; calls = 0; grow = true;
    assert(kl7::getSwapchainImages(mockImages, device, chain, images, &attempts) == VK_SUCCESS);
    assert(images.size() == 10 && attempts > 1);

    grow = false; count = 5; calls = 0;
    assert(kl7::getSwapchainImages(mockImages, device, chain, images) == VK_SUCCESS);
    assert(images.size() == 5);

    error = true;
    assert(kl7::getSwapchainImages(mockImages, device, chain, images) == VK_ERROR_DEVICE_LOST);
    assert(images.empty());
    error = false;
    assert(kl7::getSwapchainImages(nullptr, device, chain, images) == VK_ERROR_INITIALIZATION_FAILED);
    count = 0;
    assert(kl7::getSwapchainImages(mockImages, device, chain, images) == VK_ERROR_INITIALIZATION_FAILED);
    std::puts("PASS: 10 images, growth retry, capacity-safe copy, device loss and invalid count");
}
