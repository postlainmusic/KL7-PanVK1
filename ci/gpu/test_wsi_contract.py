#!/usr/bin/env python3
"""KL7 Android WSI source contract tests. These do not replace device tests."""
from pathlib import Path

root = Path(__file__).resolve().parents[2]
wsi = (root / "src/vulkan/wsi/wsi_common.c").read_text()
pan = (root / "src/panfrost/vulkan/panvk_wsi.c").read_text()
pkg = (root / "ci/gpu/package_driver.py").read_text()

def check(condition, title):
    if not condition:
        raise AssertionError(title)
    print("PASS:", title)

images = wsi.split("wsi_GetSwapchainImagesKHR(", 1)[1].split("wsi_AcquireNextImageKHR(", 1)[0]
check("VK_OUTARRAY_MAKE_TYPED" in images and "vk_outarray_status(&images)" in images,
      "Image array follows Vulkan count / capacity contract")
check("supplied_count" in images and "KL7_WSI GetSwapchainImagesKHR" in images,
      "Caller capacity and real image count are recorded")
check("return result;" in images and "return VK_SUCCESS;" not in images,
      "VK_INCOMPLETE is not replaced with fake success")
check("KL7_WSI CreateSwapchainKHR" in pan and "pCreateInfo->minImageCount" in pan,
      "Swapchain allocation count is diagnosed")
check('"libraryName": driver.name' in pkg and '"meta.json"' in pkg,
      "AdrenoTools ZIP metadata matches actual library name")
print("Static WSI regression checks passed. Device-level Vulkan remains unverified.")
