#pragma once

#include "kl7_swapchain_compat.h"
#include <cstddef>
#include <cstdint>
#include <utility>
#include <vector>

namespace kl7::nglauncher {

// Opt-in source integration for a renderer that owns its per-image resources.
// An imported driver ZIP cannot hook the existing NGLauncher engine.
class SwapchainImageSet {
public:
    VkResult refresh(PFN_vkGetSwapchainImagesKHR get_images,
                     VkDevice device, VkSwapchainKHR swapchain) {
        std::vector<VkImage> latest;
        VkResult result = kl7::getSwapchainImages(get_images, device,
                                                  swapchain, latest);
        if (result != VK_SUCCESS) {
            clear();
            return result;
        }
        images_ = std::move(latest);
        swapchain_ = swapchain;
        return VK_SUCCESS;
    }

    void clear() {
        images_.clear();
        swapchain_ = VK_NULL_HANDLE;
    }

    std::size_t size() const { return images_.size(); }
    bool accepts(uint32_t index) const {
        return swapchain_ != VK_NULL_HANDLE && index < images_.size();
    }
    VkImage image(uint32_t index) const {
        return accepts(index) ? images_[index] : VK_NULL_HANDLE;
    }
    const std::vector<VkImage>& images() const { return images_; }

private:
    VkSwapchainKHR swapchain_ = VK_NULL_HANDLE;
    std::vector<VkImage> images_;
};

} // namespace kl7::nglauncher
