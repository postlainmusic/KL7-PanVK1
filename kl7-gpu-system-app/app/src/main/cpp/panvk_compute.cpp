#include "panvk_compute.h"
#include <android/native_window.h>
#include <fstream>
#include <vector>
#include <sstream>
#include <cstring>

std::string runPanvkComputeProbe(PFN_vkGetInstanceProcAddr gipa, VkInstance instance,
                                 VkPhysicalDevice physical, VkDevice device, VkQueue queue,
                                 uint32_t family, const std::string &shaderPath, ANativeWindow *window) {
    std::ostringstream out;
    std::ifstream f(shaderPath, std::ios::binary | std::ios::ate);
    if (!f) return "Compute shader: FAIL (SPIR-V asset missing)\n";
    auto length = f.tellg();
    if (length <= 0 || (static_cast<size_t>(length) & 3))
        return "Compute shader: FAIL (invalid SPIR-V length)\n";
    std::vector<uint32_t> code(static_cast<size_t>(length) / 4);
    f.seekg(0); f.read(reinterpret_cast<char *>(code.data()), length);
    if (!f) return "Compute shader: FAIL (SPIR-V read error)\n";

    auto gdpa = reinterpret_cast<PFN_vkGetDeviceProcAddr>(gipa(instance, "vkGetDeviceProcAddr"));
    if (!gdpa) return "Compute test: FAIL (vkGetDeviceProcAddr missing)\n";
#define LOAD(T, V, N) auto V = reinterpret_cast<T>(gdpa(device, N))
    auto getMem = reinterpret_cast<PFN_vkGetPhysicalDeviceMemoryProperties>(
        gipa(instance, "vkGetPhysicalDeviceMemoryProperties"));
#define D(T,V,N) auto V = reinterpret_cast<T>(gdpa(device,N))
    D(PFN_vkCreateBuffer, createBuffer, "vkCreateBuffer");
    D(PFN_vkDestroyBuffer, destroyBuffer, "vkDestroyBuffer");
    D(PFN_vkGetBufferMemoryRequirements, getReq, "vkGetBufferMemoryRequirements");
    D(PFN_vkAllocateMemory, allocMem, "vkAllocateMemory");
    D(PFN_vkFreeMemory, freeMem, "vkFreeMemory");
    D(PFN_vkBindBufferMemory, bindMem, "vkBindBufferMemory");
    D(PFN_vkMapMemory, mapMem, "vkMapMemory");
    D(PFN_vkUnmapMemory, unmapMem, "vkUnmapMemory");
    D(PFN_vkCreateShaderModule, createShader, "vkCreateShaderModule");
    D(PFN_vkDestroyShaderModule, destroyShader, "vkDestroyShaderModule");
    D(PFN_vkCreateDescriptorSetLayout, createDsl, "vkCreateDescriptorSetLayout");
    D(PFN_vkDestroyDescriptorSetLayout, destroyDsl, "vkDestroyDescriptorSetLayout");
    D(PFN_vkCreatePipelineLayout, createPl, "vkCreatePipelineLayout");
    D(PFN_vkDestroyPipelineLayout, destroyPl, "vkDestroyPipelineLayout");
    D(PFN_vkCreateDescriptorPool, createPool, "vkCreateDescriptorPool");
    D(PFN_vkDestroyDescriptorPool, destroyPool, "vkDestroyDescriptorPool");
    D(PFN_vkAllocateDescriptorSets, allocSets, "vkAllocateDescriptorSets");
    D(PFN_vkUpdateDescriptorSets, updateSets, "vkUpdateDescriptorSets");
    D(PFN_vkCreateComputePipelines, createPipeline, "vkCreateComputePipelines");
    D(PFN_vkDestroyPipeline, destroyPipeline, "vkDestroyPipeline");
    D(PFN_vkCreateCommandPool, createCmdPool, "vkCreateCommandPool");
    D(PFN_vkDestroyCommandPool, destroyCmdPool, "vkDestroyCommandPool");
    D(PFN_vkAllocateCommandBuffers, allocCmd, "vkAllocateCommandBuffers");
    D(PFN_vkBeginCommandBuffer, beginCmd, "vkBeginCommandBuffer");
    D(PFN_vkEndCommandBuffer, endCmd, "vkEndCommandBuffer");
    D(PFN_vkCmdPipelineBarrier, barrier, "vkCmdPipelineBarrier");
    D(PFN_vkCmdBindPipeline, bindPipeline, "vkCmdBindPipeline");
    D(PFN_vkCmdBindDescriptorSets, bindSets, "vkCmdBindDescriptorSets");
    D(PFN_vkCmdDispatch, dispatch, "vkCmdDispatch");
    D(PFN_vkCreateFence, createFence, "vkCreateFence");
    D(PFN_vkDestroyFence, destroyFence, "vkDestroyFence");
    D(PFN_vkQueueSubmit, submit, "vkQueueSubmit");
    D(PFN_vkWaitForFences, waitFences, "vkWaitForFences");
    D(PFN_vkDeviceWaitIdle, idle, "vkDeviceWaitIdle");
#undef D
    if (!getMem || !createBuffer || !destroyBuffer || !getReq || !allocMem ||
        !freeMem || !bindMem || !mapMem || !unmapMem || !createShader ||
        !destroyShader || !createDsl || !destroyDsl || !createPl || !destroyPl ||
        !createPool || !destroyPool || !allocSets || !updateSets || !createPipeline ||
        !destroyPipeline || !createCmdPool || !destroyCmdPool || !allocCmd ||
        !beginCmd || !endCmd || !barrier || !bindPipeline || !bindSets || !dispatch ||
        !createFence || !destroyFence || !submit || !waitFences || !idle)
        return "Compute test: FAIL (missing Vulkan device entry point)\n";

    constexpr uint32_t count = 4096;
    constexpr VkDeviceSize size = count * sizeof(uint32_t);
    VkBuffer buffer = VK_NULL_HANDLE; VkDeviceMemory memory = VK_NULL_HANDLE;
    VkShaderModule module = VK_NULL_HANDLE; VkDescriptorSetLayout dsl = VK_NULL_HANDLE;
    VkPipelineLayout pl = VK_NULL_HANDLE; VkDescriptorPool pool = VK_NULL_HANDLE;
    VkPipeline pipeline = VK_NULL_HANDLE; VkCommandPool cp = VK_NULL_HANDLE; VkFence fence = VK_NULL_HANDLE;
    auto cleanup = [&]() {
        if (fence) destroyFence(device, fence, nullptr);
        if (cp) destroyCmdPool(device, cp, nullptr);
        if (pipeline) destroyPipeline(device, pipeline, nullptr);
        if (pool) destroyPool(device, pool, nullptr);
        if (pl) destroyPl(device, pl, nullptr);
        if (dsl) destroyDsl(device, dsl, nullptr);
        if (module) destroyShader(device, module, nullptr);
        if (buffer) destroyBuffer(device, buffer, nullptr);
        if (memory) freeMem(device, memory, nullptr);
    };
    auto fail = [&](const char *step, VkResult r) {
        out << step << ": FAIL (VkResult " << r << ")\n"; cleanup(); return out.str();
    };
    VkResult r;
    VkBufferCreateInfo bci{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO};
    bci.size = size; bci.usage = VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
    bci.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    r = createBuffer(device, &bci, nullptr, &buffer); if (r) return fail("Create storage buffer", r);
    VkMemoryRequirements req{}; getReq(device, buffer, &req);
    VkPhysicalDeviceMemoryProperties mp{}; getMem(physical, &mp);
    uint32_t mt = UINT32_MAX;
    for (uint32_t i=0; i<mp.memoryTypeCount; ++i) {
        auto flags=mp.memoryTypes[i].propertyFlags;
        if ((req.memoryTypeBits & (1u<<i)) &&
            (flags & (VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT)) ==
            (VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT)) { mt=i; break; }
    }
    if (mt==UINT32_MAX) { out << "Host-visible coherent memory: FAIL\n"; cleanup(); return out.str(); }
    VkMemoryAllocateInfo mai{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
    mai.allocationSize=req.size; mai.memoryTypeIndex=mt;
    r=allocMem(device,&mai,nullptr,&memory); if(r) return fail("Allocate buffer memory",r);
    r=bindMem(device,buffer,memory,0); if(r) return fail("Bind buffer memory",r);
    void *mapped=nullptr; r=mapMem(device,memory,0,size,0,&mapped);
    if(r || !mapped) return fail("Map input buffer",r);
    auto *values=static_cast<uint32_t*>(mapped);
    for(uint32_t i=0;i<count;i++) values[i]=0;
    unmapMem(device,memory);

    VkShaderModuleCreateInfo smi{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};
    smi.codeSize=code.size()*sizeof(uint32_t); smi.pCode=code.data();
    r=createShader(device,&smi,nullptr,&module); if(r) return fail("Create compute shader",r);
    VkDescriptorSetLayoutBinding bind{}; bind.binding=0; bind.descriptorType=VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
    bind.descriptorCount=1; bind.stageFlags=VK_SHADER_STAGE_COMPUTE_BIT;
    VkDescriptorSetLayoutCreateInfo dsci{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
    dsci.bindingCount=1; dsci.pBindings=&bind;
    r=createDsl(device,&dsci,nullptr,&dsl); if(r) return fail("Create descriptor layout",r);
    VkPipelineLayoutCreateInfo plci{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
    plci.setLayoutCount=1; plci.pSetLayouts=&dsl;
    r=createPl(device,&plci,nullptr,&pl); if(r) return fail("Create pipeline layout",r);
    VkDescriptorPoolSize ps{VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,1};
    VkDescriptorPoolCreateInfo dpci{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
    dpci.maxSets=1; dpci.poolSizeCount=1; dpci.pPoolSizes=&ps;
    r=createPool(device,&dpci,nullptr,&pool); if(r) return fail("Create descriptor pool",r);
    VkDescriptorSetAllocateInfo dsai{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
    dsai.descriptorPool=pool; dsai.descriptorSetCount=1; dsai.pSetLayouts=&dsl;
    VkDescriptorSet ds=VK_NULL_HANDLE; r=allocSets(device,&dsai,&ds); if(r) return fail("Allocate descriptor set",r);
    VkDescriptorBufferInfo dbi{buffer,0,size};
    VkWriteDescriptorSet wr{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
    wr.dstSet=ds; wr.dstBinding=0; wr.descriptorCount=1;
    wr.descriptorType=VK_DESCRIPTOR_TYPE_STORAGE_BUFFER; wr.pBufferInfo=&dbi;
    updateSets(device,1,&wr,0,nullptr);
    VkPipelineShaderStageCreateInfo stage{VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO};
    stage.stage=VK_SHADER_STAGE_COMPUTE_BIT; stage.module=module; stage.pName="main";
    VkComputePipelineCreateInfo pci{VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO};
    pci.stage=stage; pci.layout=pl;
    r=createPipeline(device,VK_NULL_HANDLE,1,&pci,nullptr,&pipeline); if(r) return fail("Create compute pipeline",r);
    VkCommandPoolCreateInfo cpci{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO}; cpci.queueFamilyIndex=family;
    r=createCmdPool(device,&cpci,nullptr,&cp); if(r) return fail("Create command pool",r);
    VkCommandBufferAllocateInfo cbai{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
    cbai.commandPool=cp; cbai.level=VK_COMMAND_BUFFER_LEVEL_PRIMARY; cbai.commandBufferCount=1;
    VkCommandBuffer cmd=VK_NULL_HANDLE; r=allocCmd(device,&cbai,&cmd); if(r) return fail("Allocate command buffer",r);
    VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
    begin.flags=VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
    r=beginCmd(cmd,&begin); if(r) return fail("Begin command buffer",r);
    VkBufferMemoryBarrier pre{VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
    pre.srcAccessMask=VK_ACCESS_HOST_WRITE_BIT; pre.dstAccessMask=VK_ACCESS_SHADER_READ_BIT|VK_ACCESS_SHADER_WRITE_BIT;
    pre.srcQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED; pre.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
    pre.buffer=buffer; pre.size=size;
    barrier(cmd,VK_PIPELINE_STAGE_HOST_BIT,VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,0,0,nullptr,1,&pre,0,nullptr);
    bindPipeline(cmd,VK_PIPELINE_BIND_POINT_COMPUTE,pipeline);
    bindSets(cmd,VK_PIPELINE_BIND_POINT_COMPUTE,pl,0,1,&ds,0,nullptr);
    dispatch(cmd,count/64,1,1);
    VkBufferMemoryBarrier post{VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
    post.srcAccessMask=VK_ACCESS_SHADER_WRITE_BIT; post.dstAccessMask=VK_ACCESS_HOST_READ_BIT;
    post.srcQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED; post.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
    post.buffer=buffer; post.size=size;
    barrier(cmd,VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,VK_PIPELINE_STAGE_HOST_BIT,0,0,nullptr,1,&post,0,nullptr);
    r=endCmd(cmd); if(r) return fail("End command buffer",r);
    VkFenceCreateInfo fci{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO}; r=createFence(device,&fci,nullptr,&fence);
    if(r) return fail("Create compute fence",r);
    VkSubmitInfo si{VK_STRUCTURE_TYPE_SUBMIT_INFO}; si.commandBufferCount=1; si.pCommandBuffers=&cmd;
    r=submit(queue,1,&si,fence); if(r) return fail("Submit compute workload",r);
    r=waitFences(device,1,&fence,VK_TRUE,UINT64_MAX); if(r) return fail("Wait compute fence",r);
    r=mapMem(device,memory,0,size,0,&mapped); if(r || !mapped) return fail("Map compute readback",r);
    values=static_cast<uint32_t*>(mapped); uint32_t mismatches=0;
    for(uint32_t i=0;i<count;i++) {
        uint32_t x=i%64u, y=i/64u;
        uint32_t expected=(x*4u)|((y*4u)<<8)|(((x^y)*4u)<<16)|0xff000000u;
        if(values[i] != expected) mismatches++;
    }
    out << "Compute dispatch: 64 workgroups x 64 lanes\nReadback: 4096 RGBA pixels\nMismatches: "
        << mismatches << "\nCompute result: " << (mismatches==0 ? "PASS" : "FAIL") << "\n";

    if (window && mismatches == 0) {
        int geometry = ANativeWindow_setBuffersGeometry(window, 64, 64, WINDOW_FORMAT_RGBA_8888);
        if (geometry != 0) {
            out << "Android Surface geometry: FAIL (" << geometry << ")\n";
        } else {
            ANativeWindow_Buffer target{};
            int lockResult = ANativeWindow_lock(window, &target, nullptr);
            if (lockResult != 0) {
                out << "Android Surface lock: FAIL (" << lockResult << ")\n";
            } else {
                bool compatible = target.bits && target.width >= 64 && target.height >= 64 &&
                                  target.stride >= 64 && target.format == WINDOW_FORMAT_RGBA_8888;
                if (compatible) {
                    auto *destination = static_cast<uint8_t *>(target.bits);
                    for (uint32_t y=0; y<64; ++y)
                        std::memcpy(destination + y * target.stride * 4, values + y * 64, 64 * 4);
                }
                int postResult = ANativeWindow_unlockAndPost(window);
                out << "Android Surface CPU blit: "
                    << (compatible && postResult == 0 ? "PASS" : "FAIL")
                    << " (format " << target.format << ", stride " << target.stride
                    << ", post " << postResult << ")\n";
            }
        }
    } else if (!window) {
        out << "Android Surface CPU blit: SKIPPED (no Surface attached)\n";
    }

    unmapMem(device,memory);
    idle(device); cleanup(); return out.str();
}
