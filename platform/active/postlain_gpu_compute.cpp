#include "platform/active/postlain_active_intelligence.h"
#include <cstdint>
#ifdef __ANDROID__
#include "platform/active/shaders/postlain_checksum_spirv.h"
#include <vulkan/vulkan.h>
#include <time.h>
#include <cstring>
#include <cmath>
#endif

#ifdef __ANDROID__
namespace {
uint64_t gpu_now_ns() {
    timespec t{};
    if(clock_gettime(CLOCK_MONOTONIC,&t)!=0)return 0;
    return static_cast<uint64_t>(t.tv_sec)*1000000000ULL+
           static_cast<uint64_t>(t.tv_nsec);
}
uint32_t gpu_compute_memory_type(VkPhysicalDevice gpu,uint32_t bits,
                                 VkMemoryPropertyFlags required) {
    VkPhysicalDeviceMemoryProperties props{};
    vkGetPhysicalDeviceMemoryProperties(gpu,&props);
    for(uint32_t i=0;i<props.memoryTypeCount;++i)
        if((bits&(1u<<i)) &&
           (props.memoryTypes[i].propertyFlags&required)==required)return i;
    return UINT32_MAX;
}
}
#endif

extern "C" plf_status plp_gpu_compute_android(uint32_t mode,plp_gpu_compute_probe* out) {
    if(!out || out->struct_size!=sizeof(*out) || mode>PLP_GPU_COMPUTE_RUN)
        return PLF_INVALID_ARGUMENT;
#ifdef __ANDROID__
    static_assert(postlain_compute_spirv::words[0]==0x07230203U);
    plp_gpu_compute_probe result{};result.struct_size=sizeof(result);
    VkInstance instance=VK_NULL_HANDLE;
    VkApplicationInfo app{};
    app.sType=VK_STRUCTURE_TYPE_APPLICATION_INFO;
    app.pApplicationName="POSTLAIN Vulkan compute verification";
    app.apiVersion=VK_API_VERSION_1_0;
    VkInstanceCreateInfo instance_info{};
    instance_info.sType=VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    instance_info.pApplicationInfo=&app;
    if(vkCreateInstance(&instance_info,nullptr,&instance)!=VK_SUCCESS)
        return PLF_NOT_FOUND;
    VkDevice device=VK_NULL_HANDLE;
    VkBuffer buffer=VK_NULL_HANDLE;
    VkDeviceMemory memory=VK_NULL_HANDLE;
    VkDescriptorSetLayout set_layout=VK_NULL_HANDLE;
    VkPipelineLayout pipeline_layout=VK_NULL_HANDLE;
    VkShaderModule shader=VK_NULL_HANDLE;
    VkPipeline pipeline=VK_NULL_HANDLE;
    VkDescriptorPool descriptors=VK_NULL_HANDLE;
    VkCommandPool command_pool=VK_NULL_HANDLE;
    VkFence fence=VK_NULL_HANDLE;
    VkQueryPool timestamps=VK_NULL_HANDLE;
    bool submitted=false;
    plf_status status=PLF_NOT_FOUND;
    do {
        uint32_t gpu_count=0;
        if(vkEnumeratePhysicalDevices(instance,&gpu_count,nullptr)!=VK_SUCCESS ||
           gpu_count==0 || gpu_count>16)break;
        VkPhysicalDevice gpus[16]{};
        if(vkEnumeratePhysicalDevices(instance,&gpu_count,gpus)!=VK_SUCCESS ||
           gpu_count==0)break;
        const VkPhysicalDevice gpu=gpus[0];
        result.device_seen=1;
        VkPhysicalDeviceProperties props{};
        vkGetPhysicalDeviceProperties(gpu,&props);
        uint32_t family_count=0;
        vkGetPhysicalDeviceQueueFamilyProperties(gpu,&family_count,nullptr);
        if(!family_count || family_count>64) {
            status=PLF_OK;break;
        }
        VkQueueFamilyProperties families[64]{};
        vkGetPhysicalDeviceQueueFamilyProperties(gpu,&family_count,families);
        uint32_t family=UINT32_MAX;
        for(uint32_t i=0;i<family_count;++i)
            if(families[i].queueCount &&
               (families[i].queueFlags&VK_QUEUE_COMPUTE_BIT)) {
                family=i;break;
            }
        if(family==UINT32_MAX ||
           props.limits.maxComputeWorkGroupInvocations<64 ||
           props.limits.maxComputeWorkGroupSize[0]<64 ||
           props.limits.maxComputeWorkGroupCount[0]<4 ||
           props.limits.maxStorageBufferRange<1024) {
            status=PLF_OK;break;
        }
        result.compute_supported=1;
        const uint32_t valid_bits=families[family].timestampValidBits;
        result.timestamp_valid_bits=valid_bits;
        const bool can_timestamp=valid_bits && props.limits.timestampPeriod>0;
        result.timestamp_supported=can_timestamp?1U:0U;
        if(mode==PLP_GPU_COMPUTE_QUERY_ONLY) {
            status=PLF_OK;break;
        }
        const float priority=1.0f;
        VkDeviceQueueCreateInfo queue_info{};
        queue_info.sType=VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
        queue_info.queueFamilyIndex=family;
        queue_info.queueCount=1;
        queue_info.pQueuePriorities=&priority;
        VkDeviceCreateInfo device_info{};
        device_info.sType=VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
        device_info.queueCreateInfoCount=1;
        device_info.pQueueCreateInfos=&queue_info;
        if(vkCreateDevice(gpu,&device_info,nullptr,&device)!=VK_SUCCESS)break;
        VkQueue queue=VK_NULL_HANDLE;
        vkGetDeviceQueue(device,family,0,&queue);
        if(!queue)break;

        constexpr VkDeviceSize bytes=256U*sizeof(uint32_t);
        VkBufferCreateInfo buffer_info{};
        buffer_info.sType=VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
        buffer_info.size=bytes;
        buffer_info.usage=VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
        buffer_info.sharingMode=VK_SHARING_MODE_EXCLUSIVE;
        if(vkCreateBuffer(device,&buffer_info,nullptr,&buffer)!=VK_SUCCESS)break;
        VkMemoryRequirements requirements{};
        vkGetBufferMemoryRequirements(device,buffer,&requirements);
        const uint32_t memory_type=gpu_compute_memory_type(
            gpu,requirements.memoryTypeBits,
            VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
        if(memory_type==UINT32_MAX)break;
        VkMemoryAllocateInfo allocation{};
        allocation.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
        allocation.allocationSize=requirements.size;
        allocation.memoryTypeIndex=memory_type;
        if(vkAllocateMemory(device,&allocation,nullptr,&memory)!=VK_SUCCESS)break;
        if(vkBindBufferMemory(device,buffer,memory,0)!=VK_SUCCESS)break;
        void* mapped=nullptr;
        if(vkMapMemory(device,memory,0,bytes,0,&mapped)!=VK_SUCCESS)break;
        std::memset(mapped,0,static_cast<size_t>(bytes));
        vkUnmapMemory(device,memory);

        VkDescriptorSetLayoutBinding binding{};
        binding.binding=0;
        binding.descriptorType=VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        binding.descriptorCount=1;
        binding.stageFlags=VK_SHADER_STAGE_COMPUTE_BIT;
        VkDescriptorSetLayoutCreateInfo set_info{};
        set_info.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
        set_info.bindingCount=1;
        set_info.pBindings=&binding;
        if(vkCreateDescriptorSetLayout(device,&set_info,nullptr,&set_layout)!=VK_SUCCESS)break;
        VkPipelineLayoutCreateInfo layout_info{};
        layout_info.sType=VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
        layout_info.setLayoutCount=1;
        layout_info.pSetLayouts=&set_layout;
        if(vkCreatePipelineLayout(device,&layout_info,nullptr,&pipeline_layout)!=VK_SUCCESS)
            break;

        VkShaderModuleCreateInfo shader_info{};
        shader_info.sType=VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
        shader_info.codeSize=sizeof(postlain_compute_spirv::words);
        shader_info.pCode=postlain_compute_spirv::words;
        if(vkCreateShaderModule(device,&shader_info,nullptr,&shader)!=VK_SUCCESS)break;
        VkPipelineShaderStageCreateInfo stage{};
        stage.sType=VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        stage.stage=VK_SHADER_STAGE_COMPUTE_BIT;
        stage.module=shader;
        stage.pName="main";
        VkComputePipelineCreateInfo compute{};
        compute.sType=VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO;
        compute.stage=stage;
        compute.layout=pipeline_layout;
        if(vkCreateComputePipelines(device,VK_NULL_HANDLE,1,&compute,nullptr,&pipeline)
             !=VK_SUCCESS)break;

        VkDescriptorPoolSize descriptor_size{};
        descriptor_size.type=VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        descriptor_size.descriptorCount=1;
        VkDescriptorPoolCreateInfo descriptor_info{};
        descriptor_info.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO;
        descriptor_info.maxSets=1;
        descriptor_info.poolSizeCount=1;
        descriptor_info.pPoolSizes=&descriptor_size;
        if(vkCreateDescriptorPool(device,&descriptor_info,nullptr,&descriptors)!=VK_SUCCESS)
            break;
        VkDescriptorSetAllocateInfo descriptor_alloc{};
        descriptor_alloc.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO;
        descriptor_alloc.descriptorPool=descriptors;
        descriptor_alloc.descriptorSetCount=1;
        descriptor_alloc.pSetLayouts=&set_layout;
        VkDescriptorSet descriptor_set=VK_NULL_HANDLE;
        if(vkAllocateDescriptorSets(device,&descriptor_alloc,&descriptor_set)!=VK_SUCCESS)
            break;
        VkDescriptorBufferInfo buffer_descriptor{};
        buffer_descriptor.buffer=buffer;
        buffer_descriptor.offset=0;
        buffer_descriptor.range=bytes;
        VkWriteDescriptorSet write{};
        write.sType=VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
        write.dstSet=descriptor_set;
        write.dstBinding=0;
        write.descriptorType=VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        write.descriptorCount=1;
        write.pBufferInfo=&buffer_descriptor;
        vkUpdateDescriptorSets(device,1,&write,0,nullptr);
        if(can_timestamp) {
            VkQueryPoolCreateInfo query_info{};
            query_info.sType=VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO;
            query_info.queryType=VK_QUERY_TYPE_TIMESTAMP;
            query_info.queryCount=2;
            if(vkCreateQueryPool(device,&query_info,nullptr,&timestamps)!=VK_SUCCESS)
                timestamps=VK_NULL_HANDLE;
        }
        VkCommandPoolCreateInfo command_info{};
        command_info.sType=VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
        command_info.queueFamilyIndex=family;
        if(vkCreateCommandPool(device,&command_info,nullptr,&command_pool)!=VK_SUCCESS)
            break;
        VkCommandBufferAllocateInfo command_alloc{};
        command_alloc.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
        command_alloc.commandPool=command_pool;
        command_alloc.level=VK_COMMAND_BUFFER_LEVEL_PRIMARY;
        command_alloc.commandBufferCount=1;
        VkCommandBuffer cmd=VK_NULL_HANDLE;
        if(vkAllocateCommandBuffers(device,&command_alloc,&cmd)!=VK_SUCCESS)break;
        VkCommandBufferBeginInfo begin{};
        begin.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
        if(vkBeginCommandBuffer(cmd,&begin)!=VK_SUCCESS)break;
        if(timestamps) {
            vkCmdResetQueryPool(cmd,timestamps,0,2);
            vkCmdWriteTimestamp(cmd,VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,timestamps,0);
        }
        vkCmdBindPipeline(cmd,VK_PIPELINE_BIND_POINT_COMPUTE,pipeline);
        vkCmdBindDescriptorSets(cmd,VK_PIPELINE_BIND_POINT_COMPUTE,
                                pipeline_layout,0,1,&descriptor_set,0,nullptr);
        vkCmdDispatch(cmd,4,1,1);
        VkBufferMemoryBarrier host_read{};
        host_read.sType=VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER;
        host_read.srcAccessMask=VK_ACCESS_SHADER_WRITE_BIT;
        host_read.dstAccessMask=VK_ACCESS_HOST_READ_BIT;
        host_read.srcQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        host_read.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        host_read.buffer=buffer;
        host_read.offset=0;host_read.size=bytes;
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                             VK_PIPELINE_STAGE_HOST_BIT,0,
                             0,nullptr,1,&host_read,0,nullptr);
        if(timestamps)
            vkCmdWriteTimestamp(cmd,VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,timestamps,1);
        if(vkEndCommandBuffer(cmd)!=VK_SUCCESS)break;

        VkFenceCreateInfo fence_info{};
        fence_info.sType=VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
        if(vkCreateFence(device,&fence_info,nullptr,&fence)!=VK_SUCCESS)break;
        VkSubmitInfo submit{};
        submit.sType=VK_STRUCTURE_TYPE_SUBMIT_INFO;
        submit.commandBufferCount=1;
        submit.pCommandBuffers=&cmd;
        const uint64_t begin_ns=gpu_now_ns();
        if(!begin_ns || vkQueueSubmit(queue,1,&submit,fence)!=VK_SUCCESS)break;
        submitted=true;
        const VkResult waited=vkWaitForFences(device,1,&fence,VK_TRUE,2000000000ULL);
        const uint64_t end_ns=gpu_now_ns();
        if(waited!=VK_SUCCESS || end_ns<begin_ns)break;
        result.fence_wall_ns=end_ns-begin_ns;
        submitted=false; /* fence signals completion; no in-flight resources */
        if(timestamps) {
            uint64_t ticks[2]{};
            const VkResult read=vkGetQueryPoolResults(device,timestamps,0,2,
                sizeof(ticks),ticks,sizeof(uint64_t),VK_QUERY_RESULT_64_BIT);
            if(read==VK_SUCCESS) {
                const uint64_t mask=valid_bits>=64?UINT64_MAX:
                                    ((1ULL<<valid_bits)-1ULL);
                const uint64_t elapsed=(ticks[1]-ticks[0])&mask;
                const double nanoseconds=static_cast<double>(elapsed)*
                                         props.limits.timestampPeriod;
                if(std::isfinite(nanoseconds) && nanoseconds>=0.0 &&
                   nanoseconds<static_cast<double>(UINT64_MAX)) {
                    result.gpu_elapsed_ns=static_cast<uint64_t>(nanoseconds);
                    result.gpu_time_source=PLP_GPU_TIME_TIMESTAMP;
                }
            }
        }
        mapped=nullptr;
        if(vkMapMemory(device,memory,0,bytes,0,&mapped)!=VK_SUCCESS)break;
        bool correct=true;
        auto* written=static_cast<const uint32_t*>(mapped);
        for(uint32_t i=0;i<256U;++i)
            if(written[i]!=(i^0xa5a5a5a5U)) {
                correct=false;break;
            }
        vkUnmapMemory(device,memory);
        if(!correct)break;
        result.executed=1;
        result.checksum_valid=1;
        result.bytes_verified=bytes;
        result.invocations_verified=256;
        status=PLF_OK;
    } while(false);
    if(device) {
        if(submitted) {
            /* A timed-out fence does not guarantee a driver is idle. Never
             * free referenced memory without synchronization. A stuck driver
             * can block vkDeviceWaitIdle; production callers should isolate
             * risky GPU execution from their long-lived application process. */
            (void)vkDeviceWaitIdle(device);
        }
        if(fence)vkDestroyFence(device,fence,nullptr);
        if(timestamps)vkDestroyQueryPool(device,timestamps,nullptr);
        if(command_pool)vkDestroyCommandPool(device,command_pool,nullptr);
        if(descriptors)vkDestroyDescriptorPool(device,descriptors,nullptr);
        if(pipeline)vkDestroyPipeline(device,pipeline,nullptr);
        if(shader)vkDestroyShaderModule(device,shader,nullptr);
        if(pipeline_layout)vkDestroyPipelineLayout(device,pipeline_layout,nullptr);
        if(set_layout)vkDestroyDescriptorSetLayout(device,set_layout,nullptr);
        if(buffer)vkDestroyBuffer(device,buffer,nullptr);
        if(memory)vkFreeMemory(device,memory,nullptr);
        vkDestroyDevice(device,nullptr);
    }
    vkDestroyInstance(instance,nullptr);
    if(status==PLF_OK)*out=result;
    return status;
#else
    return PLF_NOT_FOUND;
#endif
}
