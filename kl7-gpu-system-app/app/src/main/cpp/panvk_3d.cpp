#include "panvk_3d.h"

#include <algorithm>
#include <array>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <fstream>
#include <sstream>
#include <vector>

namespace {
struct V3 { float x,y,z; };
V3 sub(V3 a,V3 b){return {a.x-b.x,a.y-b.y,a.z-b.z};}
V3 cross3(V3 a,V3 b){return {a.y*b.z-a.z*b.y,a.z*b.x-a.x*b.z,a.x*b.y-a.y*b.x};}
float dot3(V3 a,V3 b){return a.x*b.x+a.y*b.y+a.z*b.z;}
V3 norm3(V3 a){float l=std::sqrt(std::max(1e-12f,dot3(a,a)));return {a.x/l,a.y/l,a.z/l};}
std::array<float,16> multiply(const std::array<float,16>&a,const std::array<float,16>&b){
    std::array<float,16> r{};
    for(int c=0;c<4;c++) for(int row=0;row<4;row++)
        for(int k=0;k<4;k++) r[c*4+row]+=a[k*4+row]*b[c*4+k];
    return r;
}
std::array<float,16> viewProjection(float aspect,float time){
    V3 eye{std::sin(time*0.10f)*4.0f,10.0f,43.0f};
    V3 center{0.0f,1.0f,0.0f}, up{0.0f,1.0f,0.0f};
    V3 f=norm3(sub(center,eye)), s=norm3(cross3(f,up)), u=cross3(s,f);
    std::array<float,16> v{
        s.x,u.x,-f.x,0, s.y,u.y,-f.y,0,
        s.z,u.z,-f.z,0, -dot3(s,eye),-dot3(u,eye),dot3(f,eye),1
    };
    const float nearZ=0.1f, farZ=140.0f;
    const float focal=1.0f/std::tan(0.785398163f*0.5f);
    std::array<float,16> p{};
    p[0]=focal/aspect; p[5]=focal; p[10]=farZ/(nearZ-farZ);
    p[11]=-1.0f; p[14]=(farZ*nearZ)/(nearZ-farZ);
    return multiply(p,v);
}
std::vector<uint32_t> readSpv(const std::string &path){
    std::ifstream f(path,std::ios::binary|std::ios::ate);
    if(!f) return {};
    const auto size=f.tellg();
    if(size<=0 || (static_cast<uint64_t>(size)%4)!=0) return {};
    std::vector<uint32_t> data(static_cast<size_t>(size)/4);
    f.seekg(0); f.read(reinterpret_cast<char*>(data.data()),size);
    return f ? data : std::vector<uint32_t>{};
}
uint32_t memoryType(PFN_vkGetPhysicalDeviceMemoryProperties getMemoryProps,VkPhysicalDevice physical,uint32_t bits,VkMemoryPropertyFlags wanted){
    VkPhysicalDeviceMemoryProperties props{};
    getMemoryProps(physical,&props);
    for(uint32_t i=0;i<props.memoryTypeCount;i++)
        if((bits&(1u<<i)) && (props.memoryTypes[i].propertyFlags&wanted)==wanted) return i;
    for(uint32_t i=0;i<props.memoryTypeCount;i++) if(bits&(1u<<i)) return i;
    return UINT32_MAX;
}
}

