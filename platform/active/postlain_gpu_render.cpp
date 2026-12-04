#include "platform/active/postlain_active_intelligence.h"
#include <cstdint>
#ifdef __ANDROID__
#include "platform/active/shaders/postlain_render_spirv.h"
#include <vulkan/vulkan.h>
#include <time.h>
#endif

#ifdef __ANDROID__
namespace {
uint64_t render_now_ns(){
    timespec t{};
    if(clock_gettime(CLOCK_MONOTONIC,&t)!=0)return 0;
    return static_cast<uint64_t>(t.tv_sec)*1000000000ULL+
           static_cast<uint64_t>(t.tv_nsec);
}
uint32_t render_memory_type(VkPhysicalDevice gpu,uint32_t bits,
                            VkMemoryPropertyFlags required){
    VkPhysicalDeviceMemoryProperties properties{};
    vkGetPhysicalDeviceMemoryProperties(gpu,&properties);
    for(uint32_t i=0;i<properties.memoryTypeCount;++i)
        if((bits&(1u<<i)) &&
           (properties.memoryTypes[i].propertyFlags&required)==required)return i;
    return UINT32_MAX;
}
bool expected_channel(uint8_t actual,uint8_t wanted){
    return actual>=wanted-1U && actual<=wanted+1U;
}
}
#endif

