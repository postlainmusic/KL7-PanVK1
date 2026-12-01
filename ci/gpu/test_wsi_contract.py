#!/usr/bin/env python3
"""KL7 Android WSI source contract tests. These do not replace device tests."""
from pathlib import Path

root = Path(__file__).resolve().parents[2]
wsi = (root / "src/vulkan/wsi/wsi_common.c").read_text()
pan = (root / "src/panfrost/vulkan/panvk_wsi.c").read_text()
anb = (root / "src/panfrost/vulkan/panvk_android.c").read_text()
hal = (root / "src/vulkan/runtime/vk_android.c").read_text()
meson = (root / "src/panfrost/vulkan/meson.build").read_text()
pkg = (root / "ci/gpu/package_driver.py").read_text()

def check(condition, title):
    if not condition:
        raise AssertionError(title)
    print("PASS:", title)

images = wsi.split("wsi_GetSwapchainImagesKHR(", 1)[1].split("wsi_AcquireNextImageKHR(", 1)[0]
check("VK_OUTARRAY_MAKE_TYPED" in images and "vk_outarray_status(&images)" in images,
      "Image array follows Vulkan count / capacity contract")
check(all(token in images for token in ("supplied_count", '"KL7_WSI"',
      "GetSwapchainImagesKHR query=%u capacity=%u available=%u returned=%u result=%d",
      "swapchain->image_count", "*pSwapchainImageCount")),
      "Caller capacity and real image count are recorded")
check("return result;" in images and "return VK_SUCCESS;" not in images,
      "VK_INCOMPLETE is not replaced with fake success")
check("pSwapchainImages ? *pSwapchainImageCount : 0" in images,
      "Count-only queries never read uninitialized caller capacity")
check(all(token in pan for token in ('"KL7_WSI"',
      "CreateSwapchainKHR requested=%u allocated=%u", "pCreateInfo->minImageCount",
      "num_images")),
      "Swapchain allocation count is diagnosed")
check("__android_log_print" in images and '"KL7_WSI"' in images,
      "GetSwapchainImagesKHR logs via Android Logcat")
check("__android_log_print" in pan and "image_ready count=%u" in pan,
      "PanVK native WSI logs allocated images")
check("ANB CreateImage" in anb and "ANB BindImageMemory" in anb,
      "Android Vulkan loader native-buffer path is instrumented")
check("Mesa Android Vulkan HAL opened" in hal,
      "HAL entrypoint identifies Android loader path")
check("find_library('log'" in meson and '"liblog.so"' in pkg,
      "Android liblog linkage and packaged ELF audit exist")
check('"libraryName": driver.name' in pkg and '"meta.json"' in pkg,
      "AdrenoTools ZIP metadata matches actual library name")
print("Static WSI regression checks passed. Device-level Vulkan remains unverified.")
