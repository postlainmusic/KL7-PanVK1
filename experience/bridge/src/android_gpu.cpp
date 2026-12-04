#define VK_USE_PLATFORM_ANDROID_KHR
#include "experience/bridge/src/android_internal.hpp"
#include <android/native_window.h>
#include <vulkan/vulkan.h>
#include "postlain_scene_spirv.h"
#include <algorithm>
#include <cmath>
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
  /* Vulkan 1.0 instanced graphics. Two permanently mapped SSBO slots and
   * descriptors; shader pipeline is recreated only on swapchain format change.
   * Buffer ownership is not shared with borrowed app scene descriptors. */
  struct SceneBuffer {
    VkBuffer buffer=VK_NULL_HANDLE;
    VkDeviceMemory memory=VK_NULL_HANDLE;
    void* mapped=nullptr;
  };
  SceneBuffer scene_buffer[2]{};
  VkDescriptorSetLayout scene_set_layout=VK_NULL_HANDLE;
  VkDescriptorPool scene_descriptor_pool=VK_NULL_HANDLE;
  VkDescriptorSet scene_sets[2]{};
  VkPipelineLayout scene_pipeline_layout=VK_NULL_HANDLE;
  VkRenderPass scene_render_pass=VK_NULL_HANDLE;
  VkPipeline scene_pipeline=VK_NULL_HANDLE;
  std::vector<VkImageView> scene_views;
  std::vector<VkFramebuffer> scene_framebuffers;
  bool scene_usable=false;
  uint64_t scene_frames=0;
  VkQueryPool timestamp_pool=VK_NULL_HANDLE;
  uint32_t timestamp_bits=0;
  float timestamp_period=0.f;
  bool timestamp_pending[2]{};
  std::array<uint64_t,256> gpu_durations{};
  uint32_t gpu_sample_count=0,gpu_sample_cursor=0;
  uint64_t last_gpu_ns=0;
};
namespace {
bool extension(const std::vector<VkExtensionProperties>& ex,const char* name) {
  for(const auto& e:ex) if(std::strcmp(e.extensionName,name)==0)return true;
  return false;
}
void clear_scene_targets(plt_android_gpu* g){
  for(auto f:g->scene_framebuffers)if(f)vkDestroyFramebuffer(g->device,f,nullptr);
  g->scene_framebuffers.clear();
  for(auto view:g->scene_views)if(view)vkDestroyImageView(g->device,view,nullptr);
  g->scene_views.clear();
  if(g->scene_pipeline)vkDestroyPipeline(g->device,g->scene_pipeline,nullptr);
  if(g->scene_render_pass)vkDestroyRenderPass(g->device,g->scene_render_pass,nullptr);
  g->scene_pipeline=VK_NULL_HANDLE;
  g->scene_render_pass=VK_NULL_HANDLE;
  g->scene_usable=false;
}
void clear_scene_allocations(plt_android_gpu* g){
  for(auto& b:g->scene_buffer){
    if(b.mapped && b.memory)vkUnmapMemory(g->device,b.memory);
    if(b.buffer)vkDestroyBuffer(g->device,b.buffer,nullptr);
    if(b.memory)vkFreeMemory(g->device,b.memory,nullptr);
    b={};
  }
  if(g->scene_descriptor_pool)
    vkDestroyDescriptorPool(g->device,g->scene_descriptor_pool,nullptr);
  if(g->scene_pipeline_layout)
    vkDestroyPipelineLayout(g->device,g->scene_pipeline_layout,nullptr);
  if(g->scene_set_layout)
    vkDestroyDescriptorSetLayout(g->device,g->scene_set_layout,nullptr);
  g->scene_descriptor_pool=VK_NULL_HANDLE;
  g->scene_pipeline_layout=VK_NULL_HANDLE;
  g->scene_set_layout=VK_NULL_HANDLE;
}
void clear_swap(plt_android_gpu* g) {
  clear_scene_targets(g);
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
/* Bounded persistent graphics SSBO allocation. If unsupported, the app can
 * request its existing pixel path. An invalid or partial allocation is freed
 * during normal teardown, never exposed to a queue. */
bool allocate_scene_buffer(plt_android_gpu* g,plt_android_gpu::SceneBuffer& b){
  VkBufferCreateInfo info{};info.sType=VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
  info.size=sizeof(plt_scene_instance)*512u;
  info.usage=VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
  info.sharingMode=VK_SHARING_MODE_EXCLUSIVE;
  if(vkCreateBuffer(g->device,&info,nullptr,&b.buffer)!=VK_SUCCESS)return false;
  VkMemoryRequirements req{};
  vkGetBufferMemoryRequirements(g->device,b.buffer,&req);
  VkPhysicalDeviceMemoryProperties props{};
  vkGetPhysicalDeviceMemoryProperties(g->physical,&props);
  uint32_t type=UINT32_MAX;
  for(uint32_t i=0;i<props.memoryTypeCount;++i){
    constexpr auto flags=VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|
                         VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
    if((req.memoryTypeBits&(1u<<i)) &&
       (props.memoryTypes[i].propertyFlags&flags)==flags){type=i;break;}
  }
  if(type==UINT32_MAX)return false;
  VkMemoryAllocateInfo alloc{};alloc.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
  alloc.allocationSize=req.size;alloc.memoryTypeIndex=type;
  if(vkAllocateMemory(g->device,&alloc,nullptr,&b.memory)!=VK_SUCCESS)return false;
  if(vkBindBufferMemory(g->device,b.buffer,b.memory,0)!=VK_SUCCESS)return false;
  if(vkMapMemory(g->device,b.memory,0,info.size,0,&b.mapped)!=VK_SUCCESS)return false;
  return true;
}
bool setup_scene_allocations(plt_android_gpu* g){
  VkPhysicalDeviceProperties props{};
  vkGetPhysicalDeviceProperties(g->physical,&props);
  if(props.limits.maxPerStageDescriptorStorageBuffers<1 ||
     props.limits.maxDescriptorSetStorageBuffers<1)return false;
  VkDescriptorSetLayoutBinding binding{};
  binding.binding=0;binding.descriptorType=VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
  binding.descriptorCount=1;
  binding.stageFlags=VK_SHADER_STAGE_VERTEX_BIT|VK_SHADER_STAGE_FRAGMENT_BIT;
  VkDescriptorSetLayoutCreateInfo layout{};
  layout.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
  layout.bindingCount=1;layout.pBindings=&binding;
  if(vkCreateDescriptorSetLayout(g->device,&layout,nullptr,
                                  &g->scene_set_layout)!=VK_SUCCESS)return false;
  VkPushConstantRange pc{};pc.stageFlags=VK_SHADER_STAGE_VERTEX_BIT;
  pc.offset=0;pc.size=sizeof(float)*2;
  VkPipelineLayoutCreateInfo pl{};
  pl.sType=VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
  pl.setLayoutCount=1;pl.pSetLayouts=&g->scene_set_layout;
  pl.pushConstantRangeCount=1;pl.pPushConstantRanges=&pc;
  if(vkCreatePipelineLayout(g->device,&pl,nullptr,
                             &g->scene_pipeline_layout)!=VK_SUCCESS)return false;
  VkDescriptorPoolSize size{};
  size.type=VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;size.descriptorCount=2;
  VkDescriptorPoolCreateInfo pool{};
  pool.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO;
  pool.maxSets=2;pool.poolSizeCount=1;pool.pPoolSizes=&size;
  if(vkCreateDescriptorPool(g->device,&pool,nullptr,
                             &g->scene_descriptor_pool)!=VK_SUCCESS)return false;
  VkDescriptorSetLayout layouts[2]={g->scene_set_layout,g->scene_set_layout};
  VkDescriptorSetAllocateInfo ai{};
  ai.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO;
  ai.descriptorPool=g->scene_descriptor_pool;
  ai.descriptorSetCount=2;ai.pSetLayouts=layouts;
  if(vkAllocateDescriptorSets(g->device,&ai,g->scene_sets)!=VK_SUCCESS)return false;
  for(uint32_t i=0;i<2;++i){
    if(!allocate_scene_buffer(g,g->scene_buffer[i]))return false;
    VkDescriptorBufferInfo bi{};
    bi.buffer=g->scene_buffer[i].buffer;
    bi.range=sizeof(plt_scene_instance)*512u;
    VkWriteDescriptorSet write{};
    write.sType=VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
    write.dstSet=g->scene_sets[i];
    write.dstBinding=0;
    write.descriptorType=VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
    write.descriptorCount=1;write.pBufferInfo=&bi;
    vkUpdateDescriptorSets(g->device,1,&write,0,nullptr);
  }
  return true;
}
bool setup_scene_targets(plt_android_gpu* g){
  VkRenderPassCreateInfo pass{};
  pass.sType=VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
  VkAttachmentDescription color{};
  color.format=g->format;color.samples=VK_SAMPLE_COUNT_1_BIT;
  color.loadOp=VK_ATTACHMENT_LOAD_OP_CLEAR;
  color.storeOp=VK_ATTACHMENT_STORE_OP_STORE;
  color.stencilLoadOp=VK_ATTACHMENT_LOAD_OP_DONT_CARE;
  color.stencilStoreOp=VK_ATTACHMENT_STORE_OP_DONT_CARE;
  color.initialLayout=VK_IMAGE_LAYOUT_UNDEFINED;
  color.finalLayout=VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
  VkAttachmentReference target{};
  target.attachment=0;target.layout=VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
  VkSubpassDescription subpass{};
  subpass.pipelineBindPoint=VK_PIPELINE_BIND_POINT_GRAPHICS;
  subpass.colorAttachmentCount=1;subpass.pColorAttachments=&target;
  VkSubpassDependency dependency{};
  dependency.srcSubpass=VK_SUBPASS_EXTERNAL;dependency.dstSubpass=0;
  dependency.srcStageMask=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
  dependency.dstStageMask=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
  dependency.dstAccessMask=VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
  pass.attachmentCount=1;pass.pAttachments=&color;
  pass.subpassCount=1;pass.pSubpasses=&subpass;
  pass.dependencyCount=1;pass.pDependencies=&dependency;
  if(vkCreateRenderPass(g->device,&pass,nullptr,
                        &g->scene_render_pass)!=VK_SUCCESS)return false;
  VkShaderModuleCreateInfo module{};
  module.sType=VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
  module.codeSize=sizeof(postlain_scene_spirv::vertex);
  module.pCode=postlain_scene_spirv::vertex;
  VkShaderModule vert=VK_NULL_HANDLE,frag=VK_NULL_HANDLE;
  if(vkCreateShaderModule(g->device,&module,nullptr,&vert)!=VK_SUCCESS)return false;
  module.codeSize=sizeof(postlain_scene_spirv::fragment);
  module.pCode=postlain_scene_spirv::fragment;
  if(vkCreateShaderModule(g->device,&module,nullptr,&frag)!=VK_SUCCESS){
    vkDestroyShaderModule(g->device,vert,nullptr);return false;
  }
  VkPipelineShaderStageCreateInfo stages[2]{};
  stages[0].sType=VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
  stages[0].stage=VK_SHADER_STAGE_VERTEX_BIT;
  stages[0].module=vert;stages[0].pName="main";
  stages[1].sType=VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
  stages[1].stage=VK_SHADER_STAGE_FRAGMENT_BIT;
  stages[1].module=frag;stages[1].pName="main";
  VkPipelineVertexInputStateCreateInfo vertex{};
  vertex.sType=VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO;
  VkPipelineInputAssemblyStateCreateInfo assembly{};
  assembly.sType=VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO;
  assembly.topology=VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
  VkPipelineViewportStateCreateInfo vp{};
  vp.sType=VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO;
  vp.viewportCount=1;vp.scissorCount=1;
  VkPipelineRasterizationStateCreateInfo raster{};
  raster.sType=VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO;
  raster.polygonMode=VK_POLYGON_MODE_FILL;
  raster.lineWidth=1.f;
  raster.cullMode=VK_CULL_MODE_NONE;
  raster.frontFace=VK_FRONT_FACE_COUNTER_CLOCKWISE;
  VkPipelineMultisampleStateCreateInfo samples{};
  samples.sType=VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO;
  samples.rasterizationSamples=VK_SAMPLE_COUNT_1_BIT;
  VkPipelineColorBlendAttachmentState blend{};
  blend.blendEnable=VK_TRUE;
  blend.srcColorBlendFactor=VK_BLEND_FACTOR_SRC_ALPHA;
  blend.dstColorBlendFactor=VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
  blend.colorBlendOp=VK_BLEND_OP_ADD;
  blend.srcAlphaBlendFactor=VK_BLEND_FACTOR_ONE;
  blend.dstAlphaBlendFactor=VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
  blend.alphaBlendOp=VK_BLEND_OP_ADD;
  blend.colorWriteMask=VK_COLOR_COMPONENT_R_BIT|VK_COLOR_COMPONENT_G_BIT|
                       VK_COLOR_COMPONENT_B_BIT|VK_COLOR_COMPONENT_A_BIT;
  VkPipelineColorBlendStateCreateInfo bs{};
  bs.sType=VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO;
  bs.attachmentCount=1;bs.pAttachments=&blend;
  VkDynamicState dynamics[]={VK_DYNAMIC_STATE_VIEWPORT,VK_DYNAMIC_STATE_SCISSOR};
  VkPipelineDynamicStateCreateInfo dynamic{};
  dynamic.sType=VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO;
  dynamic.dynamicStateCount=2;dynamic.pDynamicStates=dynamics;
  VkGraphicsPipelineCreateInfo pipe{};
  pipe.sType=VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
  pipe.stageCount=2;pipe.pStages=stages;
  pipe.pVertexInputState=&vertex;pipe.pInputAssemblyState=&assembly;
  pipe.pViewportState=&vp;pipe.pRasterizationState=&raster;
  pipe.pMultisampleState=&samples;pipe.pColorBlendState=&bs;
  pipe.pDynamicState=&dynamic;
  pipe.layout=g->scene_pipeline_layout;
  pipe.renderPass=g->scene_render_pass;pipe.subpass=0;
  const VkResult compiled=vkCreateGraphicsPipelines(g->device,g->pipeline_cache,
                                                    1,&pipe,nullptr,&g->scene_pipeline);
  vkDestroyShaderModule(g->device,frag,nullptr);
  vkDestroyShaderModule(g->device,vert,nullptr);
  if(compiled!=VK_SUCCESS)return false;
  g->scene_views.resize(g->images.size(),VK_NULL_HANDLE);
  g->scene_framebuffers.resize(g->images.size(),VK_NULL_HANDLE);
  for(size_t i=0;i<g->images.size();++i){
    VkImageViewCreateInfo view{};
    view.sType=VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
    view.image=g->images[i];
    view.viewType=VK_IMAGE_VIEW_TYPE_2D;
    view.format=g->format;
    view.subresourceRange.aspectMask=VK_IMAGE_ASPECT_COLOR_BIT;
    view.subresourceRange.levelCount=1;
    view.subresourceRange.layerCount=1;
    if(vkCreateImageView(g->device,&view,nullptr,
                         &g->scene_views[i])!=VK_SUCCESS)return false;
    VkFramebufferCreateInfo fb{};
    fb.sType=VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
    fb.renderPass=g->scene_render_pass;
    fb.attachmentCount=1;fb.pAttachments=&g->scene_views[i];
    fb.width=g->extent.width;fb.height=g->extent.height;fb.layers=1;
    if(vkCreateFramebuffer(g->device,&fb,nullptr,
                            &g->scene_framebuffers[i])!=VK_SUCCESS)return false;
  }
  g->scene_usable=true;return true;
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
    clear_scene_allocations(g);
    if(g->timestamp_pool)vkDestroyQueryPool(g->device,g->timestamp_pool,nullptr);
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
  const bool graphics_supported=
    (caps.supportedUsageFlags&VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT)!=0;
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
  cfg.imageUsage=VK_IMAGE_USAGE_TRANSFER_DST_BIT|
                 (graphics_supported?VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT:0u);
  cfg.imageSharingMode=VK_SHARING_MODE_EXCLUSIVE;
  cfg.preTransform=caps.currentTransform;cfg.compositeAlpha=alpha;
  cfg.presentMode=mode;cfg.clipped=VK_TRUE;
  cfg.oldSwapchain=g->swap; /* Vulkan-defined safe resize: retire old only after successful create */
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
  if(graphics_supported && g->scene_set_layout && g->scene_buffer[0].mapped &&
     g->scene_buffer[1].mapped){
    if(!setup_scene_targets(g))clear_scene_targets(g);
  }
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
  VkPhysicalDeviceProperties props{};
  vkGetPhysicalDeviceProperties(g->physical,&props);
  g->timestamp_period=props.limits.timestampPeriod;
  uint32_t families=0;
  vkGetPhysicalDeviceQueueFamilyProperties(g->physical,&families,nullptr);
  std::vector<VkQueueFamilyProperties> queue_props(families);
  vkGetPhysicalDeviceQueueFamilyProperties(g->physical,&families,queue_props.data());
  if(g->queue_family<queue_props.size() &&
     queue_props[g->queue_family].timestampValidBits>0 &&
     g->timestamp_period>0.f){
    VkQueryPoolCreateInfo query{};
    query.sType=VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO;
    query.queryType=VK_QUERY_TYPE_TIMESTAMP;
    query.queryCount=4;
    if(vkCreateQueryPool(g->device,&query,nullptr,&g->timestamp_pool)==VK_SUCCESS)
      g->timestamp_bits=queue_props[g->queue_family].timestampValidBits;
  }
  if(!setup_scene_allocations(g)) {
    clear_scene_allocations(g);
    /* Pixel upload remains available even on restricted Vulkan drivers. */
  }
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
plf_status record_scene(plt_android_gpu* g,uint32_t image,
                        const plt_scene_frame* scene){
  if(!g->scene_usable || !g->scene_pipeline ||
     image>=g->scene_framebuffers.size())return PLF_NOT_FOUND;
  VkCommandBuffer cmd=g->commands[image];
  if(vkResetCommandBuffer(cmd,0)!=VK_SUCCESS)return PLF_INVALID_STATE;
  VkCommandBufferBeginInfo begin{};
  begin.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
  begin.flags=VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
  if(vkBeginCommandBuffer(cmd,&begin)!=VK_SUCCESS)return PLF_INVALID_STATE;
  if(g->timestamp_pool){
    const uint32_t offset=2*g->slot;
    vkCmdResetQueryPool(cmd,g->timestamp_pool,offset,2);
    vkCmdWriteTimestamp(cmd,VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                        g->timestamp_pool,offset);
  }
  const uint32_t rgba=scene->background_rgba;
  VkClearValue clear{};
  clear.color.float32[0]=static_cast<float>((rgba>>24)&255u)/255.f;
  clear.color.float32[1]=static_cast<float>((rgba>>16)&255u)/255.f;
  clear.color.float32[2]=static_cast<float>((rgba>>8)&255u)/255.f;
  clear.color.float32[3]=static_cast<float>(rgba&255u)/255.f;
  VkRenderPassBeginInfo pass{};
  pass.sType=VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO;
  pass.renderPass=g->scene_render_pass;
  pass.framebuffer=g->scene_framebuffers[image];
  pass.renderArea.extent=g->extent;
  pass.clearValueCount=1;pass.pClearValues=&clear;
  vkCmdBeginRenderPass(cmd,&pass,VK_SUBPASS_CONTENTS_INLINE);
  VkViewport viewport{};
  viewport.width=static_cast<float>(g->extent.width);
  viewport.height=static_cast<float>(g->extent.height);
  viewport.maxDepth=1.f;
  vkCmdSetViewport(cmd,0,1,&viewport);
  VkRect2D scissor{};scissor.extent=g->extent;
  vkCmdSetScissor(cmd,0,1,&scissor);
  vkCmdBindPipeline(cmd,VK_PIPELINE_BIND_POINT_GRAPHICS,g->scene_pipeline);
  vkCmdBindDescriptorSets(cmd,VK_PIPELINE_BIND_POINT_GRAPHICS,
                          g->scene_pipeline_layout,0,1,
                          &g->scene_sets[g->slot],0,nullptr);
  const float size[2]={static_cast<float>(g->extent.width),
                       static_cast<float>(g->extent.height)};
  vkCmdPushConstants(cmd,g->scene_pipeline_layout,VK_SHADER_STAGE_VERTEX_BIT,
                     0,sizeof(size),size);
  if(scene->instance_count)vkCmdDraw(cmd,6,scene->instance_count,0,0);
  vkCmdEndRenderPass(cmd);
  if(g->timestamp_pool)
    vkCmdWriteTimestamp(cmd,VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
                        g->timestamp_pool,2*g->slot+1);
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
                        const uint8_t* pixels,uint32_t width,uint32_t height,uint32_t stride,
                        const plt_scene_frame* scene) {
  if(!g || !g->swap)return PLF_INVALID_STATE;
  if(g->recreate_pending) {
    const auto r=rebuild(g);
    if(r!=PLF_OK)return r;
  }
  if(scene && !g->scene_usable)return PLF_NOT_FOUND;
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
  if(g->timestamp_pool && g->timestamp_pending[g->slot]){
    const uint32_t offset=2*g->slot;
    uint64_t ticks[2]{};
    const auto query=vkGetQueryPoolResults(g->device,g->timestamp_pool,
      offset,2,sizeof(ticks),ticks,sizeof(uint64_t),VK_QUERY_RESULT_64_BIT);
    if(query==VK_SUCCESS){
      const uint32_t bits=g->timestamp_bits;
      const uint64_t mask=bits>=64?UINT64_MAX:((1ull<<bits)-1ull);
      const uint64_t delta=(ticks[1]-ticks[0])&mask;
      const double elapsed=static_cast<double>(delta)*g->timestamp_period;
      if(elapsed>0 && elapsed<1e10){
        g->last_gpu_ns=static_cast<uint64_t>(elapsed);
        g->gpu_durations[g->gpu_sample_cursor]=g->last_gpu_ns;
        g->gpu_sample_cursor=(g->gpu_sample_cursor+1)%g->gpu_durations.size();
        if(g->gpu_sample_count<g->gpu_durations.size())++g->gpu_sample_count;
      }
    }
    g->timestamp_pending[g->slot]=false;
  }
  if(scene){
    if(!g->scene_buffer[g->slot].mapped)return PLF_NOT_FOUND;
    auto* dst=static_cast<plt_scene_instance*>(g->scene_buffer[g->slot].mapped);
    const float scale_x=static_cast<float>(g->extent.width)/scene->width;
    const float scale_y=static_cast<float>(g->extent.height)/scene->height;
    for(uint32_t i=0;i<scene->instance_count;++i){
      dst[i]=scene->instances[i];
      dst[i].rect[0]*=scale_x;dst[i].rect[1]*=scale_y;
      dst[i].rect[2]*=scale_x;dst[i].rect[3]*=scale_y;
      dst[i].clip[0]*=scale_x;dst[i].clip[1]*=scale_y;
      dst[i].clip[2]*=scale_x;dst[i].clip[3]*=scale_y;
      dst[i].effects[0]*=std::min(scale_x,scale_y);
    }
  }
  uint32_t image=0;
  VkResult acquire=vkAcquireNextImageKHR(g->device,g->swap,1000000000ULL,
                                         slot.acquired,VK_NULL_HANDLE,&image);
  if(acquire==VK_ERROR_OUT_OF_DATE_KHR) {
    const auto status=rebuild(g);
    if(status!=PLF_OK)return status;
    if(scene && !g->scene_usable)return PLF_NOT_FOUND;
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
  /* Binary render-finished semaphore belongs to a swapchain image and is
   * only reused after that image is reacquired. The slot fence protects
   * the acquired semaphore and mapped scene SSBO. No queue-wide idle here. */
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
  const auto recorded=scene?record_scene(g,image,scene):draw(g,image,rgba,upload);
  if(recorded!=PLF_OK) {
    /* Do not attempt another acquire on a signalled, unused binary semaphore.
     * Caller detaches/reattaches on this unrecoverable WSI command failure. */
    return PLF_INVALID_STATE;
  }
  if(vkResetFences(g->device,1,&slot.fence)!=VK_SUCCESS)return PLF_INVALID_STATE;
  const VkPipelineStageFlags stage=scene?VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT:
                                        VK_PIPELINE_STAGE_TRANSFER_BIT;
  VkSubmitInfo submit{};
  submit.sType=VK_STRUCTURE_TYPE_SUBMIT_INFO;
  submit.waitSemaphoreCount=1;submit.pWaitSemaphores=&slot.acquired;
  submit.pWaitDstStageMask=&stage;submit.commandBufferCount=1;
  submit.pCommandBuffers=&g->commands[image];
  submit.signalSemaphoreCount=1;submit.pSignalSemaphores=&g->render_finished[image];
  const auto queued=vkQueueSubmit(g->queue,1,&submit,slot.fence);
  if(queued!=VK_SUCCESS){
    /* A failed submit leaves a nonsignaled fence and acquired image.
     * The app must explicitly detach/reattach; do not claim recovery. */
    return PLF_INVALID_STATE;
  }
  g->image_inflight[image]=slot.fence;g->initialized[image]=1;
  g->timestamp_pending[g->slot]=scene && g->timestamp_pool;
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
  return present_impl(g,rgba,nullptr,0,0,0,nullptr);
}
plf_status plt_android_gpu_present_pixels(plt_android_gpu* g,
  const uint8_t* pixels,uint32_t width,uint32_t height,uint32_t stride) {
  if(!g || !pixels || !width || !height ||
     static_cast<uint64_t>(width)*4u>stride)return PLF_INVALID_ARGUMENT;
  const float black[4]={0,0,0,1};
  return present_impl(g,black,pixels,width,height,stride,nullptr);
}
plf_status plt_android_gpu_timing(plt_android_gpu* g,plt_gpu_timing* out){
  if(!g || !out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  plt_gpu_timing result{};
  result.struct_size=sizeof(result);
  result.supported=g->timestamp_pool?1u:0u;
  result.valid_bits=g->timestamp_bits;
  result.last_ns=g->last_gpu_ns;
  result.samples=g->gpu_sample_count;
  if(g->gpu_sample_count){
    auto values=g->gpu_durations;
    std::sort(values.begin(),values.begin()+g->gpu_sample_count);
    const size_t rank=(static_cast<size_t>(95)*g->gpu_sample_count+99)/100;
    result.p95_ns=values[std::min<size_t>(g->gpu_sample_count-1,rank-1)];
  }
  *out=result;return PLF_OK;
}
plf_status plt_android_gpu_scene_supported(plt_android_gpu* g,uint32_t* supported){
  if(!g || !supported)return PLF_INVALID_ARGUMENT;
  *supported=g->scene_usable?1u:0u;
  return PLF_OK;
}
plf_status plt_android_gpu_present_scene(plt_android_gpu* g,
                                          const plt_scene_frame* scene){
  if(!g || !scene || scene->struct_size!=sizeof(*scene) ||
     scene->reserved || !scene->width || !scene->height ||
     scene->width>8192 || scene->height>8192 ||
     scene->instance_count>512 ||
     (scene->instance_count && !scene->instances))return PLF_INVALID_ARGUMENT;
  for(uint32_t i=0;i<scene->instance_count;++i){
    const auto& item=scene->instances[i];
    const float* arrays[5]={item.rect,item.clip,item.color_start,
                            item.color_end,item.effects};
    for(const float* values:arrays)
      for(uint32_t j=0;j<4;++j)
        if(!std::isfinite(values[j]))return PLF_INVALID_ARGUMENT;
    if(item.rect[2]<0 || item.rect[3]<0 ||
       item.effects[1]<0 || item.effects[1]>1.f)return PLF_INVALID_ARGUMENT;
  }
  if(!g->scene_usable)return PLF_NOT_FOUND;
  const float empty[4]={0,0,0,1};
  const auto status=present_impl(g,empty,nullptr,0,0,0,scene);
  if(status==PLF_OK)++g->scene_frames;
  return status;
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
