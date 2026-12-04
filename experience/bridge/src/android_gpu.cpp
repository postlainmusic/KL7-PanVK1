#define VK_USE_PLATFORM_ANDROID_KHR
#include "experience/bridge/src/android_internal.hpp"
#include <android/native_window.h>
#include <vulkan/vulkan.h>
#include <algorithm>
#include <array>
#include <cstdint>
#include <cstring>
#include <utility>
#include <new>
#include <vector>
/* Real Android Vulkan WSI: transfer-clear an acquired swapchain image and
 * present using acquire/submit/present semaphores. No synthetic GPU results.
 * All entry points are caller-serialized, queue ownership stays with bridge.
 */
struct plt_android_gpu {
  ANativeWindow* window=nullptr; /* borrowed from bridge; never releases */
  plt_present_policy policy=PLT_PRESENT_BALANCED;
  VkInstance instance=VK_NULL_HANDLE;
  VkPhysicalDevice physical=VK_NULL_HANDLE;
  VkDevice device=VK_NULL_HANDLE;
  VkSurfaceKHR surface=VK_NULL_HANDLE;
  VkQueue queue=VK_NULL_HANDLE;
  uint32_t queue_family=0;
  VkCommandPool pool=VK_NULL_HANDLE;
  VkSwapchainKHR swap=VK_NULL_HANDLE;
  VkFormat format=VK_FORMAT_UNDEFINED;
  VkExtent2D extent{};
  std::vector<VkImage> images;
  std::vector<VkCommandBuffer> commands;
  std::vector<VkSemaphore> render_finished;
  std::vector<VkFence> image_inflight;
  std::vector<uint8_t> initialized;
  struct Slot { VkSemaphore acquired=VK_NULL_HANDLE; VkFence fence=VK_NULL_HANDLE; };
  Slot slots[2]{};
  uint32_t slot=0;
  uint64_t rebuild_count=0;
  bool recreate_pending=false;
  VkPipelineCache pipeline_cache=VK_NULL_HANDLE;
  struct Shader {uint64_t id=0;VkShaderModule module=VK_NULL_HANDLE;};
  std::array<Shader,32> shaders{};
  struct Staging {VkBuffer buffer=VK_NULL_HANDLE;VkDeviceMemory memory=VK_NULL_HANDLE;void* mapped=nullptr;uint64_t bytes=0;};
  Staging staging[2]{};
};
namespace {
bool extension(const std::vector<VkExtensionProperties>& ex,const char* name) {
  for(const auto& e:ex) if(std::strcmp(e.extensionName,name)==0)return true;
  return false;
}
void clear_swap(plt_android_gpu* g) {
  if(!g->device)return;
  if(!g->commands.empty()) vkFreeCommandBuffers(g->device,g->pool,
      static_cast<uint32_t>(g->commands.size()),g->commands.data());
  for(auto s:g->render_finished)if(s)vkDestroySemaphore(g->device,s,nullptr);
  g->commands.clear();g->render_finished.clear();g->images.clear();
  g->image_inflight.clear();g->initialized.clear();
  if(g->swap)vkDestroySwapchainKHR(g->device,g->swap,nullptr);
  g->swap=VK_NULL_HANDLE;g->extent={};
}
void clear_staging(plt_android_gpu* g) {
  for(auto& s:g->staging){
    if(s.mapped && s.memory)vkUnmapMemory(g->device,s.memory);
    if(s.buffer)vkDestroyBuffer(g->device,s.buffer,nullptr);
    if(s.memory)vkFreeMemory(g->device,s.memory,nullptr);
    s={};
  }
}
plf_status ensure_staging(plt_android_gpu* g) {
  const uint64_t required=static_cast<uint64_t>(g->extent.width)*g->extent.height*4;
  if(!required || required>512ull*1024*1024)return PLF_OUT_OF_MEMORY;
  if(g->staging[0].bytes>=required && g->staging[1].bytes>=required)
    return PLF_OK;
  vkDeviceWaitIdle(g->device);
  clear_staging(g);
  VkPhysicalDeviceMemoryProperties memory{};
  vkGetPhysicalDeviceMemoryProperties(g->physical,&memory);
  for(auto& s:g->staging){
    VkBufferCreateInfo ci{};ci.sType=VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
    ci.size=required;ci.usage=VK_BUFFER_USAGE_TRANSFER_SRC_BIT;
    ci.sharingMode=VK_SHARING_MODE_EXCLUSIVE;
    if(vkCreateBuffer(g->device,&ci,nullptr,&s.buffer)!=VK_SUCCESS)
      return PLF_OUT_OF_MEMORY;
    VkMemoryRequirements req{};
    vkGetBufferMemoryRequirements(g->device,s.buffer,&req);
    uint32_t type=UINT32_MAX;
    for(uint32_t i=0;i<memory.memoryTypeCount;++i){
      if((req.memoryTypeBits&(1u<<i)) &&
         (memory.memoryTypes[i].propertyFlags&
          (VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT))==
          (VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT)){
        type=i;break;
      }
    }
    if(type==UINT32_MAX)return PLF_NOT_FOUND;
    VkMemoryAllocateInfo alloc{};alloc.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
    alloc.allocationSize=req.size;alloc.memoryTypeIndex=type;
    if(vkAllocateMemory(g->device,&alloc,nullptr,&s.memory)!=VK_SUCCESS)
      return PLF_OUT_OF_MEMORY;
    if(vkBindBufferMemory(g->device,s.buffer,s.memory,0)!=VK_SUCCESS)
      return PLF_INVALID_STATE;
    if(vkMapMemory(g->device,s.memory,0,required,0,&s.mapped)!=VK_SUCCESS)
      return PLF_INVALID_STATE;
    s.bytes=required;
  }
  return PLF_OK;
}
void destroy_gpu(plt_android_gpu* g) {
  if(!g)return;
  if(g->device) {
    vkDeviceWaitIdle(g->device);
    clear_swap(g);
    clear_staging(g);
    for(auto& shader:g->shaders){if(shader.module)vkDestroyShaderModule(g->device,shader.module,nullptr);shader={};}
    if(g->pipeline_cache)vkDestroyPipelineCache(g->device,g->pipeline_cache,nullptr);
    for(const auto& slot:g->slots) {
      if(slot.acquired)vkDestroySemaphore(g->device,slot.acquired,nullptr);
      if(slot.fence)vkDestroyFence(g->device,slot.fence,nullptr);
    }
    if(g->pool)vkDestroyCommandPool(g->device,g->pool,nullptr);
    vkDestroyDevice(g->device,nullptr);
  }
  if(g->surface && g->instance)vkDestroySurfaceKHR(g->instance,g->surface,nullptr);
  if(g->instance)vkDestroyInstance(g->instance,nullptr);
  delete g;
}
plf_status rebuild(plt_android_gpu* g) {
  VkSurfaceCapabilitiesKHR caps{};
  if(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(g->physical,g->surface,&caps)!=VK_SUCCESS)
    return PLF_INVALID_STATE;
  if(!(caps.supportedUsageFlags&VK_IMAGE_USAGE_TRANSFER_DST_BIT))
    return PLF_NOT_FOUND; /* cannot honestly clear this swapchain */
  uint32_t n=0;
  if(vkGetPhysicalDeviceSurfaceFormatsKHR(g->physical,g->surface,&n,nullptr)!=VK_SUCCESS || !n)
    return PLF_NOT_FOUND;
  std::vector<VkSurfaceFormatKHR> formats(n);
  if(vkGetPhysicalDeviceSurfaceFormatsKHR(g->physical,g->surface,&n,formats.data())!=VK_SUCCESS)
    return PLF_INVALID_STATE;
  VkSurfaceFormatKHR choice=formats[0];
  for(const auto& f:formats)if(f.format==VK_FORMAT_R8G8B8A8_UNORM ||
                                f.format==VK_FORMAT_B8G8R8A8_UNORM) {choice=f;break;}
  n=0;
  if(vkGetPhysicalDeviceSurfacePresentModesKHR(g->physical,g->surface,&n,nullptr)!=VK_SUCCESS||!n)
    return PLF_NOT_FOUND;
  std::vector<VkPresentModeKHR> modes(n);
  if(vkGetPhysicalDeviceSurfacePresentModesKHR(g->physical,g->surface,&n,modes.data())!=VK_SUCCESS)
    return PLF_INVALID_STATE;
  VkPresentModeKHR mode=VK_PRESENT_MODE_FIFO_KHR;
  if(g->policy==PLT_PRESENT_LOW_LATENCY) {
    for(auto m:modes)if(m==VK_PRESENT_MODE_MAILBOX_KHR)mode=m;
  }
  VkExtent2D ext=caps.currentExtent;
  if(ext.width==UINT32_MAX) {
    const int32_t w=ANativeWindow_getWidth(g->window);
    const int32_t h=ANativeWindow_getHeight(g->window);
    if(w<=0 || h<=0)return PLF_INVALID_STATE;
    ext.width=std::clamp(static_cast<uint32_t>(w),caps.minImageExtent.width,caps.maxImageExtent.width);
    ext.height=std::clamp(static_cast<uint32_t>(h),caps.minImageExtent.height,caps.maxImageExtent.height);
  }
  if(!ext.width || !ext.height)return PLF_INVALID_STATE;
  uint32_t count=caps.minImageCount+1;
  if(count<caps.minImageCount)count=caps.minImageCount;
  if(caps.maxImageCount && count>caps.maxImageCount)count=caps.maxImageCount;
  VkCompositeAlphaFlagBitsKHR alpha=VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
  if(!(caps.supportedCompositeAlpha&alpha)) {
    const VkCompositeAlphaFlagBitsKHR choices[]={
      VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR,VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR,
      VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR};
    bool selected=false;
    for(auto v:choices)if(caps.supportedCompositeAlpha&v){alpha=v;selected=true;break;}
    if(!selected)return PLF_NOT_FOUND;
  }
  VkSwapchainCreateInfoKHR cfg{};
  cfg.sType=VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;
  cfg.surface=g->surface;cfg.minImageCount=count;cfg.imageFormat=choice.format;
  cfg.imageColorSpace=choice.colorSpace;cfg.imageExtent=ext;cfg.imageArrayLayers=1;
  cfg.imageUsage=VK_IMAGE_USAGE_TRANSFER_DST_BIT;cfg.imageSharingMode=VK_SHARING_MODE_EXCLUSIVE;
  cfg.preTransform=caps.currentTransform;cfg.compositeAlpha=alpha;
  cfg.presentMode=mode;cfg.clipped=VK_TRUE;cfg.oldSwapchain=VK_NULL_HANDLE; /* avoid retiring old swapchain before new build commits */
  VkSwapchainKHR next=VK_NULL_HANDLE;
  const auto result=vkCreateSwapchainKHR(g->device,&cfg,nullptr,&next);
  if(result!=VK_SUCCESS)return PLF_INVALID_STATE;
  uint32_t actual=0;
  if(vkGetSwapchainImagesKHR(g->device,next,&actual,nullptr)!=VK_SUCCESS || !actual) {
    vkDestroySwapchainKHR(g->device,next,nullptr);return PLF_INVALID_STATE;
  }
  std::vector<VkImage> new_images(actual);
  if(vkGetSwapchainImagesKHR(g->device,next,&actual,new_images.data())!=VK_SUCCESS){
    vkDestroySwapchainKHR(g->device,next,nullptr);return PLF_INVALID_STATE;
  }
  new_images.resize(actual);
  std::vector<VkCommandBuffer> cmds(actual,VK_NULL_HANDLE);
  VkCommandBufferAllocateInfo alloc{};
  alloc.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
  alloc.commandPool=g->pool;alloc.level=VK_COMMAND_BUFFER_LEVEL_PRIMARY;
  alloc.commandBufferCount=actual;
  if(vkAllocateCommandBuffers(g->device,&alloc,cmds.data())!=VK_SUCCESS) {
    vkDestroySwapchainKHR(g->device,next,nullptr);return PLF_OUT_OF_MEMORY;
  }
  std::vector<VkSemaphore> ready(actual,VK_NULL_HANDLE);
  VkSemaphoreCreateInfo sem{};
  sem.sType=VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
  bool created=true;
  for(auto& obj:ready)if(vkCreateSemaphore(g->device,&sem,nullptr,&obj)!=VK_SUCCESS){
    created=false;break;
  }
  if(!created){
    for(auto obj:ready)if(obj)vkDestroySemaphore(g->device,obj,nullptr);
    vkFreeCommandBuffers(g->device,g->pool,actual,cmds.data());
    vkDestroySwapchainKHR(g->device,next,nullptr);return PLF_OUT_OF_MEMORY;
  }
  /* Preserve old swapchain until all Vulkan work completes; never free
   * resources while present queue may still reference them. */
  vkDeviceWaitIdle(g->device);
  clear_swap(g);
  g->swap=next;g->format=choice.format;g->extent=ext;
  g->images=std::move(new_images);g->commands=std::move(cmds);
  g->render_finished=std::move(ready);
  g->image_inflight.assign(actual,VK_NULL_HANDLE);
  g->initialized.assign(actual,0);
  g->recreate_pending=false;
  ++g->rebuild_count;
  return PLF_OK;
}
plf_status init(plt_android_gpu* g) {
  uint32_t ext_count=0;
  if(vkEnumerateInstanceExtensionProperties(nullptr,&ext_count,nullptr)!=VK_SUCCESS)
    return PLF_NOT_FOUND;
  std::vector<VkExtensionProperties> ie(ext_count);
  if(vkEnumerateInstanceExtensionProperties(nullptr,&ext_count,ie.data())!=VK_SUCCESS ||
     !extension(ie,VK_KHR_SURFACE_EXTENSION_NAME) ||
     !extension(ie,VK_KHR_ANDROID_SURFACE_EXTENSION_NAME))return PLF_NOT_FOUND;
  const char* iext[]={VK_KHR_SURFACE_EXTENSION_NAME,VK_KHR_ANDROID_SURFACE_EXTENSION_NAME};
  VkApplicationInfo app{};
  app.sType=VK_STRUCTURE_TYPE_APPLICATION_INFO;
  app.pApplicationName="POSTLAIN Experience";app.apiVersion=VK_API_VERSION_1_0;
  VkInstanceCreateInfo ci{};
  ci.sType=VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
  ci.pApplicationInfo=&app;ci.enabledExtensionCount=2;ci.ppEnabledExtensionNames=iext;
  if(vkCreateInstance(&ci,nullptr,&g->instance)!=VK_SUCCESS)return PLF_NOT_FOUND;
  VkAndroidSurfaceCreateInfoKHR ac{};
  ac.sType=VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR;
  ac.window=g->window;
  if(vkCreateAndroidSurfaceKHR(g->instance,&ac,nullptr,&g->surface)!=VK_SUCCESS)
    return PLF_INVALID_STATE;
  uint32_t count=0;
  if(vkEnumeratePhysicalDevices(g->instance,&count,nullptr)!=VK_SUCCESS || !count)
    return PLF_NOT_FOUND;
  std::vector<VkPhysicalDevice> devices(count);
  if(vkEnumeratePhysicalDevices(g->instance,&count,devices.data())!=VK_SUCCESS)
    return PLF_NOT_FOUND;
  for(auto physical:devices) {
    uint32_t ext_n=0;
    if(vkEnumerateDeviceExtensionProperties(physical,nullptr,&ext_n,nullptr)!=VK_SUCCESS)continue;
    std::vector<VkExtensionProperties> extensions(ext_n);
    if(vkEnumerateDeviceExtensionProperties(physical,nullptr,&ext_n,extensions.data())!=VK_SUCCESS ||
       !extension(extensions,VK_KHR_SWAPCHAIN_EXTENSION_NAME))continue;
    uint32_t qn=0;vkGetPhysicalDeviceQueueFamilyProperties(physical,&qn,nullptr);
    std::vector<VkQueueFamilyProperties> families(qn);
    vkGetPhysicalDeviceQueueFamilyProperties(physical,&qn,families.data());
    for(uint32_t i=0;i<qn;i++){
      VkBool32 present=VK_FALSE;
      if(vkGetPhysicalDeviceSurfaceSupportKHR(physical,i,g->surface,&present)!=VK_SUCCESS)continue;
      if(present && (families[i].queueFlags&VK_QUEUE_GRAPHICS_BIT)){
        g->physical=physical;g->queue_family=i;break;
      }
    }
    if(g->physical)break;
  }
  if(!g->physical)return PLF_NOT_FOUND;
  const float priority=1.f;
  VkDeviceQueueCreateInfo qi{};
  qi.sType=VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
  qi.queueFamilyIndex=g->queue_family;qi.queueCount=1;qi.pQueuePriorities=&priority;
  const char* dext[]={VK_KHR_SWAPCHAIN_EXTENSION_NAME};
  VkDeviceCreateInfo dc{};
  dc.sType=VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
  dc.queueCreateInfoCount=1;dc.pQueueCreateInfos=&qi;
  dc.enabledExtensionCount=1;dc.ppEnabledExtensionNames=dext;
  if(vkCreateDevice(g->physical,&dc,nullptr,&g->device)!=VK_SUCCESS)return PLF_NOT_FOUND;
  vkGetDeviceQueue(g->device,g->queue_family,0,&g->queue);
  VkCommandPoolCreateInfo pool{};
  pool.sType=VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
  pool.queueFamilyIndex=g->queue_family;
  pool.flags=VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
  if(vkCreateCommandPool(g->device,&pool,nullptr,&g->pool)!=VK_SUCCESS)
    return PLF_OUT_OF_MEMORY;
  VkSemaphoreCreateInfo sem{};
  sem.sType=VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
  VkFenceCreateInfo fence{};
  fence.sType=VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
  fence.flags=VK_FENCE_CREATE_SIGNALED_BIT;
  for(auto& slot:g->slots) {
    if(vkCreateSemaphore(g->device,&sem,nullptr,&slot.acquired)!=VK_SUCCESS ||
       vkCreateFence(g->device,&fence,nullptr,&slot.fence)!=VK_SUCCESS)
      return PLF_OUT_OF_MEMORY;
  }
  VkPipelineCacheCreateInfo pci{};pci.sType=VK_STRUCTURE_TYPE_PIPELINE_CACHE_CREATE_INFO;
  if(vkCreatePipelineCache(g->device,&pci,nullptr,&g->pipeline_cache)!=VK_SUCCESS)
    return PLF_OUT_OF_MEMORY;
  return rebuild(g);
}
plf_status draw(plt_android_gpu* g,uint32_t image,const float rgba[4],VkBuffer upload) {
  VkCommandBuffer cmd=g->commands[image];
  if(vkResetCommandBuffer(cmd,0)!=VK_SUCCESS)return PLF_INVALID_STATE;
  VkCommandBufferBeginInfo begin{};
  begin.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
  begin.flags=VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
  if(vkBeginCommandBuffer(cmd,&begin)!=VK_SUCCESS)return PLF_INVALID_STATE;
  VkImageMemoryBarrier to_transfer{};
  to_transfer.sType=VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
  to_transfer.oldLayout=g->initialized[image]?VK_IMAGE_LAYOUT_PRESENT_SRC_KHR:VK_IMAGE_LAYOUT_UNDEFINED;
  to_transfer.newLayout=VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
  to_transfer.srcQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
  to_transfer.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
  to_transfer.image=g->images[image];to_transfer.subresourceRange.aspectMask=VK_IMAGE_ASPECT_COLOR_BIT;
  to_transfer.subresourceRange.levelCount=1;to_transfer.subresourceRange.layerCount=1;
  to_transfer.dstAccessMask=VK_ACCESS_TRANSFER_WRITE_BIT;
  vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,VK_PIPELINE_STAGE_TRANSFER_BIT,
                       0,0,nullptr,0,nullptr,1,&to_transfer);
  VkClearColorValue color{};
  if(!upload)for(int i=0;i<4;++i)color.float32[i]=rgba[i];
  VkImageSubresourceRange range{};
  range.aspectMask=VK_IMAGE_ASPECT_COLOR_BIT;range.levelCount=1;range.layerCount=1;
  if(upload){
    VkBufferImageCopy region{};
    region.imageSubresource.aspectMask=VK_IMAGE_ASPECT_COLOR_BIT;
    region.imageSubresource.layerCount=1;
    region.imageExtent={g->extent.width,g->extent.height,1};
    vkCmdCopyBufferToImage(cmd,upload,g->images[image],
                           VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,1,&region);
  }else vkCmdClearColorImage(cmd,g->images[image],VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,&color,1,&range);
  VkImageMemoryBarrier to_present=to_transfer;
  to_present.oldLayout=VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
  to_present.newLayout=VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
  to_present.srcAccessMask=VK_ACCESS_TRANSFER_WRITE_BIT;
  to_present.dstAccessMask=0;
  vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_TRANSFER_BIT,VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
                       0,0,nullptr,0,nullptr,1,&to_present);
  return vkEndCommandBuffer(cmd)==VK_SUCCESS?PLF_OK:PLF_INVALID_STATE;
}
}
plf_status plt_android_gpu_create(void* window,plt_present_policy policy,plt_android_gpu** out) {
  if(!window || !out)return PLF_INVALID_ARGUMENT;
  *out=nullptr;
  auto* gpu=new(std::nothrow) plt_android_gpu;
  if(!gpu)return PLF_OUT_OF_MEMORY;
  gpu->window=static_cast<ANativeWindow*>(window);gpu->policy=policy;
  const auto status=init(gpu);
  if(status!=PLF_OK){destroy_gpu(gpu);return status;}
  *out=gpu;return PLF_OK;
}
namespace {
plf_status present_impl(plt_android_gpu* g,const float rgba[4],
                        const uint8_t* pixels,uint32_t width,uint32_t height,uint32_t stride) {
  if(!g || !g->swap)return PLF_INVALID_STATE;
  if(g->recreate_pending) {
    const auto r=rebuild(g);
    if(r!=PLF_OK)return r;
  }
  /* Establish upload buffer before image acquisition, otherwise a failed
   * staging allocation strands an acquired image/semaphore. */
  if(pixels){
    if(g->format!=VK_FORMAT_R8G8B8A8_UNORM &&
       g->format!=VK_FORMAT_R8G8B8A8_SRGB &&
       g->format!=VK_FORMAT_B8G8R8A8_UNORM &&
       g->format!=VK_FORMAT_B8G8R8A8_SRGB)return PLF_NOT_FOUND;
    const auto staging=ensure_staging(g);
    if(staging!=PLF_OK)return staging;
  }
  auto& slot=g->slots[g->slot];
  if(vkWaitForFences(g->device,1,&slot.fence,VK_TRUE,1000000000ULL)!=VK_SUCCESS)
    return PLF_TIMEOUT;
  uint32_t image=0;
  VkResult acquire=vkAcquireNextImageKHR(g->device,g->swap,1000000000ULL,
                                         slot.acquired,VK_NULL_HANDLE,&image);
  if(acquire==VK_ERROR_OUT_OF_DATE_KHR) {
    const auto status=rebuild(g);
    if(status!=PLF_OK)return status;
    if(pixels){const auto staging=ensure_staging(g);if(staging!=PLF_OK)return staging;}
    acquire=vkAcquireNextImageKHR(g->device,g->swap,1000000000ULL,
                                 slot.acquired,VK_NULL_HANDLE,&image);
  }
  if(acquire==VK_TIMEOUT || acquire==VK_NOT_READY)return PLF_TIMEOUT;
  if(acquire!=VK_SUCCESS && acquire!=VK_SUBOPTIMAL_KHR)return PLF_INVALID_STATE;
  if(image>=g->images.size())return PLF_INVALID_STATE;
  if(g->image_inflight[image] && g->image_inflight[image]!=slot.fence) {
    if(vkWaitForFences(g->device,1,&g->image_inflight[image],VK_TRUE,1000000000ULL)!=VK_SUCCESS)
      return PLF_TIMEOUT;
  }
  /* Per-image render-finished binary semaphores must not be signalled again
   * until prior present consumption completes. Bounded queue idle protects
   * this conservative Vulkan 1.0 synchronization model. */
  if(vkQueueWaitIdle(g->queue)!=VK_SUCCESS)return PLF_INVALID_STATE;
  VkBuffer upload=VK_NULL_HANDLE;
  if(pixels){
    auto* dst=static_cast<uint8_t*>(g->staging[g->slot].mapped);
    const bool swizzle=g->format==VK_FORMAT_B8G8R8A8_UNORM ||
                       g->format==VK_FORMAT_B8G8R8A8_SRGB;
    for(uint32_t y=0;y<g->extent.height;++y){
      const uint32_t sy=static_cast<uint32_t>((static_cast<uint64_t>(y)*height)/g->extent.height);
      const auto* row=pixels+static_cast<size_t>(sy)*stride;
      auto* out=dst+static_cast<size_t>(y)*g->extent.width*4;
      for(uint32_t x=0;x<g->extent.width;++x){
        const uint32_t sx=static_cast<uint32_t>((static_cast<uint64_t>(x)*width)/g->extent.width);
        const auto* src=row+static_cast<size_t>(sx)*4;
        auto* dp=out+static_cast<size_t>(x)*4;
        dp[0]=src[swizzle?2:0];dp[1]=src[1];dp[2]=src[swizzle?0:2];dp[3]=src[3];
      }
    }
    upload=g->staging[g->slot].buffer;
  }
  const auto recorded=draw(g,image,rgba,upload);
  if(recorded!=PLF_OK) {
    /* Acquired semaphore cannot be reused; recover by rebuilding after
     * device idle rather than silently keeping a signalled semaphore. */
    g->recreate_pending=true;vkDeviceWaitIdle(g->device);return recorded;
  }
  if(vkResetFences(g->device,1,&slot.fence)!=VK_SUCCESS)return PLF_INVALID_STATE;
  const VkPipelineStageFlags stage=VK_PIPELINE_STAGE_TRANSFER_BIT;
  VkSubmitInfo submit{};
  submit.sType=VK_STRUCTURE_TYPE_SUBMIT_INFO;
  submit.waitSemaphoreCount=1;submit.pWaitSemaphores=&slot.acquired;
  submit.pWaitDstStageMask=&stage;submit.commandBufferCount=1;
  submit.pCommandBuffers=&g->commands[image];
  submit.signalSemaphoreCount=1;submit.pSignalSemaphores=&g->render_finished[image];
  const auto queued=vkQueueSubmit(g->queue,1,&submit,slot.fence);
  if(queued!=VK_SUCCESS)return PLF_INVALID_STATE;
  g->image_inflight[image]=slot.fence;g->initialized[image]=1;
  VkPresentInfoKHR info{};
  info.sType=VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;
  info.waitSemaphoreCount=1;info.pWaitSemaphores=&g->render_finished[image];
  info.swapchainCount=1;info.pSwapchains=&g->swap;info.pImageIndices=&image;
  const auto presented=vkQueuePresentKHR(g->queue,&info);
  g->slot=(g->slot+1)%2;
  if(acquire==VK_SUBOPTIMAL_KHR || presented==VK_SUBOPTIMAL_KHR ||
     presented==VK_ERROR_OUT_OF_DATE_KHR)g->recreate_pending=true;
  return presented==VK_SUCCESS || presented==VK_SUBOPTIMAL_KHR?
         PLF_OK:PLF_INVALID_STATE;
}
}
uint64_t plt_android_gpu_rebuild_count(plt_android_gpu* g){return g?g->rebuild_count:0;}
plf_status plt_android_gpu_present(plt_android_gpu* g,const float rgba[4]) {
  return present_impl(g,rgba,nullptr,0,0,0);
}
plf_status plt_android_gpu_present_pixels(plt_android_gpu* g,
  const uint8_t* pixels,uint32_t width,uint32_t height,uint32_t stride) {
  if(!g || !pixels || !width || !height ||
     static_cast<uint64_t>(width)*4u>stride)return PLF_INVALID_ARGUMENT;
  const float black[4]={0,0,0,1};
  return present_impl(g,black,pixels,width,height,stride);
}
plf_status plt_android_gpu_shader_store(plt_android_gpu* g,uint64_t id,
                                         const uint32_t* data,uint32_t count) {
  if(!g || !id || !data || count<5)return PLF_INVALID_ARGUMENT;
  for(const auto& s:g->shaders)if(s.id==id)return PLF_ALREADY_EXISTS;
  for(auto& s:g->shaders)if(!s.id){
    VkShaderModuleCreateInfo ci{};ci.sType=VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
    ci.codeSize=static_cast<size_t>(count)*sizeof(uint32_t);
    ci.pCode=data;
    VkShaderModule module=VK_NULL_HANDLE;
    const auto result=vkCreateShaderModule(g->device,&ci,nullptr,&module);
    if(result!=VK_SUCCESS)return PLF_INVALID_ARGUMENT;
    s.id=id;s.module=module;return PLF_OK;
  }
  return PLF_QUEUE_FULL;
}
plf_status plt_android_gpu_shader_remove(plt_android_gpu* g,uint64_t id) {
  if(!g || !id)return PLF_INVALID_ARGUMENT;
  for(auto& s:g->shaders)if(s.id==id){
    vkDeviceWaitIdle(g->device);
    vkDestroyShaderModule(g->device,s.module,nullptr);
    s={};return PLF_OK;
  }
  return PLF_NOT_FOUND;
}
void plt_android_gpu_dimensions(plt_android_gpu* g,uint32_t* w,uint32_t* h,uint32_t* count) {
  if(w)*w=g?g->extent.width:0;
  if(h)*h=g?g->extent.height:0;
  if(count)*count=g?static_cast<uint32_t>(g->images.size()):0;
}
void plt_android_gpu_destroy(plt_android_gpu* g){destroy_gpu(g);}