std::string runPanvk3DBenchmark(PFN_vkGetInstanceProcAddr gipa,
                               VkInstance instance,
                               VkPhysicalDevice physical,
                               VkDevice device,
                               VkQueue queue,
                               uint32_t queueFamily,
                               VkSurfaceKHR surface,
                               ANativeWindow *window,
                               const std::string &vertexShaderPath,
                               const std::string &fragmentShaderPath)
{
    std::ostringstream out;
    out << "\nKL7 REAL-TIME 3D GRAPHICS BENCHMARK\n";
    if(!gipa||!instance||!physical||!device||!queue||!surface||!window){
        out << "3D benchmark prerequisites missing (Surface/queue/device)\n"; return out.str();
    }
    auto gdpa=reinterpret_cast<PFN_vkGetDeviceProcAddr>(gipa(instance,"vkGetDeviceProcAddr"));
    if(!gdpa){out<<"vkGetDeviceProcAddr unavailable\n";return out.str();}
#define LOAD(type,name) auto name=reinterpret_cast<PFN_##type>(gdpa(device,#type))
    auto getCaps=reinterpret_cast<PFN_vkGetPhysicalDeviceSurfaceCapabilitiesKHR>(gipa(instance,"vkGetPhysicalDeviceSurfaceCapabilitiesKHR"));
    auto getFormats=reinterpret_cast<PFN_vkGetPhysicalDeviceSurfaceFormatsKHR>(gipa(instance,"vkGetPhysicalDeviceSurfaceFormatsKHR"));
    auto getModes=reinterpret_cast<PFN_vkGetPhysicalDeviceSurfacePresentModesKHR>(gipa(instance,"vkGetPhysicalDeviceSurfacePresentModesKHR"));
    auto getMemoryProps=reinterpret_cast<PFN_vkGetPhysicalDeviceMemoryProperties>(gipa(instance,"vkGetPhysicalDeviceMemoryProperties"));
    auto getFormatProps=reinterpret_cast<PFN_vkGetPhysicalDeviceFormatProperties>(gipa(instance,"vkGetPhysicalDeviceFormatProperties"));
    auto getQueueProps=reinterpret_cast<PFN_vkGetPhysicalDeviceQueueFamilyProperties>(gipa(instance,"vkGetPhysicalDeviceQueueFamilyProperties"));
    auto getPhysicalProps=reinterpret_cast<PFN_vkGetPhysicalDeviceProperties>(gipa(instance,"vkGetPhysicalDeviceProperties"));
    LOAD(vkCreateSwapchainKHR,createSwapchain);
    LOAD(vkDestroySwapchainKHR,destroySwapchain);
    LOAD(vkGetSwapchainImagesKHR,getImages);
    LOAD(vkAcquireNextImageKHR,acquire);
    LOAD(vkQueuePresentKHR,present);
    LOAD(vkQueueWaitIdle,queueIdle);
    LOAD(vkDeviceWaitIdle,deviceIdle);
    LOAD(vkCreateImageView,createView);
    LOAD(vkDestroyImageView,destroyView);
    LOAD(vkCreateImage,createImage);
    LOAD(vkDestroyImage,destroyImage);
    LOAD(vkGetImageMemoryRequirements,getImageReq);
    LOAD(vkAllocateMemory,allocateMemory);
    LOAD(vkFreeMemory,freeMemory);
    LOAD(vkBindImageMemory,bindImage);
    LOAD(vkCreateRenderPass,createRenderPass);
    LOAD(vkDestroyRenderPass,destroyRenderPass);
    LOAD(vkCreateFramebuffer,createFramebuffer);
    LOAD(vkDestroyFramebuffer,destroyFramebuffer);
    LOAD(vkCreateCommandPool,createPool);
    LOAD(vkDestroyCommandPool,destroyPool);
    LOAD(vkResetCommandPool,resetPool);
    LOAD(vkAllocateCommandBuffers,allocCmd);
    LOAD(vkBeginCommandBuffer,beginCmd);
    LOAD(vkEndCommandBuffer,endCmd);
    LOAD(vkCmdBeginRenderPass,cmdBeginPass);
    LOAD(vkCmdEndRenderPass,cmdEndPass);
    LOAD(vkCreateSemaphore,createSemaphore);
    LOAD(vkDestroySemaphore,destroySemaphore);
    LOAD(vkQueueSubmit,submit);
    LOAD(vkCreateShaderModule,createShader);
    LOAD(vkDestroyShaderModule,destroyShader);
    LOAD(vkCreatePipelineLayout,createLayout);
    LOAD(vkDestroyPipelineLayout,destroyLayout);
    LOAD(vkCreateGraphicsPipelines,createPipelines);
    LOAD(vkDestroyPipeline,destroyPipeline);
    LOAD(vkCmdBindPipeline,cmdBindPipeline);
    LOAD(vkCmdSetViewport,cmdViewport);
    LOAD(vkCmdSetScissor,cmdScissor);
    LOAD(vkCmdPushConstants,cmdPush);
    LOAD(vkCmdDraw,cmdDraw);
    LOAD(vkCreateQueryPool,createQueryPool);
    LOAD(vkDestroyQueryPool,destroyQueryPool);
    LOAD(vkCmdWriteTimestamp,cmdWriteTimestamp);
    LOAD(vkGetQueryPoolResults,getQueryResults);
#undef LOAD
    if(!getCaps||!getFormats||!getModes||!getMemoryProps||!getFormatProps||!getQueueProps||!getPhysicalProps||!createSwapchain||!destroySwapchain||!getImages||
       !acquire||!present||!queueIdle||!deviceIdle||!createView||!destroyView||!createImage||
       !destroyImage||!getImageReq||!allocateMemory||!freeMemory||!bindImage||!createRenderPass||
       !destroyRenderPass||!createFramebuffer||!destroyFramebuffer||!createPool||!destroyPool||
       !resetPool||!allocCmd||!beginCmd||!endCmd||!cmdBeginPass||!cmdEndPass||!createSemaphore||
       !destroySemaphore||!submit||!createShader||!destroyShader||!createLayout||!destroyLayout||
       !createPipelines||!destroyPipeline||!cmdBindPipeline||!cmdViewport||!cmdScissor||!cmdPush||!cmdDraw){
        out<<"Required Vulkan 3D entrypoints unavailable\n";return out.str();
    }

    auto vcode=readSpv(vertexShaderPath), fcode=readSpv(fragmentShaderPath);
    if(vcode.empty()||fcode.empty()){out<<"3D SPIR-V shader files missing or invalid\n";return out.str();}
    VkSurfaceCapabilitiesKHR caps{};
    VkResult vr=getCaps(physical,surface,&caps);
    if(vr!=VK_SUCCESS){out<<"Surface capabilities: "<<vr<<"\n";return out.str();}
    if(!(caps.supportedUsageFlags&VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT)){
        out<<"Surface does not support color-attachment swapchain images\n";return out.str();
    }
    uint32_t fc=0; vr=getFormats(physical,surface,&fc,nullptr);
    if(vr!=VK_SUCCESS||!fc){out<<"Surface format query failed: "<<vr<<"\n";return out.str();}
    std::vector<VkSurfaceFormatKHR> formats(fc);
    vr=getFormats(physical,surface,&fc,formats.data());
    if(vr!=VK_SUCCESS){out<<"Surface format data failed: "<<vr<<"\n";return out.str();}
    VkSurfaceFormatKHR fmt=formats[0];
    for(auto &f:formats) if(f.format==VK_FORMAT_R8G8B8A8_UNORM||f.format==VK_FORMAT_B8G8R8A8_UNORM){fmt=f;break;}
    uint32_t mc=0; vr=getModes(physical,surface,&mc,nullptr);
    if(vr!=VK_SUCCESS||!mc){out<<"Present mode query failed: "<<vr<<"\n";return out.str();}
    std::vector<VkPresentModeKHR> modes(mc); vr=getModes(physical,surface,&mc,modes.data());
    if(vr!=VK_SUCCESS){out<<"Present mode list failed: "<<vr<<"\n";return out.str();}
    VkPresentModeKHR mode=VK_PRESENT_MODE_FIFO_KHR;
    if(std::find(modes.begin(),modes.end(),VK_PRESENT_MODE_FIFO_KHR)==modes.end()){
        out<<"FIFO present mode unavailable\n";return out.str();
    }
    if(std::find(modes.begin(),modes.end(),VK_PRESENT_MODE_IMMEDIATE_KHR)!=modes.end()) mode=VK_PRESENT_MODE_IMMEDIATE_KHR;
    else if(std::find(modes.begin(),modes.end(),VK_PRESENT_MODE_MAILBOX_KHR)!=modes.end()) mode=VK_PRESENT_MODE_MAILBOX_KHR;
    VkExtent2D extent=caps.currentExtent;
    if(extent.width==UINT32_MAX){
        extent.width=std::clamp(static_cast<uint32_t>(std::max(1,ANativeWindow_getWidth(window))),caps.minImageExtent.width,caps.maxImageExtent.width);
        extent.height=std::clamp(static_cast<uint32_t>(std::max(1,ANativeWindow_getHeight(window))),caps.minImageExtent.height,caps.maxImageExtent.height);
    }
    if(!extent.width||!extent.height){out<<"Surface extent is zero\n";return out.str();}
    VkFormat depthFormat=VK_FORMAT_D32_SFLOAT;
    VkFormatProperties depthProps{}; getFormatProps(physical,depthFormat,&depthProps);
    if(!(depthProps.optimalTilingFeatures&VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT)){
        depthFormat=VK_FORMAT_D16_UNORM; getFormatProps(physical,depthFormat,&depthProps);
    }
    if(!(depthProps.optimalTilingFeatures&VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT)){
        out<<"No supported depth attachment format\n";return out.str();
    }
    uint32_t imageCount=std::max(caps.minImageCount,2u);
    if(caps.maxImageCount&&imageCount>caps.maxImageCount)imageCount=caps.maxImageCount;
    VkSwapchainCreateInfoKHR sci{VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR};
    sci.surface=surface;sci.minImageCount=imageCount;sci.imageFormat=fmt.format;sci.imageColorSpace=fmt.colorSpace;
    sci.imageExtent=extent;sci.imageArrayLayers=1;sci.imageUsage=VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    sci.imageSharingMode=VK_SHARING_MODE_EXCLUSIVE;sci.preTransform=caps.currentTransform;
    const VkCompositeAlphaFlagBitsKHR alphaCandidates[]={
        VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR,VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR,
        VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR,VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR};
    bool alphaFound=false;
    for(auto candidate:alphaCandidates)if(caps.supportedCompositeAlpha&candidate){
        sci.compositeAlpha=candidate;alphaFound=true;break;
    }
    if(!alphaFound){out<<"No supported composite alpha mode\n";return out.str();}
    sci.presentMode=mode;sci.clipped=VK_TRUE;
    VkSwapchainKHR swap=VK_NULL_HANDLE; vr=createSwapchain(device,&sci,nullptr,&swap);
    if(vr!=VK_SUCCESS){out<<"3D vkCreateSwapchainKHR: "<<vr<<"\n";return out.str();}

    std::vector<VkImage> images; uint32_t ic=0; getImages(device,swap,&ic,nullptr);
    images.resize(ic); vr=getImages(device,swap,&ic,images.data());
    if(vr!=VK_SUCCESS||!ic){destroySwapchain(device,swap,nullptr);out<<"3D swapchain images failed: "<<vr<<"\n";return out.str();}
    images.resize(ic);
    std::vector<VkImageView> colorViews(ic,VK_NULL_HANDLE),depthViews(ic,VK_NULL_HANDLE);
    std::vector<VkImage> depthImages(ic,VK_NULL_HANDLE);
    std::vector<VkDeviceMemory> depthMemory(ic,VK_NULL_HANDLE);
    std::vector<VkFramebuffer> framebuffers(ic,VK_NULL_HANDLE);
    VkRenderPass renderPass=VK_NULL_HANDLE; VkCommandPool pool=VK_NULL_HANDLE;
    VkSemaphore imageReady=VK_NULL_HANDLE,renderDone=VK_NULL_HANDLE;
    VkQueryPool timestampPool=VK_NULL_HANDLE;
    VkPhysicalDeviceProperties physicalProps{}; getPhysicalProps(physical,&physicalProps);
    uint32_t familyCount=0; getQueueProps(physical,&familyCount,nullptr);
    std::vector<VkQueueFamilyProperties> familyProps(familyCount);
    if(familyCount)getQueueProps(physical,&familyCount,familyProps.data());
    uint32_t timestampBits=(queueFamily<familyCount)?familyProps[queueFamily].timestampValidBits:0;
    bool timestampEnabled=timestampBits>0&&createQueryPool&&destroyQueryPool&&cmdWriteTimestamp&&getQueryResults;
    VkPhysicalDeviceMemoryProperties memoryProps{}; getMemoryProps(physical,&memoryProps);
    VkShaderModule vs=VK_NULL_HANDLE,fs=VK_NULL_HANDLE;
    VkPipelineLayout layout=VK_NULL_HANDLE; VkPipeline pipeline=VK_NULL_HANDLE;
    auto cleanup=[&](){
        deviceIdle(device);
        if(pipeline)destroyPipeline(device,pipeline,nullptr);
        if(layout)destroyLayout(device,layout,nullptr);
        if(vs)destroyShader(device,vs,nullptr);if(fs)destroyShader(device,fs,nullptr);
        for(auto x:framebuffers)if(x)destroyFramebuffer(device,x,nullptr);
        if(renderPass)destroyRenderPass(device,renderPass,nullptr);
        if(pool)destroyPool(device,pool,nullptr);
        if(imageReady)destroySemaphore(device,imageReady,nullptr);
        if(renderDone)destroySemaphore(device,renderDone,nullptr);
        if(timestampPool)destroyQueryPool(device,timestampPool,nullptr);
        for(auto x:colorViews)if(x)destroyView(device,x,nullptr);
        for(auto x:depthViews)if(x)destroyView(device,x,nullptr);
        for(auto x:depthImages)if(x)destroyImage(device,x,nullptr);
        for(auto x:depthMemory)if(x)freeMemory(device,x,nullptr);
        if(swap)destroySwapchain(device,swap,nullptr);
    };
    auto fail=[&](const char*stage,VkResult e){out<<stage<<": VkResult "<<e<<"\n";cleanup();return out.str();};

    for(uint32_t i=0;i<ic;i++){
        VkImageViewCreateInfo vi{VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
        vi.image=images[i];vi.viewType=VK_IMAGE_VIEW_TYPE_2D;vi.format=fmt.format;
        vi.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};
        vr=createView(device,&vi,nullptr,&colorViews[i]);if(vr!=VK_SUCCESS)return fail("3D color image view",vr);
        VkImageCreateInfo ii{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
        ii.imageType=VK_IMAGE_TYPE_2D;ii.format=depthFormat;ii.extent={extent.width,extent.height,1};
        ii.mipLevels=1;ii.arrayLayers=1;ii.samples=VK_SAMPLE_COUNT_1_BIT;ii.tiling=VK_IMAGE_TILING_OPTIMAL;
        ii.usage=VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT;ii.sharingMode=VK_SHARING_MODE_EXCLUSIVE;
        ii.initialLayout=VK_IMAGE_LAYOUT_UNDEFINED;
        vr=createImage(device,&ii,nullptr,&depthImages[i]);if(vr!=VK_SUCCESS)return fail("3D depth image",vr);
        VkMemoryRequirements req{};getImageReq(device,depthImages[i],&req);
        uint32_t mt=memoryType(getMemoryProps,physical,req.memoryTypeBits,VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
        if(mt==UINT32_MAX)return fail("3D depth memory type",VK_ERROR_MEMORY_MAP_FAILED);
        VkMemoryAllocateInfo mai{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};mai.allocationSize=req.size;mai.memoryTypeIndex=mt;
        vr=allocateMemory(device,&mai,nullptr,&depthMemory[i]);if(vr!=VK_SUCCESS)return fail("3D depth allocation",vr);
        vr=bindImage(device,depthImages[i],depthMemory[i],0);if(vr!=VK_SUCCESS)return fail("3D depth bind",vr);
        vi.image=depthImages[i];vi.format=depthFormat;vi.subresourceRange={VK_IMAGE_ASPECT_DEPTH_BIT,0,1,0,1};
        vr=createView(device,&vi,nullptr,&depthViews[i]);if(vr!=VK_SUCCESS)return fail("3D depth view",vr);
    }
    VkAttachmentDescription attachments[2]{};
    attachments[0].format=fmt.format;attachments[0].samples=VK_SAMPLE_COUNT_1_BIT;
    attachments[0].loadOp=VK_ATTACHMENT_LOAD_OP_CLEAR;attachments[0].storeOp=VK_ATTACHMENT_STORE_OP_STORE;
    attachments[0].stencilLoadOp=VK_ATTACHMENT_LOAD_OP_DONT_CARE;attachments[0].stencilStoreOp=VK_ATTACHMENT_STORE_OP_DONT_CARE;
    attachments[0].initialLayout=VK_IMAGE_LAYOUT_UNDEFINED;attachments[0].finalLayout=VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
    attachments[1].format=depthFormat;attachments[1].samples=VK_SAMPLE_COUNT_1_BIT;
    attachments[1].loadOp=VK_ATTACHMENT_LOAD_OP_CLEAR;attachments[1].storeOp=VK_ATTACHMENT_STORE_OP_DONT_CARE;
    attachments[1].stencilLoadOp=VK_ATTACHMENT_LOAD_OP_DONT_CARE;attachments[1].stencilStoreOp=VK_ATTACHMENT_STORE_OP_DONT_CARE;
    attachments[1].initialLayout=VK_IMAGE_LAYOUT_UNDEFINED;attachments[1].finalLayout=VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
    VkAttachmentReference colorRef{0,VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL},depthRef{1,VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL};
    VkSubpassDescription sub{};sub.pipelineBindPoint=VK_PIPELINE_BIND_POINT_GRAPHICS;
    sub.colorAttachmentCount=1;sub.pColorAttachments=&colorRef;sub.pDepthStencilAttachment=&depthRef;
    VkSubpassDependency dep{};dep.srcSubpass=VK_SUBPASS_EXTERNAL;dep.dstSubpass=0;
    dep.srcStageMask=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT|VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT;
    dep.dstStageMask=dep.srcStageMask;dep.dstAccessMask=VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT|VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT;
    VkRenderPassCreateInfo rp{VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO};rp.attachmentCount=2;rp.pAttachments=attachments;
    rp.subpassCount=1;rp.pSubpasses=&sub;rp.dependencyCount=1;rp.pDependencies=&dep;
    vr=createRenderPass(device,&rp,nullptr,&renderPass);if(vr!=VK_SUCCESS)return fail("3D render pass",vr);
    for(uint32_t i=0;i<ic;i++){
        VkImageView views[2]={colorViews[i],depthViews[i]};
        VkFramebufferCreateInfo fi{VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO};fi.renderPass=renderPass;
        fi.attachmentCount=2;fi.pAttachments=views;fi.width=extent.width;fi.height=extent.height;fi.layers=1;
        vr=createFramebuffer(device,&fi,nullptr,&framebuffers[i]);if(vr!=VK_SUCCESS)return fail("3D framebuffer",vr);
    }
    VkShaderModuleCreateInfo sm{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};sm.codeSize=vcode.size()*4;sm.pCode=vcode.data();
    vr=createShader(device,&sm,nullptr,&vs);if(vr!=VK_SUCCESS)return fail("3D vertex shader",vr);
    sm.codeSize=fcode.size()*4;sm.pCode=fcode.data();vr=createShader(device,&sm,nullptr,&fs);if(vr!=VK_SUCCESS)return fail("3D fragment shader",vr);
    VkPushConstantRange pcr{};pcr.stageFlags=VK_SHADER_STAGE_VERTEX_BIT|VK_SHADER_STAGE_FRAGMENT_BIT;pcr.offset=0;pcr.size=84;
    VkPipelineLayoutCreateInfo pli{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};pli.pushConstantRangeCount=1;pli.pPushConstantRanges=&pcr;
    vr=createLayout(device,&pli,nullptr,&layout);if(vr!=VK_SUCCESS)return fail("3D pipeline layout",vr);
    VkPipelineShaderStageCreateInfo stages[2]{};
    stages[0]={VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO};stages[0].stage=VK_SHADER_STAGE_VERTEX_BIT;stages[0].module=vs;stages[0].pName="main";
    stages[1]={VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO};stages[1].stage=VK_SHADER_STAGE_FRAGMENT_BIT;stages[1].module=fs;stages[1].pName="main";
    VkPipelineVertexInputStateCreateInfo vi{VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO};
    VkPipelineInputAssemblyStateCreateInfo ia{VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO};ia.topology=VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
    VkPipelineViewportStateCreateInfo vp{VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO};vp.viewportCount=1;vp.scissorCount=1;
    VkPipelineRasterizationStateCreateInfo rs{VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO};
    rs.polygonMode=VK_POLYGON_MODE_FILL;rs.cullMode=VK_CULL_MODE_NONE;rs.frontFace=VK_FRONT_FACE_COUNTER_CLOCKWISE;rs.lineWidth=1.0f;
    VkPipelineMultisampleStateCreateInfo ms{VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO};ms.rasterizationSamples=VK_SAMPLE_COUNT_1_BIT;
    VkPipelineDepthStencilStateCreateInfo ds{VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO};
    ds.depthTestEnable=VK_TRUE;ds.depthWriteEnable=VK_TRUE;ds.depthCompareOp=VK_COMPARE_OP_LESS;
    VkPipelineColorBlendAttachmentState cb{};cb.colorWriteMask=0xF;
    VkPipelineColorBlendStateCreateInfo cbs{VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO};cbs.attachmentCount=1;cbs.pAttachments=&cb;
    VkDynamicState dyns[2]={VK_DYNAMIC_STATE_VIEWPORT,VK_DYNAMIC_STATE_SCISSOR};
    VkPipelineDynamicStateCreateInfo dyn{VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO};dyn.dynamicStateCount=2;dyn.pDynamicStates=dyns;
    VkGraphicsPipelineCreateInfo pi{VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO};pi.stageCount=2;pi.pStages=stages;
    pi.pVertexInputState=&vi;pi.pInputAssemblyState=&ia;pi.pViewportState=&vp;pi.pRasterizationState=&rs;
    pi.pMultisampleState=&ms;pi.pDepthStencilState=&ds;pi.pColorBlendState=&cbs;pi.pDynamicState=&dyn;
    pi.layout=layout;pi.renderPass=renderPass;pi.subpass=0;
    vr=createPipelines(device,VK_NULL_HANDLE,1,&pi,nullptr,&pipeline);if(vr!=VK_SUCCESS)return fail("3D graphics pipeline",vr);
    VkCommandPoolCreateInfo pci{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};pci.flags=VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;pci.queueFamilyIndex=queueFamily;
    vr=createPool(device,&pci,nullptr,&pool);if(vr!=VK_SUCCESS)return fail("3D command pool",vr);
    VkCommandBuffer cmd=VK_NULL_HANDLE;VkCommandBufferAllocateInfo cai{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
    cai.commandPool=pool;cai.level=VK_COMMAND_BUFFER_LEVEL_PRIMARY;cai.commandBufferCount=1;
    vr=allocCmd(device,&cai,&cmd);if(vr!=VK_SUCCESS)return fail("3D command buffer",vr);
    VkSemaphoreCreateInfo sem{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
    vr=createSemaphore(device,&sem,nullptr,&imageReady);if(vr!=VK_SUCCESS)return fail("3D acquire semaphore",vr);
    vr=createSemaphore(device,&sem,nullptr,&renderDone);if(vr!=VK_SUCCESS)return fail("3D render semaphore",vr);
    constexpr uint32_t framesPerLevel=300;
    constexpr uint32_t benchmarkLevels=4;
    if(timestampEnabled){
        VkQueryPoolCreateInfo qci{VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO};
        qci.queryType=VK_QUERY_TYPE_TIMESTAMP;qci.queryCount=framesPerLevel*benchmarkLevels*2u;
        VkResult qvr=createQueryPool(device,&qci,nullptr,&timestampPool);
        if(qvr!=VK_SUCCESS){timestampEnabled=false;timestampPool=VK_NULL_HANDLE;}
    }
    out<<"Timestamp period: "<<physicalProps.limits.timestampPeriod<<" ns | valid bits: "<<timestampBits<<"\n";
    out<<"Memory heaps:";
    for(uint32_t h=0;h<memoryProps.memoryHeapCount;h++)
        out<<" "<<(memoryProps.memoryHeaps[h].size/(1024u*1024u))<<" MiB";
    out<<"\n";

    struct Push { float vp[16]; float time; uint32_t mode,resolution,treeCount,complexity; };
    static_assert(sizeof(Push)==84,"push constant size");
    const uint32_t resolutions[4]={32,64,128,256};
    const uint32_t treeCounts[4]={100,400,1024,2500};
    const uint32_t shaderComplexity[4]={1,4,8,16};
    const char* labels[4]={"LOW","MEDIUM","HIGH","ULTRA"};
    std::vector<double> allTimes;
    out<<"Scene: procedural forest valley / dynamic camera / depth-tested 3D\n";
    out<<"Resolution: "<<extent.width<<" x "<<extent.height<<" | Depth: "<<(depthFormat==VK_FORMAT_D32_SFLOAT?"D32":"D16")<<"\n";
    out<<"Present mode: "<<(mode==VK_PRESENT_MODE_IMMEDIATE_KHR?"IMMEDIATE":mode==VK_PRESENT_MODE_MAILBOX_KHR?"MAILBOX":"FIFO (vsync)")<<"\n";
    out<<"Levels: LOW -> MEDIUM -> HIGH -> ULTRA, "<<framesPerLevel<<" frames each\n";
    for(uint32_t level=0;level<4;level++){
        std::vector<double> times;times.reserve(framesPerLevel);
        std::vector<double> gpuTimes;gpuTimes.reserve(framesPerLevel);
        auto levelStart=std::chrono::steady_clock::now();
        uint32_t rendered=0;
        for(uint32_t frame=0;frame<framesPerLevel;frame++){
            auto t0=std::chrono::steady_clock::now();
            if(frame>0){vr=resetPool(device,pool,0);if(vr!=VK_SUCCESS)return fail("3D reset command pool",vr);}
            uint32_t imageIndex=0;vr=acquire(device,swap,5'000'000'000ull,imageReady,VK_NULL_HANDLE,&imageIndex);
            if(vr!=VK_SUCCESS&&vr!=VK_SUBOPTIMAL_KHR)return fail("3D vkAcquireNextImageKHR",vr);
            if(imageIndex>=framebuffers.size())return fail("3D image index invalid",VK_ERROR_OUT_OF_DATE_KHR);
            VkCommandBufferBeginInfo bi{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};bi.flags=VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
            vr=beginCmd(cmd,&bi);if(vr!=VK_SUCCESS)return fail("3D begin command buffer",vr);
            const uint32_t queryBase=(level*framesPerLevel+frame)*2u;
            if(timestampPool)cmdWriteTimestamp(cmd,VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,timestampPool,queryBase);
            VkClearValue clear[2]{};
            clear[0].color.float32[0]=0.39f;clear[0].color.float32[1]=0.56f;
            clear[0].color.float32[2]=0.68f;clear[0].color.float32[3]=1.0f;
            clear[1].depthStencil.depth=1.0f;clear[1].depthStencil.stencil=0;
            VkRenderPassBeginInfo rbi{VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO};rbi.renderPass=renderPass;
            rbi.framebuffer=framebuffers[imageIndex];rbi.renderArea.extent=extent;rbi.clearValueCount=2;rbi.pClearValues=clear;
            cmdBeginPass(cmd,&rbi,VK_SUBPASS_CONTENTS_INLINE);
            VkViewport viewport{0.0f,0.0f,static_cast<float>(extent.width),static_cast<float>(extent.height),0.0f,1.0f};
            VkRect2D scissor{{0,0},extent};cmdViewport(cmd,0,1,&viewport);cmdScissor(cmd,0,1,&scissor);
            cmdBindPipeline(cmd,VK_PIPELINE_BIND_POINT_GRAPHICS,pipeline);
            const float seconds=static_cast<float>(level*framesPerLevel+frame)/60.0f;
            Push push{};auto matrix=viewProjection(static_cast<float>(extent.width)/static_cast<float>(extent.height),seconds);
            std::copy(matrix.begin(),matrix.end(),push.vp);push.time=seconds;
            push.mode=0;push.resolution=resolutions[level];push.treeCount=treeCounts[level];push.complexity=shaderComplexity[level];
            cmdPush(cmd,layout,VK_SHADER_STAGE_VERTEX_BIT,0,sizeof(Push),&push);
            cmdDraw(cmd,resolutions[level]*resolutions[level]*6u,1,0,0);
            push.mode=1;cmdPush(cmd,layout,VK_SHADER_STAGE_VERTEX_BIT,0,sizeof(Push),&push);
            cmdDraw(cmd,72u,treeCounts[level],0,0);
            cmdEndPass(cmd);
            if(timestampPool)cmdWriteTimestamp(cmd,VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,timestampPool,queryBase+1u);
            vr=endCmd(cmd);if(vr!=VK_SUCCESS)return fail("3D end command buffer",vr);
            VkPipelineStageFlags waitStage=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
            VkSubmitInfo submitInfo{VK_STRUCTURE_TYPE_SUBMIT_INFO};submitInfo.waitSemaphoreCount=1;
            submitInfo.pWaitSemaphores=&imageReady;submitInfo.pWaitDstStageMask=&waitStage;
            submitInfo.commandBufferCount=1;submitInfo.pCommandBuffers=&cmd;submitInfo.signalSemaphoreCount=1;
            submitInfo.pSignalSemaphores=&renderDone;
            vr=submit(queue,1,&submitInfo,VK_NULL_HANDLE);if(vr!=VK_SUCCESS)return fail("3D vkQueueSubmit",vr);
            VkPresentInfoKHR p{VK_STRUCTURE_TYPE_PRESENT_INFO_KHR};p.waitSemaphoreCount=1;p.pWaitSemaphores=&renderDone;
            p.swapchainCount=1;p.pSwapchains=&swap;p.pImageIndices=&imageIndex;
            vr=present(queue,&p);if(vr!=VK_SUCCESS&&vr!=VK_SUBOPTIMAL_KHR)return fail("3D vkQueuePresentKHR",vr);
            vr=queueIdle(queue);if(vr!=VK_SUCCESS)return fail("3D queue idle",vr);
            if(timestampPool){
                uint64_t stamps[2]={0,0};
                VkResult qres=getQueryResults(device,timestampPool,queryBase,2,sizeof(stamps),stamps,sizeof(uint64_t),
                                              VK_QUERY_RESULT_64_BIT|VK_QUERY_RESULT_WAIT_BIT);
                if(qres==VK_SUCCESS){
                    uint64_t delta=stamps[1]-stamps[0];
                    if(timestampBits<64)delta&=((1ull<<timestampBits)-1ull);
                    gpuTimes.push_back(static_cast<double>(delta)*physicalProps.limits.timestampPeriod/1000000.0);
                }
            }
            auto t1=std::chrono::steady_clock::now();
            times.push_back(std::chrono::duration<double,std::milli>(t1-t0).count());rendered++;
        }
        auto levelEnd=std::chrono::steady_clock::now();
        double elapsed=std::chrono::duration<double,std::milli>(levelEnd-levelStart).count();
        std::sort(times.begin(),times.end());
        double avg=elapsed/static_cast<double>(rendered);
        double p95=times[static_cast<size_t>((times.size()-1)*0.95)];
        double p99=times[static_cast<size_t>((times.size()-1)*0.99)];
        double minFrame=times.front(), maxFrame=times.back();
        size_t lowCount=std::max<size_t>(1,(times.size()+99)/100);
        double slowestSum=0.0;
        for(size_t k=times.size()-lowCount;k<times.size();k++) slowestSum+=times[k];
        double lowOnePercent=1000.0/(slowestSum/static_cast<double>(lowCount));
        double fps=elapsed>0.0?static_cast<double>(rendered)*1000.0/elapsed:0.0;
        uint32_t terrainTriangles=resolutions[level]*resolutions[level]*2u;
        uint32_t treeTriangles=treeCounts[level]*24u;
        out<<labels[level]<<": "<<rendered<<"/"<<framesPerLevel<<" frames | "<<fps<<" FPS | 1% low "<<lowOnePercent
           <<" | avg "<<avg<<" ms | min "<<minFrame<<" | p95 "<<p95<<" | p99 "<<p99
           <<" | max "<<maxFrame<<" ms | triangles "<<terrainTriangles+treeTriangles
           <<" (terrain "<<terrainTriangles<<", trees "<<treeTriangles<<") | instances "<<treeCounts[level]<<" | fragment ALU loops "<<shaderComplexity[level]<<"\n";
        if(gpuTimes.size()==rendered){
            std::sort(gpuTimes.begin(),gpuTimes.end());
            double gpuSum=0.0;for(double value:gpuTimes)gpuSum+=value;
            out<<"  GPU timestamp avg "<<(gpuSum/gpuTimes.size())<<" ms | p95 "
               <<gpuTimes[static_cast<size_t>((gpuTimes.size()-1)*0.95)]<<" ms | p99 "
               <<gpuTimes[static_cast<size_t>((gpuTimes.size()-1)*0.99)]<<" ms\n";
        }else{
            out<<"  GPU timestamp: unavailable ("<<gpuTimes.size()<<"/"<<rendered<<" samples)\n";
        }
        allTimes.insert(allTimes.end(),times.begin(),times.end());
    }
    cleanup();
    out<<"3D render result: PASS (real Vulkan graphics pipeline, indexed-by-vertex procedural geometry, depth test)\n";
    out<<"Timing note: FPS includes swapchain acquire, present and queue-idle serialization; it is not an uncapped game FPS or isolated GPU timestamp.\n";
    out<<"GPU timestamps are hardware queue timestamps when supported; FPS remains end-to-end swapchain throughput.\n";
    return out.str();
}
