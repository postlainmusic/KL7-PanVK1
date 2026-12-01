#include "kl7_nglauncher_bridge.h"
#include <cassert>
#include <cstdint>
#include <iostream>

namespace {
uint32_t count = 10;
VkResult VKAPI_PTR fakeImages(VkDevice, VkSwapchainKHR, uint32_t* available,
                              VkImage* images) {
    if (!images) {
        *available = count;
        return VK_SUCCESS;
    }
    const uint32_t n = *available < count ? *available : count;
    for (uint32_t i = 0; i < n; ++i)
        images[i] = (VkImage)(uintptr_t)(i + 1);
    *available = n;
    return n == count ? VK_SUCCESS : VK_INCOMPLETE;
}
}

int main() {
    auto device = (VkDevice)(uintptr_t)1;
    auto chain = (VkSwapchainKHR)(uintptr_t)2;
    kl7::nglauncher::SwapchainImageSet images;
    assert(images.refresh(fakeImages, device, chain) == VK_SUCCESS);
    assert(images.size() == 10 && images.accepts(9) && !images.accepts(10));
    assert(images.image(9) == (VkImage)(uintptr_t)10);
    assert(images.image(10) == VK_NULL_HANDLE);

    count = 3;
    assert(images.refresh(fakeImages, device, chain) == VK_SUCCESS);
    assert(images.size() == 3 && !images.accepts(9));
    assert(images.refresh(nullptr, device, chain) == VK_ERROR_INITIALIZATION_FAILED);
    assert(images.size() == 0 && !images.accepts(0));
    std::cout << "PASS: ten-image dynamic storage and acquire-index bounds\n";
}
