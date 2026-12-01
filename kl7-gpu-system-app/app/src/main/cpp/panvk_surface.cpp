#include "panvk_surface.h"
#include "kl7_swapchain_compat.h"

#include <algorithm>
#include <chrono>
#include <cstdint>
#include <sstream>
#include <vector>

std::string
runPanvkSurfaceProbe(PFN_vkGetInstanceProcAddr gipa,
                     VkInstance instance,
                     VkPhysicalDevice physical,
                     VkDevice device,
                     VkQueue queue,
                     uint32_t queueFamily,
                     VkSurfaceKHR surface,
                     ANativeWindow *window)
{
    std::ostringstream out;
    out << "\nANDROID VULKAN WSI / SWAPCHAIN\n";

    if (!gipa || !instance || !physical || !device || !queue || !surface) {
        out << "Prerequisite handles missing\n";
        return out.str();
    }

    auto getSurfaceSupport = reinterpret_cast<PFN_vkGetPhysicalDeviceSurfaceSupportKHR>(
        gipa(instance, "vkGetPhysicalDeviceSurfaceSupportKHR"));
    auto getCapabilities = reinterpret_cast<PFN_vkGetPhysicalDeviceSurfaceCapabilitiesKHR>(
        gipa(instance, "vkGetPhysicalDeviceSurfaceCapabilitiesKHR"));
    auto getFormats = reinterpret_cast<PFN_vkGetPhysicalDeviceSurfaceFormatsKHR>(
        gipa(instance, "vkGetPhysicalDeviceSurfaceFormatsKHR"));
    auto getPresentModes = reinterpret_cast<PFN_vkGetPhysicalDeviceSurfacePresentModesKHR>(
        gipa(instance, "vkGetPhysicalDeviceSurfacePresentModesKHR"));
    auto gdpa = reinterpret_cast<PFN_vkGetDeviceProcAddr>(
        gipa(instance, "vkGetDeviceProcAddr"));

    if (!getSurfaceSupport || !getCapabilities || !getFormats || !getPresentModes || !gdpa) {
        out << "Surface query entrypoints unavailable\n";
        return out.str();
    }

    auto createSwapchain = reinterpret_cast<PFN_vkCreateSwapchainKHR>(gdpa(device, "vkCreateSwapchainKHR"));
    auto destroySwapchain = reinterpret_cast<PFN_vkDestroySwapchainKHR>(gdpa(device, "vkDestroySwapchainKHR"));
    auto getSwapchainImages = reinterpret_cast<PFN_vkGetSwapchainImagesKHR>(gdpa(device, "vkGetSwapchainImagesKHR"));
    auto acquireNextImage = reinterpret_cast<PFN_vkAcquireNextImageKHR>(gdpa(device, "vkAcquireNextImageKHR"));
    auto queuePresent = reinterpret_cast<PFN_vkQueuePresentKHR>(gdpa(device, "vkQueuePresentKHR"));
    auto queueWaitIdle = reinterpret_cast<PFN_vkQueueWaitIdle>(gdpa(device, "vkQueueWaitIdle"));
    auto deviceWaitIdle = reinterpret_cast<PFN_vkDeviceWaitIdle>(gdpa(device, "vkDeviceWaitIdle"));
    auto createImageView = reinterpret_cast<PFN_vkCreateImageView>(gdpa(device, "vkCreateImageView"));
    auto destroyImageView = reinterpret_cast<PFN_vkDestroyImageView>(gdpa(device, "vkDestroyImageView"));
    auto createRenderPass = reinterpret_cast<PFN_vkCreateRenderPass>(gdpa(device, "vkCreateRenderPass"));
    auto destroyRenderPass = reinterpret_cast<PFN_vkDestroyRenderPass>(gdpa(device, "vkDestroyRenderPass"));
    auto createFramebuffer = reinterpret_cast<PFN_vkCreateFramebuffer>(gdpa(device, "vkCreateFramebuffer"));
    auto destroyFramebuffer = reinterpret_cast<PFN_vkDestroyFramebuffer>(gdpa(device, "vkDestroyFramebuffer"));
    auto createCommandPool = reinterpret_cast<PFN_vkCreateCommandPool>(gdpa(device, "vkCreateCommandPool"));
    auto destroyCommandPool = reinterpret_cast<PFN_vkDestroyCommandPool>(gdpa(device, "vkDestroyCommandPool"));
    auto resetCommandPool = reinterpret_cast<PFN_vkResetCommandPool>(gdpa(device, "vkResetCommandPool"));
    auto allocateCommandBuffers = reinterpret_cast<PFN_vkAllocateCommandBuffers>(gdpa(device, "vkAllocateCommandBuffers"));
    auto beginCommandBuffer = reinterpret_cast<PFN_vkBeginCommandBuffer>(gdpa(device, "vkBeginCommandBuffer"));
    auto endCommandBuffer = reinterpret_cast<PFN_vkEndCommandBuffer>(gdpa(device, "vkEndCommandBuffer"));
    auto cmdBeginRenderPass = reinterpret_cast<PFN_vkCmdBeginRenderPass>(gdpa(device, "vkCmdBeginRenderPass"));
    auto cmdEndRenderPass = reinterpret_cast<PFN_vkCmdEndRenderPass>(gdpa(device, "vkCmdEndRenderPass"));
    auto createSemaphore = reinterpret_cast<PFN_vkCreateSemaphore>(gdpa(device, "vkCreateSemaphore"));
    auto destroySemaphore = reinterpret_cast<PFN_vkDestroySemaphore>(gdpa(device, "vkDestroySemaphore"));
    auto queueSubmit = reinterpret_cast<PFN_vkQueueSubmit>(gdpa(device, "vkQueueSubmit"));

    if (!createSwapchain || !destroySwapchain || !getSwapchainImages ||
        !acquireNextImage || !queuePresent || !queueWaitIdle || !deviceWaitIdle ||
        !createImageView || !destroyImageView || !createRenderPass ||
        !destroyRenderPass || !createFramebuffer || !destroyFramebuffer ||
        !createCommandPool || !destroyCommandPool || !resetCommandPool ||
        !allocateCommandBuffers || !beginCommandBuffer || !endCommandBuffer ||
        !cmdBeginRenderPass || !cmdEndRenderPass || !createSemaphore ||
        !destroySemaphore || !queueSubmit) {
        out << "Swapchain/device entrypoints unavailable\n";
        return out.str();
    }

    VkBool32 presentSupport = VK_FALSE;
    VkResult result = getSurfaceSupport(physical, queueFamily, surface, &presentSupport);
    out << "Present queue support: " << (result == VK_SUCCESS && presentSupport ? "YES" : "NO")
        << " (VkResult " << result << ")\n";
    if (result != VK_SUCCESS || !presentSupport)
        return out.str();

    VkSurfaceCapabilitiesKHR caps{};
    result = getCapabilities(physical, surface, &caps);
    if (result != VK_SUCCESS) {
        out << "Surface capabilities: " << result << "\n";
        return out.str();
    }
    if (!(caps.supportedUsageFlags & VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT)) {
        out << "Surface does not support color-attachment swapchain images\n";
        return out.str();
    }
    if (!(caps.supportedTransforms & VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR)) {
        out << "Surface does not support identity transform\n";
        return out.str();
    }

    uint32_t formatCount = 0;
    result = getFormats(physical, surface, &formatCount, nullptr);
    if (result != VK_SUCCESS || formatCount == 0) {
        out << "Surface formats query failed: " << result << "\n";
        return out.str();
    }
    std::vector<VkSurfaceFormatKHR> formats(formatCount);
    result = getFormats(physical, surface, &formatCount, formats.data());
    if (result != VK_SUCCESS) {
        out << "Surface formats data failed: " << result << "\n";
        return out.str();
    }
    VkSurfaceFormatKHR format{};
    bool formatFound = false;
    for (const auto &candidate : formats) {
        if (candidate.format == VK_FORMAT_R8G8B8A8_UNORM &&
            candidate.colorSpace == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) {
            format = candidate;
            formatFound = true;
            break;
        }
    }
    if (!formatFound) {
        out << "Required RGBA8 UNORM surface format unavailable\n";
        return out.str();
    }

    uint32_t modeCount = 0;
    result = getPresentModes(physical, surface, &modeCount, nullptr);
    if (result != VK_SUCCESS || modeCount == 0) {
        out << "Present modes query failed: " << result << "\n";
        return out.str();
    }
    std::vector<VkPresentModeKHR> modes(modeCount);
    result = getPresentModes(physical, surface, &modeCount, modes.data());
    if (result != VK_SUCCESS ||
        std::find(modes.begin(), modes.end(), VK_PRESENT_MODE_FIFO_KHR) == modes.end()) {
        out << "FIFO present mode unavailable: " << result << "\n";
        return out.str();
    }

    VkExtent2D extent = caps.currentExtent;
    if (extent.width == UINT32_MAX || extent.height == UINT32_MAX) {
        const uint32_t width = window ? static_cast<uint32_t>(std::max(1, ANativeWindow_getWidth(window))) : 64;
        const uint32_t height = window ? static_cast<uint32_t>(std::max(1, ANativeWindow_getHeight(window))) : 64;
        extent.width = std::clamp(width, caps.minImageExtent.width, caps.maxImageExtent.width);
        extent.height = std::clamp(height, caps.minImageExtent.height, caps.maxImageExtent.height);
    }
    if (extent.width == 0 || extent.height == 0) {
        out << "Surface extent is zero\n";
        return out.str();
    }

    uint32_t imageCount = std::max(caps.minImageCount, 2u);
    if (caps.maxImageCount && imageCount > caps.maxImageCount)
        imageCount = caps.maxImageCount;
    if (imageCount < caps.minImageCount) {
        out << "Surface image-count range invalid\n";
        return out.str();
    }

    VkCompositeAlphaFlagBitsKHR compositeAlpha = VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
    if (!(caps.supportedCompositeAlpha & compositeAlpha)) {
        compositeAlpha = VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR;
        if (!(caps.supportedCompositeAlpha & compositeAlpha)) {
            out << "No supported composite-alpha mode\n";
            return out.str();
        }
    }

    VkSwapchainCreateInfoKHR swapInfo{VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR};
    swapInfo.surface = surface;
    swapInfo.minImageCount = imageCount;
    swapInfo.imageFormat = format.format;
    swapInfo.imageColorSpace = format.colorSpace;
    swapInfo.imageExtent = extent;
    swapInfo.imageArrayLayers = 1;
    swapInfo.imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    swapInfo.imageSharingMode = VK_SHARING_MODE_EXCLUSIVE;
    swapInfo.preTransform = VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR;
    swapInfo.compositeAlpha = compositeAlpha;
    swapInfo.presentMode = VK_PRESENT_MODE_FIFO_KHR;
    swapInfo.clipped = VK_TRUE;

    VkSwapchainKHR swapchain = VK_NULL_HANDLE;
    VkRenderPass renderPass = VK_NULL_HANDLE;
    VkCommandPool commandPool = VK_NULL_HANDLE;
    VkSemaphore acquireSemaphore = VK_NULL_HANDLE;
    VkSemaphore renderSemaphore = VK_NULL_HANDLE;
    std::vector<VkImageView> views;
    std::vector<VkFramebuffer> framebuffers;

    auto cleanup = [&]() {
        if (deviceWaitIdle) deviceWaitIdle(device);
        for (VkFramebuffer fb : framebuffers)
            if (fb) destroyFramebuffer(device, fb, nullptr);
        for (VkImageView view : views)
            if (view) destroyImageView(device, view, nullptr);
        if (renderPass) destroyRenderPass(device, renderPass, nullptr);
        if (commandPool) destroyCommandPool(device, commandPool, nullptr);
        if (acquireSemaphore) destroySemaphore(device, acquireSemaphore, nullptr);
        if (renderSemaphore) destroySemaphore(device, renderSemaphore, nullptr);
        if (swapchain) destroySwapchain(device, swapchain, nullptr);
    };
    auto fail = [&](const char *stage, VkResult error) {
        out << stage << ": VkResult " << error << "\n";
        cleanup();
        return out.str();
    };

    result = createSwapchain(device, &swapInfo, nullptr, &swapchain);
    if (result != VK_SUCCESS)
        return fail("vkCreateSwapchainKHR", result);

    std::vector<VkImage> images;
    uint32_t enumerationAttempts = 0;
    result = kl7::getSwapchainImages(getSwapchainImages, device, swapchain,
                                     images, &enumerationAttempts);
    if (result != VK_SUCCESS)
        return fail("vkGetSwapchainImagesKHR(enumerate)", result);
    const uint32_t swapImageCount = static_cast<uint32_t>(images.size());
    out << "Swapchain image enumeration: " << swapImageCount
        << " images, " << enumerationAttempts << " attempt(s)\\n";

    views.resize(swapImageCount, VK_NULL_HANDLE);
    framebuffers.resize(swapImageCount, VK_NULL_HANDLE);
    for (uint32_t i = 0; i < swapImageCount; i++) {
        VkImageViewCreateInfo viewInfo{VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
        viewInfo.image = images[i];
        viewInfo.viewType = VK_IMAGE_VIEW_TYPE_2D;
        viewInfo.format = format.format;
        viewInfo.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        viewInfo.subresourceRange.levelCount = 1;
        viewInfo.subresourceRange.layerCount = 1;
        result = createImageView(device, &viewInfo, nullptr, &views[i]);
        if (result != VK_SUCCESS)
            return fail("vkCreateImageView", result);
    }

    VkAttachmentDescription attachment{};
    attachment.format = format.format;
    attachment.samples = VK_SAMPLE_COUNT_1_BIT;
    attachment.loadOp = VK_ATTACHMENT_LOAD_OP_CLEAR;
    attachment.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
    attachment.stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
    attachment.stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
    attachment.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    attachment.finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
    VkAttachmentReference colorRef{};
    colorRef.attachment = 0;
    colorRef.layout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
    VkSubpassDescription subpass{};
    subpass.pipelineBindPoint = VK_PIPELINE_BIND_POINT_GRAPHICS;
    subpass.colorAttachmentCount = 1;
    subpass.pColorAttachments = &colorRef;
    VkSubpassDependency dependency{};
    dependency.srcSubpass = VK_SUBPASS_EXTERNAL;
    dependency.dstSubpass = 0;
    dependency.srcStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    dependency.dstStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    dependency.dstAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
    VkRenderPassCreateInfo renderInfo{VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO};
    renderInfo.attachmentCount = 1;
    renderInfo.pAttachments = &attachment;
    renderInfo.subpassCount = 1;
    renderInfo.pSubpasses = &subpass;
    renderInfo.dependencyCount = 1;
    renderInfo.pDependencies = &dependency;
    result = createRenderPass(device, &renderInfo, nullptr, &renderPass);
    if (result != VK_SUCCESS)
        return fail("vkCreateRenderPass", result);

    for (uint32_t i = 0; i < swapImageCount; i++) {
        VkFramebufferCreateInfo fbInfo{VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO};
        fbInfo.renderPass = renderPass;
        fbInfo.attachmentCount = 1;
        fbInfo.pAttachments = &views[i];
        fbInfo.width = extent.width;
        fbInfo.height = extent.height;
        fbInfo.layers = 1;
        result = createFramebuffer(device, &fbInfo, nullptr, &framebuffers[i]);
        if (result != VK_SUCCESS)
            return fail("vkCreateFramebuffer", result);
    }

    VkCommandPoolCreateInfo poolInfo{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};
    poolInfo.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
    poolInfo.queueFamilyIndex = queueFamily;
    result = createCommandPool(device, &poolInfo, nullptr, &commandPool);
    if (result != VK_SUCCESS)
        return fail("vkCreateCommandPool", result);

    VkCommandBuffer commandBuffer = VK_NULL_HANDLE;
    VkCommandBufferAllocateInfo allocInfo{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
    allocInfo.commandPool = commandPool;
    allocInfo.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
    allocInfo.commandBufferCount = 1;
    result = allocateCommandBuffers(device, &allocInfo, &commandBuffer);
    if (result != VK_SUCCESS)
        return fail("vkAllocateCommandBuffers", result);

    VkSemaphoreCreateInfo semaphoreInfo{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
    result = createSemaphore(device, &semaphoreInfo, nullptr, &acquireSemaphore);
    if (result != VK_SUCCESS)
        return fail("vkCreateSemaphore(acquire)", result);
    result = createSemaphore(device, &semaphoreInfo, nullptr, &renderSemaphore);
    if (result != VK_SUCCESS)
        return fail("vkCreateSemaphore(render)", result);

    constexpr uint32_t kStressFrameTarget = 10000;
    uint32_t presented = 0;
    uint32_t suboptimalCount = 0;
    std::vector<double> frameTimesMs;
    frameTimesMs.reserve(kStressFrameTarget);
    const auto stressStart = std::chrono::steady_clock::now();
    for (uint32_t frame = 0; frame < kStressFrameTarget; frame++) {
        const auto frameStart = std::chrono::steady_clock::now();
        if (frame > 0) {
            result = resetCommandPool(device, commandPool, 0);
            if (result != VK_SUCCESS)
                return fail("vkResetCommandPool", result);
        }

        uint32_t imageIndex = 0;
        result = acquireNextImage(device, swapchain, 5'000'000'000ull,
                                  acquireSemaphore, VK_NULL_HANDLE, &imageIndex);
        if (result != VK_SUCCESS && result != VK_SUBOPTIMAL_KHR)
            return fail("vkAcquireNextImageKHR", result);
        if (result == VK_SUBOPTIMAL_KHR) suboptimalCount++;
        if (imageIndex >= framebuffers.size())
            return fail("acquired image index out of range", VK_ERROR_OUT_OF_DATE_KHR);

        VkCommandBufferBeginInfo beginInfo{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        beginInfo.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        result = beginCommandBuffer(commandBuffer, &beginInfo);
        if (result != VK_SUCCESS)
            return fail("vkBeginCommandBuffer", result);

        VkClearValue clear{};
        clear.color.float32[0] = 0.06f;
        clear.color.float32[1] = 0.28f;
        clear.color.float32[2] = 0.62f;
        clear.color.float32[3] = 1.0f;
        VkRenderPassBeginInfo passInfo{VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO};
        passInfo.renderPass = renderPass;
        passInfo.framebuffer = framebuffers[imageIndex];
        passInfo.renderArea.extent = extent;
        passInfo.clearValueCount = 1;
        passInfo.pClearValues = &clear;
        cmdBeginRenderPass(commandBuffer, &passInfo, VK_SUBPASS_CONTENTS_INLINE);
        cmdEndRenderPass(commandBuffer);
        result = endCommandBuffer(commandBuffer);
        if (result != VK_SUCCESS)
            return fail("vkEndCommandBuffer", result);

        const VkPipelineStageFlags waitStage = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
        submit.waitSemaphoreCount = 1;
        submit.pWaitSemaphores = &acquireSemaphore;
        submit.pWaitDstStageMask = &waitStage;
        submit.commandBufferCount = 1;
        submit.pCommandBuffers = &commandBuffer;
        submit.signalSemaphoreCount = 1;
        submit.pSignalSemaphores = &renderSemaphore;
        result = queueSubmit(queue, 1, &submit, VK_NULL_HANDLE);
        if (result != VK_SUCCESS)
            return fail("vkQueueSubmit", result);

        VkPresentInfoKHR present{VK_STRUCTURE_TYPE_PRESENT_INFO_KHR};
        present.waitSemaphoreCount = 1;
        present.pWaitSemaphores = &renderSemaphore;
        present.swapchainCount = 1;
        present.pSwapchains = &swapchain;
        present.pImageIndices = &imageIndex;
        result = queuePresent(queue, &present);
        if (result != VK_SUCCESS && result != VK_SUBOPTIMAL_KHR)
            return fail("vkQueuePresentKHR", result);
        if (result == VK_SUBOPTIMAL_KHR) suboptimalCount++;
        result = queueWaitIdle(queue);
        if (result != VK_SUCCESS)
            return fail("vkQueueWaitIdle", result);
        presented++;
        const auto frameEnd = std::chrono::steady_clock::now();
        frameTimesMs.push_back(std::chrono::duration<double, std::milli>(frameEnd - frameStart).count());
    }

    const auto stressEnd = std::chrono::steady_clock::now();
    const double elapsedMs = std::chrono::duration<double, std::milli>(stressEnd - stressStart).count();
    const double fps = elapsedMs > 0.0 ? (static_cast<double>(presented) * 1000.0 / elapsedMs) : 0.0;
    const double avgFrameMs = presented ? (elapsedMs / static_cast<double>(presented)) : 0.0;
    double minFrameMs = 0.0, maxFrameMs = 0.0, p95FrameMs = 0.0, p99FrameMs = 0.0;
    if (!frameTimesMs.empty()) {
        std::vector<double> sortedTimes = frameTimesMs;
        std::sort(sortedTimes.begin(), sortedTimes.end());
        minFrameMs = sortedTimes.front();
        maxFrameMs = sortedTimes.back();
        p95FrameMs = sortedTimes[static_cast<size_t>((sortedTimes.size() - 1) * 0.95)];
        p99FrameMs = sortedTimes[static_cast<size_t>((sortedTimes.size() - 1) * 0.99)];
    }
    cleanup();
    out << "Swapchain: PASS\n";
    out << "Format: VK_FORMAT_R8G8B8A8_UNORM\n";
    out << "Extent: " << extent.width << " x " << extent.height << "\n";
    out << "Images: " << swapImageCount << "\n";
    out << "Stress target: " << kStressFrameTarget << " frames\n";
    out << "GPU clear + acquire/present frames: " << presented << "/" << kStressFrameTarget << "\n";
    out << "Suboptimal results: " << suboptimalCount << "\n";
    out << "Elapsed: " << elapsedMs << " ms\n";
    out << "Average frame time: " << avgFrameMs << " ms\n";
    out << "Frame time min / p95 / p99 / max: " << minFrameMs << " / " << p95FrameMs
        << " / " << p99FrameMs << " / " << maxFrameMs << " ms\n";
    out << "Measured throughput: " << fps << " frames/sec (includes FIFO present + queue idle)\n";
    out << "Present path: native Vulkan swapchain image -> FIFO queue present\n";
    return out.str();
}
