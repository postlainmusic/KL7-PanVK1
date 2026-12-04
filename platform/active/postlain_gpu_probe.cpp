#include "platform/active/postlain_active_intelligence.h"
#include <cstdint>
#include <cstring>
#ifdef __ANDROID__
#include <vulkan/vulkan.h>
#include <time.h>
#endif

#ifdef __ANDROID__
namespace {
uint64_t now_ns() {
    timespec t{};
    if(clock_gettime(CLOCK_MONOTONIC,&t)!=0)return 0;
    return static_cast<uint64_t>(t.tv_sec)*1000000000ULL+static_cast<uint64_t>(t.tv_nsec);
}
uint32_t find_memory_type(VkPhysicalDevice gpu,uint32_t bits,VkMemoryPropertyFlags flags) {
    VkPhysicalDeviceMemoryProperties memory{};
    vkGetPhysicalDeviceMemoryProperties(gpu,&memory);
    for(uint32_t i=0;i<memory.memoryTypeCount;++i)
        if((bits & (1u<<i)) &&
           (memory.memoryTypes[i].propertyFlags & flags)==flags)return i;
    return UINT32_MAX;
}
}
#endif

extern "C" plf_status plp_gpu_probe_android(uint32_t mode,plp_gpu_probe* out) {
    if(!out || out->struct_size!=sizeof(*out) || mode>PLP_GPU_TRANSFER)
        return PLF_INVALID_ARGUMENT;
#ifdef __ANDROID__
    plp_gpu_probe result{};result.struct_size=sizeof(result);result.mode=mode;
    VkApplicationInfo app{};app.sType=VK_STRUCTURE_TYPE_APPLICATION_INFO;
    app.pApplicationName="POSTLAIN GPU diagnostic";app.apiVersion=VK_API_VERSION_1_0;
    VkInstanceCreateInfo create{};create.sType=VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    create.pApplicationInfo=&app;
    VkInstance instance=VK_NULL_HANDLE;
    if(vkCreateInstance(&create,nullptr,&instance)!=VK_SUCCESS)return PLF_NOT_FOUND;
    plf_status status=PLF_NOT_FOUND;
    VkDevice device=VK_NULL_HANDLE;
    VkBuffer src=VK_NULL_HANDLE,dst=VK_NULL_HANDLE;
    VkDeviceMemory srcmem=VK_NULL_HANDLE,dstmem=VK_NULL_HANDLE;
    VkCommandPool pool=VK_NULL_HANDLE;
    VkCommandBuffer cmd=VK_NULL_HANDLE;
    VkFence fence=VK_NULL_HANDLE;
    VkQueryPool queries=VK_NULL_HANDLE;
    do {
        uint32_t count=0;
        if(vkEnumeratePhysicalDevices(instance,&count,nullptr)!=VK_SUCCESS ||
           !count || count>16)break;
        VkPhysicalDevice gpus[16]{};
        if(vkEnumeratePhysicalDevices(instance,&count,gpus)!=VK_SUCCESS || !count)break;
        VkPhysicalDevice gpu=gpus[0];
        result.device_seen=1;
        uint32_t families=0;
        vkGetPhysicalDeviceQueueFamilyProperties(gpu,&families,nullptr);
        if(!families || families>64) { status=PLF_OK;break; }
        VkQueueFamilyProperties props[64]{};
        vkGetPhysicalDeviceQueueFamilyProperties(gpu,&families,props);
        uint32_t family=UINT32_MAX;
        for(uint32_t i=0;i<families;++i)
            if(props[i].queueCount &&
               (props[i].queueFlags & (VK_QUEUE_TRANSFER_BIT|VK_QUEUE_GRAPHICS_BIT|VK_QUEUE_COMPUTE_BIT))) {
                family=i;break;
            }
        if(family==UINT32_MAX){status=PLF_OK;break;}
        result.transfer_supported=1;
        result.timestamp_valid_bits=props[family].timestampValidBits;
        VkPhysicalDeviceProperties gpu_props{};vkGetPhysicalDeviceProperties(gpu,&gpu_props);
        const bool can_timestamp=props[family].timestampValidBits &&
                                  gpu_props.limits.timestampPeriod>0;
        result.timestamp_supported=can_timestamp?1U:0U;
        if(mode==PLP_GPU_QUERY_ONLY){status=PLF_OK;break;}
        const float priority=1.0f;
        VkDeviceQueueCreateInfo queue{};queue.sType=VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
        queue.queueFamilyIndex=family;queue.queueCount=1;queue.pQueuePriorities=&priority;
        VkDeviceCreateInfo devinfo{};devinfo.sType=VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
        devinfo.queueCreateInfoCount=1;devinfo.pQueueCreateInfos=&queue;
        if(vkCreateDevice(gpu,&devinfo,nullptr,&device)!=VK_SUCCESS)break;
        VkQueue q=VK_NULL_HANDLE;vkGetDeviceQueue(device,family,0,&q);
        if(!q)break;
        constexpr VkDeviceSize size=4096;
        auto buffer=[&](VkBuffer* handle,VkDeviceMemory* memory)->bool {
            VkBufferCreateInfo b{};b.sType=VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
            b.size=size;b.usage=VK_BUFFER_USAGE_TRANSFER_SRC_BIT|VK_BUFFER_USAGE_TRANSFER_DST_BIT;
            b.sharingMode=VK_SHARING_MODE_EXCLUSIVE;
            if(vkCreateBuffer(device,&b,nullptr,handle)!=VK_SUCCESS)return false;
            VkMemoryRequirements req{};vkGetBufferMemoryRequirements(device,*handle,&req);
            const uint32_t mt=find_memory_type(gpu,req.memoryTypeBits,
                                                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|
                                                VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
            if(mt==UINT32_MAX)return false;
            VkMemoryAllocateInfo alloc{};alloc.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
            alloc.allocationSize=req.size;alloc.memoryTypeIndex=mt;
            if(vkAllocateMemory(device,&alloc,nullptr,memory)!=VK_SUCCESS)return false;
            return vkBindBufferMemory(device,*handle,*memory,0)==VK_SUCCESS;
        };
        if(!buffer(&src,&srcmem)||!buffer(&dst,&dstmem))break;
        void* mapped=nullptr;
        if(vkMapMemory(device,srcmem,0,size,0,&mapped)!=VK_SUCCESS)break;
        for(uint32_t i=0;i<size;++i)static_cast<uint8_t*>(mapped)[i]=static_cast<uint8_t>(i^0xa5);
        vkUnmapMemory(device,srcmem);
        if(can_timestamp) {
            VkQueryPoolCreateInfo info{};info.sType=VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO;
            info.queryType=VK_QUERY_TYPE_TIMESTAMP;info.queryCount=2;
            if(vkCreateQueryPool(device,&info,nullptr,&queries)!=VK_SUCCESS)
                queries=VK_NULL_HANDLE; /* Optional timestamp, never fake support. */
        }
        VkCommandPoolCreateInfo pc{};pc.sType=VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
        pc.queueFamilyIndex=family;
        if(vkCreateCommandPool(device,&pc,nullptr,&pool)!=VK_SUCCESS)break;
        VkCommandBufferAllocateInfo ca{};ca.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
        ca.commandPool=pool;ca.level=VK_COMMAND_BUFFER_LEVEL_PRIMARY;ca.commandBufferCount=1;
        if(vkAllocateCommandBuffers(device,&ca,&cmd)!=VK_SUCCESS)break;
        VkCommandBufferBeginInfo begin{};begin.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
        if(vkBeginCommandBuffer(cmd,&begin)!=VK_SUCCESS)break;
        /* A newly created query pool MUST be reset before its first timestamp.
         * vkCmdResetQueryPool is core Vulkan 1.0 (host vkResetQueryPool is not). */
        if(queries) {
            vkCmdResetQueryPool(cmd,queries,0,2);
            vkCmdWriteTimestamp(cmd,VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,queries,0);
        }
        VkBufferMemoryBarrier before{};
        before.sType=VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER;
        before.srcAccessMask=VK_ACCESS_HOST_WRITE_BIT;
        before.dstAccessMask=VK_ACCESS_TRANSFER_READ_BIT;
        before.srcQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        before.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        before.buffer=src;before.offset=0;before.size=size;
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_HOST_BIT,VK_PIPELINE_STAGE_TRANSFER_BIT,
                             0,0,nullptr,1,&before,0,nullptr);
        VkBufferCopy copy{};copy.size=size;
        vkCmdCopyBuffer(cmd,src,dst,1,&copy);
        VkBufferMemoryBarrier after{};
        after.sType=VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER;
        after.srcAccessMask=VK_ACCESS_TRANSFER_WRITE_BIT;
        after.dstAccessMask=VK_ACCESS_HOST_READ_BIT;
        after.srcQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        after.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
        after.buffer=dst;after.offset=0;after.size=size;
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_TRANSFER_BIT,VK_PIPELINE_STAGE_HOST_BIT,
                             0,0,nullptr,1,&after,0,nullptr);
        if(queries)vkCmdWriteTimestamp(cmd,VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,queries,1);
        if(vkEndCommandBuffer(cmd)!=VK_SUCCESS)break;
        VkFenceCreateInfo fc{};fc.sType=VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
        if(vkCreateFence(device,&fc,nullptr,&fence)!=VK_SUCCESS)break;
        VkSubmitInfo submit{};submit.sType=VK_STRUCTURE_TYPE_SUBMIT_INFO;
        submit.commandBufferCount=1;submit.pCommandBuffers=&cmd;
        const uint64_t start=now_ns();
        if(!start || vkQueueSubmit(q,1,&submit,fence)!=VK_SUCCESS)break;
        const VkResult waited=vkWaitForFences(device,1,&fence,VK_TRUE,2000000000ULL);
        const uint64_t finish=now_ns();
        if(waited!=VK_SUCCESS || finish<start)break;
        result.fence_complete=1;result.fence_wall_ns=finish-start;
        if(queries) {
            uint64_t ticks[2]{};
            if(vkGetQueryPoolResults(device,queries,0,2,sizeof(ticks),ticks,sizeof(uint64_t),
                                     VK_QUERY_RESULT_64_BIT)==VK_SUCCESS) {
                const uint32_t bits=result.timestamp_valid_bits;
                const uint64_t mask=bits>=64?UINT64_MAX:((1ULL<<bits)-1ULL);
                const uint64_t elapsed=(ticks[1]-ticks[0])&mask;
                const double ns=static_cast<double>(elapsed)*gpu_props.limits.timestampPeriod;
                if(ns>=0.0 && ns<static_cast<double>(UINT64_MAX)) {
                    result.gpu_elapsed_ns=static_cast<uint64_t>(ns);
                    result.gpu_time_source=PLP_GPU_TIME_TIMESTAMP;
                }
            }
        }
        mapped=nullptr;
        if(vkMapMemory(device,dstmem,0,size,0,&mapped)!=VK_SUCCESS)break;
        result.checksum_valid=1;
        for(uint32_t i=0;i<size;++i) {
            if(static_cast<uint8_t*>(mapped)[i]!=static_cast<uint8_t>(i^0xa5)) {
                result.checksum_valid=0;break;
            }
        }
        vkUnmapMemory(device,dstmem);
        if(!result.checksum_valid)break;
        result.bytes_verified=size;
        status=PLF_OK;
    }while(false);
    if(device) {
        if(fence && !result.fence_complete) {
            /* Queue submission may have been accepted even if the bounded wait
             * timed out. Never free referenced GPU memory while it is in use. */
            /* Cleanup cannot legally free in-flight device resources. A lost
             * Vulkan driver may block here even though the fence wait was
             * bounded; caller should isolate untrusted GPU work in a process. */
            (void)vkDeviceWaitIdle(device);
        }
        if(fence)vkDestroyFence(device,fence,nullptr);
        if(queries)vkDestroyQueryPool(device,queries,nullptr);
        if(pool)vkDestroyCommandPool(device,pool,nullptr);
        if(src)vkDestroyBuffer(device,src,nullptr);
        if(dst)vkDestroyBuffer(device,dst,nullptr);
        if(srcmem)vkFreeMemory(device,srcmem,nullptr);
        if(dstmem)vkFreeMemory(device,dstmem,nullptr);
        vkDestroyDevice(device,nullptr);
    }
    vkDestroyInstance(instance,nullptr);
    if(status==PLF_OK)*out=result;
    return status;
#else
    return PLF_NOT_FOUND;
#endif
}