extern "C" plf_status plp_gpu_render_android(uint32_t mode,plp_gpu_render_probe* out){
    if(!out || out->struct_size!=sizeof(*out) || mode>PLP_GPU_RENDER_RUN)
        return PLF_INVALID_ARGUMENT;
#ifdef __ANDROID__
    static_assert(postlain_render_spirv::vertex[0]==0x07230203U);
    static_assert(postlain_render_spirv::fragment[0]==0x07230203U);
    plp_gpu_render_probe result{};
    result.struct_size=sizeof(result);
    constexpr uint32_t width=64,height=64;
    constexpr VkDeviceSize bytes=static_cast<VkDeviceSize>(width)*height*4U;
    VkApplicationInfo app{};
    app.sType=VK_STRUCTURE_TYPE_APPLICATION_INFO;
    app.pApplicationName="POSTLAIN offscreen graphics verification";
    app.apiVersion=VK_API_VERSION_1_0;
    VkInstanceCreateInfo instance_info{};
    instance_info.sType=VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    instance_info.pApplicationInfo=&app;
    VkInstance instance=VK_NULL_HANDLE;
    if(vkCreateInstance(&instance_info,nullptr,&instance)!=VK_SUCCESS)
        return PLF_NOT_FOUND;
    VkDevice device=VK_NULL_HANDLE;
    VkImage image=VK_NULL_HANDLE;
    VkDeviceMemory image_memory=VK_NULL_HANDLE;
    VkImageView image_view=VK_NULL_HANDLE;
    VkBuffer readback=VK_NULL_HANDLE;
    VkDeviceMemory readback_memory=VK_NULL_HANDLE;
    VkRenderPass render_pass=VK_NULL_HANDLE;
    VkFramebuffer framebuffer=VK_NULL_HANDLE;
    VkShaderModule vertex=VK_NULL_HANDLE,fragment=VK_NULL_HANDLE;
    VkPipelineLayout layout=VK_NULL_HANDLE;
    VkPipeline pipeline=VK_NULL_HANDLE;
    VkCommandPool command_pool=VK_NULL_HANDLE;
    VkFence fence=VK_NULL_HANDLE;
    bool submitted=false;
    plf_status status=PLF_NOT_FOUND;
    do {
        uint32_t count=0;
        if(vkEnumeratePhysicalDevices(instance,&count,nullptr)!=VK_SUCCESS ||
           !count || count>16)break;
        VkPhysicalDevice devices[16]{};
        if(vkEnumeratePhysicalDevices(instance,&count,devices)!=VK_SUCCESS ||
           !count)break;
        VkPhysicalDevice gpu=devices[0];
        result.device_seen=1;
        VkPhysicalDeviceProperties properties{};
        vkGetPhysicalDeviceProperties(gpu,&properties);
        VkFormatProperties format{};
        vkGetPhysicalDeviceFormatProperties(gpu,VK_FORMAT_R8G8B8A8_UNORM,&format);
        uint32_t queue_count=0;
        vkGetPhysicalDeviceQueueFamilyProperties(gpu,&queue_count,nullptr);
        if(!queue_count || queue_count>64) {
            status=PLF_OK;break;
        }
        VkQueueFamilyProperties families[64]{};
        vkGetPhysicalDeviceQueueFamilyProperties(gpu,&queue_count,families);
        uint32_t queue_family=UINT32_MAX;
        for(uint32_t i=0;i<queue_count;++i)
            if(families[i].queueCount &&
               (families[i].queueFlags&VK_QUEUE_GRAPHICS_BIT)) {
                queue_family=i;break;
            }
        if(queue_family==UINT32_MAX ||
           !(format.optimalTilingFeatures&VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT) ||
           properties.limits.maxFramebufferWidth<width ||
           properties.limits.maxFramebufferHeight<height ||
           properties.limits.maxImageDimension2D<width) {
            status=PLF_OK;break;
        }
        result.graphics_supported=1;
        result.width=width;result.height=height;
        result.color_format=static_cast<uint32_t>(VK_FORMAT_R8G8B8A8_UNORM);
        if(mode==PLP_GPU_RENDER_QUERY_ONLY) {
            status=PLF_OK;break;
        }
        float priority=1.0f;
        VkDeviceQueueCreateInfo queue_info{};
        queue_info.sType=VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
        queue_info.queueFamilyIndex=queue_family;
        queue_info.queueCount=1;
        queue_info.pQueuePriorities=&priority;
        VkDeviceCreateInfo device_info{};
        device_info.sType=VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
        device_info.queueCreateInfoCount=1;
        device_info.pQueueCreateInfos=&queue_info;
        if(vkCreateDevice(gpu,&device_info,nullptr,&device)!=VK_SUCCESS)break;
        VkQueue queue=VK_NULL_HANDLE;
        vkGetDeviceQueue(device,queue_family,0,&queue);
        if(!queue)break;

        VkImageCreateInfo image_info{};
        image_info.sType=VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
        image_info.imageType=VK_IMAGE_TYPE_2D;
        image_info.format=VK_FORMAT_R8G8B8A8_UNORM;
        image_info.extent={width,height,1};
        image_info.mipLevels=1;image_info.arrayLayers=1;
        image_info.samples=VK_SAMPLE_COUNT_1_BIT;
        image_info.tiling=VK_IMAGE_TILING_OPTIMAL;
        image_info.usage=VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT|
                         VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
        image_info.sharingMode=VK_SHARING_MODE_EXCLUSIVE;
        image_info.initialLayout=VK_IMAGE_LAYOUT_UNDEFINED;
        if(vkCreateImage(device,&image_info,nullptr,&image)!=VK_SUCCESS)break;
        VkMemoryRequirements image_req{};
        vkGetImageMemoryRequirements(device,image,&image_req);
        uint32_t image_type=render_memory_type(gpu,image_req.memoryTypeBits,
                                               VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
        if(image_type==UINT32_MAX)
            image_type=render_memory_type(gpu,image_req.memoryTypeBits,0);
        if(image_type==UINT32_MAX)break;
        VkMemoryAllocateInfo image_alloc{};
        image_alloc.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
        image_alloc.allocationSize=image_req.size;
        image_alloc.memoryTypeIndex=image_type;
        if(vkAllocateMemory(device,&image_alloc,nullptr,&image_memory)!=VK_SUCCESS)
            break;
        if(vkBindImageMemory(device,image,image_memory,0)!=VK_SUCCESS)break;
        VkImageViewCreateInfo view_info{};
        view_info.sType=VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
        view_info.image=image;
        view_info.viewType=VK_IMAGE_VIEW_TYPE_2D;
        view_info.format=VK_FORMAT_R8G8B8A8_UNORM;
        view_info.subresourceRange.aspectMask=VK_IMAGE_ASPECT_COLOR_BIT;
        view_info.subresourceRange.levelCount=1;
        view_info.subresourceRange.layerCount=1;
        if(vkCreateImageView(device,&view_info,nullptr,&image_view)!=VK_SUCCESS)
            break;

        VkBufferCreateInfo buffer_info{};
        buffer_info.sType=VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
        buffer_info.size=bytes;
        buffer_info.usage=VK_BUFFER_USAGE_TRANSFER_DST_BIT;
        buffer_info.sharingMode=VK_SHARING_MODE_EXCLUSIVE;
        if(vkCreateBuffer(device,&buffer_info,nullptr,&readback)!=VK_SUCCESS)break;
        VkMemoryRequirements readback_req{};
        vkGetBufferMemoryRequirements(device,readback,&readback_req);
        const uint32_t staging_type=render_memory_type(
            gpu,readback_req.memoryTypeBits,
            VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
        if(staging_type==UINT32_MAX)break;
        VkMemoryAllocateInfo staging_alloc{};
        staging_alloc.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
        staging_alloc.allocationSize=readback_req.size;
        staging_alloc.memoryTypeIndex=staging_type;
        if(vkAllocateMemory(device,&staging_alloc,nullptr,&readback_memory)!=VK_SUCCESS)
            break;
        if(vkBindBufferMemory(device,readback,readback_memory,0)!=VK_SUCCESS)break;

        VkAttachmentDescription color{};
        color.format=VK_FORMAT_R8G8B8A8_UNORM;
        color.samples=VK_SAMPLE_COUNT_1_BIT;
        color.loadOp=VK_ATTACHMENT_LOAD_OP_CLEAR;
        color.storeOp=VK_ATTACHMENT_STORE_OP_STORE;
        color.stencilLoadOp=VK_ATTACHMENT_LOAD_OP_DONT_CARE;
        color.stencilStoreOp=VK_ATTACHMENT_STORE_OP_DONT_CARE;
        color.initialLayout=VK_IMAGE_LAYOUT_UNDEFINED;
        color.finalLayout=VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
        VkAttachmentReference reference{};
        reference.attachment=0;
        reference.layout=VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
        VkSubpassDescription subpass{};
        subpass.pipelineBindPoint=VK_PIPELINE_BIND_POINT_GRAPHICS;
        subpass.colorAttachmentCount=1;
        subpass.pColorAttachments=&reference;
        VkSubpassDependency deps[2]{};
        deps[0].srcSubpass=VK_SUBPASS_EXTERNAL;
        deps[0].dstSubpass=0;
        deps[0].srcStageMask=VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT;
        deps[0].dstStageMask=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        deps[0].dstAccessMask=VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        deps[1].srcSubpass=0;
        deps[1].dstSubpass=VK_SUBPASS_EXTERNAL;
        deps[1].srcStageMask=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        deps[1].dstStageMask=VK_PIPELINE_STAGE_TRANSFER_BIT;
        deps[1].srcAccessMask=VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        deps[1].dstAccessMask=VK_ACCESS_TRANSFER_READ_BIT;
        VkRenderPassCreateInfo pass_info{};
        pass_info.sType=VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
        pass_info.attachmentCount=1;
        pass_info.pAttachments=&color;
        pass_info.subpassCount=1;pass_info.pSubpasses=&subpass;
        pass_info.dependencyCount=2;pass_info.pDependencies=deps;
        if(vkCreateRenderPass(device,&pass_info,nullptr,&render_pass)!=VK_SUCCESS)
            break;
        VkFramebufferCreateInfo framebuffer_info{};
        framebuffer_info.sType=VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
        framebuffer_info.renderPass=render_pass;
        framebuffer_info.attachmentCount=1;
        framebuffer_info.pAttachments=&image_view;
        framebuffer_info.width=width;
        framebuffer_info.height=height;
        framebuffer_info.layers=1;
        if(vkCreateFramebuffer(device,&framebuffer_info,nullptr,&framebuffer)!=VK_SUCCESS)
            break;

        auto make_shader=[&](const uint32_t* words,size_t word_count,
                             VkShaderModule* out_module)->bool{
            VkShaderModuleCreateInfo info{};
            info.sType=VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
            info.codeSize=word_count*sizeof(uint32_t);
            info.pCode=words;
            return vkCreateShaderModule(device,&info,nullptr,out_module)==VK_SUCCESS;
        };
        if(!make_shader(postlain_render_spirv::vertex,
                        postlain_render_spirv::vertex_word_count,&vertex) ||
           !make_shader(postlain_render_spirv::fragment,
                        postlain_render_spirv::fragment_word_count,&fragment))break;
        VkPipelineLayoutCreateInfo pipeline_layout_info{};
        pipeline_layout_info.sType=VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
        if(vkCreatePipelineLayout(device,&pipeline_layout_info,nullptr,&layout)!=VK_SUCCESS)
            break;
        VkPipelineShaderStageCreateInfo stages[2]{};
        stages[0].sType=VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        stages[0].stage=VK_SHADER_STAGE_VERTEX_BIT;
        stages[0].module=vertex;
        stages[0].pName="main";
        stages[1].sType=VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        stages[1].stage=VK_SHADER_STAGE_FRAGMENT_BIT;
        stages[1].module=fragment;
        stages[1].pName="main";
        VkPipelineVertexInputStateCreateInfo vertex_input{};
        vertex_input.sType=VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO;
        VkPipelineInputAssemblyStateCreateInfo assembly{};
        assembly.sType=VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO;
        assembly.topology=VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
        VkViewport viewport{};
        viewport.width=static_cast<float>(width);
        viewport.height=static_cast<float>(height);
        viewport.minDepth=0.0f;viewport.maxDepth=1.0f;
        VkRect2D scissor{};scissor.extent={width,height};
        VkPipelineViewportStateCreateInfo viewport_info{};
        viewport_info.sType=VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO;
        viewport_info.viewportCount=1;viewport_info.pViewports=&viewport;
        viewport_info.scissorCount=1;viewport_info.pScissors=&scissor;
        VkPipelineRasterizationStateCreateInfo raster{};
        raster.sType=VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO;
        raster.polygonMode=VK_POLYGON_MODE_FILL;
        raster.cullMode=VK_CULL_MODE_NONE;
        raster.frontFace=VK_FRONT_FACE_COUNTER_CLOCKWISE;
        raster.lineWidth=1.0f;
        VkPipelineMultisampleStateCreateInfo multisample{};
        multisample.sType=VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO;
        multisample.rasterizationSamples=VK_SAMPLE_COUNT_1_BIT;
        VkPipelineColorBlendAttachmentState blend_attachment{};
        blend_attachment.colorWriteMask=VK_COLOR_COMPONENT_R_BIT|
                                        VK_COLOR_COMPONENT_G_BIT|
                                        VK_COLOR_COMPONENT_B_BIT|
                                        VK_COLOR_COMPONENT_A_BIT;
        VkPipelineColorBlendStateCreateInfo blend{};
        blend.sType=VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO;
        blend.attachmentCount=1;
        blend.pAttachments=&blend_attachment;
        VkGraphicsPipelineCreateInfo graphics{};
        graphics.sType=VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
        graphics.stageCount=2;graphics.pStages=stages;
        graphics.pVertexInputState=&vertex_input;
        graphics.pInputAssemblyState=&assembly;
        graphics.pViewportState=&viewport_info;
        graphics.pRasterizationState=&raster;
        graphics.pMultisampleState=&multisample;
        graphics.pColorBlendState=&blend;
        graphics.layout=layout;
        graphics.renderPass=render_pass;
        graphics.subpass=0;
        if(vkCreateGraphicsPipelines(device,VK_NULL_HANDLE,1,&graphics,nullptr,&pipeline)
           !=VK_SUCCESS)break;
        VkCommandPoolCreateInfo command_info{};
        command_info.sType=VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
        command_info.queueFamilyIndex=queue_family;
        if(vkCreateCommandPool(device,&command_info,nullptr,&command_pool)!=VK_SUCCESS)
            break;
        VkCommandBufferAllocateInfo cb_info{};
        cb_info.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
        cb_info.commandPool=command_pool;
        cb_info.level=VK_COMMAND_BUFFER_LEVEL_PRIMARY;
        cb_info.commandBufferCount=1;
        VkCommandBuffer cmd=VK_NULL_HANDLE;
        if(vkAllocateCommandBuffers(device,&cb_info,&cmd)!=VK_SUCCESS)break;
        VkCommandBufferBeginInfo begin{};
        begin.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
        if(vkBeginCommandBuffer(cmd,&begin)!=VK_SUCCESS)break;
        VkClearValue clear{};
        clear.color.float32[3]=1.0f;
        VkRenderPassBeginInfo render{};
        render.sType=VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO;
        render.renderPass=render_pass;
        render.framebuffer=framebuffer;
        render.renderArea.extent={width,height};
        render.clearValueCount=1;
        render.pClearValues=&clear;
        vkCmdBeginRenderPass(cmd,&render,VK_SUBPASS_CONTENTS_INLINE);
        vkCmdBindPipeline(cmd,VK_PIPELINE_BIND_POINT_GRAPHICS,pipeline);
        vkCmdDraw(cmd,3,1,0,0);
        vkCmdEndRenderPass(cmd);

        VkImageMemoryBarrier image_ready{};
        image_ready.sType=VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
        image_ready.srcAccessMask=VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        image_ready.dstAccessMask=VK_ACCESS_TRANSFER_READ_BIT;
        image_ready.oldLayout=VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
        image_ready.newLayout=VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
        image_ready.srcQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        image_ready.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        image_ready.image=image;
        image_ready.subresourceRange.aspectMask=VK_IMAGE_ASPECT_COLOR_BIT;
        image_ready.subresourceRange.levelCount=1;
        image_ready.subresourceRange.layerCount=1;
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
                             VK_PIPELINE_STAGE_TRANSFER_BIT,0,0,nullptr,0,nullptr,
                             1,&image_ready);
        VkBufferImageCopy copy{};
        copy.imageSubresource.aspectMask=VK_IMAGE_ASPECT_COLOR_BIT;
        copy.imageSubresource.layerCount=1;
        copy.imageExtent={width,height,1};
        vkCmdCopyImageToBuffer(cmd,image,VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                               readback,1,&copy);
        VkBufferMemoryBarrier host_ready{};
        host_ready.sType=VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER;
        host_ready.srcAccessMask=VK_ACCESS_TRANSFER_WRITE_BIT;
        host_ready.dstAccessMask=VK_ACCESS_HOST_READ_BIT;
        host_ready.srcQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        host_ready.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        host_ready.buffer=readback;host_ready.offset=0;host_ready.size=bytes;
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_TRANSFER_BIT,
                             VK_PIPELINE_STAGE_HOST_BIT,0,0,nullptr,
                             1,&host_ready,0,nullptr);
        if(vkEndCommandBuffer(cmd)!=VK_SUCCESS)break;
        VkFenceCreateInfo fence_info{};
        fence_info.sType=VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
        if(vkCreateFence(device,&fence_info,nullptr,&fence)!=VK_SUCCESS)break;
        VkSubmitInfo submit{};
        submit.sType=VK_STRUCTURE_TYPE_SUBMIT_INFO;
        submit.commandBufferCount=1;submit.pCommandBuffers=&cmd;
        const uint64_t started=render_now_ns();
        if(!started || vkQueueSubmit(queue,1,&submit,fence)!=VK_SUCCESS)break;
        submitted=true;
        const VkResult waited=vkWaitForFences(device,1,&fence,VK_TRUE,2000000000ULL);
        const uint64_t finished=render_now_ns();
        if(waited!=VK_SUCCESS || finished<started)break;
        result.fence_wall_ns=finished-started;
        submitted=false;
        void* mapped=nullptr;
        if(vkMapMemory(device,readback_memory,0,bytes,0,&mapped)!=VK_SUCCESS)
            break;
        const auto* pixels=static_cast<const uint8_t*>(mapped);
        bool pixels_correct=true;
        for(size_t i=0;i<static_cast<size_t>(width)*height;++i) {
            const size_t j=i*4;
            if(!expected_channel(pixels[j+0],64) ||
               !expected_channel(pixels[j+1],128) ||
               !expected_channel(pixels[j+2],191) ||
               !expected_channel(pixels[j+3],255)) {
                pixels_correct=false;break;
            }
        }
        vkUnmapMemory(device,readback_memory);
        if(!pixels_correct)break;
        result.executed=1;
        result.checksum_valid=1;
        result.pixels_verified=static_cast<uint64_t>(width)*height;
        result.bytes_verified=bytes;
        status=PLF_OK;
    }while(false);
    if(device) {
        if(submitted) {
            /* vkWaitForFences timeout alone cannot authorize freeing GPU
             * resources. A lost driver can block cleanup in this process. */
            (void)vkDeviceWaitIdle(device);
        }
        if(fence)vkDestroyFence(device,fence,nullptr);
        if(command_pool)vkDestroyCommandPool(device,command_pool,nullptr);
        if(pipeline)vkDestroyPipeline(device,pipeline,nullptr);
        if(layout)vkDestroyPipelineLayout(device,layout,nullptr);
        if(vertex)vkDestroyShaderModule(device,vertex,nullptr);
        if(fragment)vkDestroyShaderModule(device,fragment,nullptr);
        if(framebuffer)vkDestroyFramebuffer(device,framebuffer,nullptr);
        if(render_pass)vkDestroyRenderPass(device,render_pass,nullptr);
        if(readback)vkDestroyBuffer(device,readback,nullptr);
        if(readback_memory)vkFreeMemory(device,readback_memory,nullptr);
        if(image_view)vkDestroyImageView(device,image_view,nullptr);
        if(image)vkDestroyImage(device,image,nullptr);
        if(image_memory)vkFreeMemory(device,image_memory,nullptr);
        vkDestroyDevice(device,nullptr);
    }
    vkDestroyInstance(instance,nullptr);
    if(status==PLF_OK)*out=result;
    return status;
#else
    return PLF_NOT_FOUND;
#endif
}
