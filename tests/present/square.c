/* Stands in for the game process: renders with Vulkan into AHardwareBuffers and hands them to the app over
 * BBA's frame protocol (bb_present_proto.h), as libbbgpu's vk_swapchain_ahb.cpp does. No shaders: the picture
 * is made of clears. A blue background, an orange square in the middle and a small white one that moves.
 *   square FRAMES FIFO HOLD_SECONDS     (BB_PRESENT_SOCKET: the app's socket) */
#define VK_USE_PLATFORM_ANDROID_KHR
#include <android/hardware_buffer.h>
#include <poll.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/un.h>
#include <time.h>
#include <vulkan/vulkan.h>
#include "bb_present_proto.h"

enum { W=1280, H=720, COUNT=3 };
#define VK(call) do { const VkResult r_=(call); if (r_) { printf("FAIL  %s: VkResult %d\n",#call,r_); exit(1); } } while (0)
#define NEED(ok, ...) do { if (!(ok)) { printf("FAIL  "); printf(__VA_ARGS__); putchar('\n'); exit(1); } } while (0)

typedef struct {
    AHardwareBuffer *ahb;
    VkImage image;
    VkDeviceMemory memory;
    VkImageView view;
    VkCommandBuffer commands;
    VkFence fence;
    VkSemaphore acquired, ready;
    int release_fd, free;
} Slot;
static Slot slots[COUNT];
static VkPhysicalDevice gpu;
static VkDevice device;
static VkQueue queue;
static uint32_t family;
static int sock;
static PFN_vkImportSemaphoreFdKHR import_semaphore;
static PFN_vkGetSemaphoreFdKHR export_semaphore;
static PFN_vkGetAndroidHardwareBufferPropertiesANDROID buffer_properties;
/* Vulkan 1.3: not among API 30's libvulkan exports. */
static PFN_vkCmdPipelineBarrier2 cmd_barrier;
static PFN_vkCmdBeginRendering cmd_begin;
static PFN_vkCmdEndRendering cmd_end;

static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC,&t); return (double)t.tv_sec+(double)t.tv_nsec/1e9; }
static uint32_t memory_type(uint32_t bits, VkMemoryPropertyFlags wanted) {
    VkPhysicalDeviceMemoryProperties m;
    vkGetPhysicalDeviceMemoryProperties(gpu,&m);
    for (uint32_t i=0;i<m.memoryTypeCount;++i) if ((bits>>i&1) && (m.memoryTypes[i].propertyFlags&wanted)==wanted) return i;
    NEED(0,"no memory type for bits %#x",bits);
}
static void start_vulkan(void) {
    const VkApplicationInfo app={VK_STRUCTURE_TYPE_APPLICATION_INFO,.apiVersion=VK_API_VERSION_1_3};
    VkInstance instance;
    VK(vkCreateInstance(&(VkInstanceCreateInfo){VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO,.pApplicationInfo=&app},NULL,&instance));
    uint32_t n=1;
    vkEnumeratePhysicalDevices(instance,&n,&gpu);
    NEED(n,"no Vulkan device");
    VkPhysicalDeviceProperties properties;
    vkGetPhysicalDeviceProperties(gpu,&properties);
    printf("INFO  %s, Vulkan %u.%u.%u\n",properties.deviceName,VK_API_VERSION_MAJOR(properties.apiVersion),
           VK_API_VERSION_MINOR(properties.apiVersion),VK_API_VERSION_PATCH(properties.apiVersion));
    VkQueueFamilyProperties families[16];
    n=16;
    vkGetPhysicalDeviceQueueFamilyProperties(gpu,&n,families);
    while (family<n && !(families[family].queueFlags&VK_QUEUE_GRAPHICS_BIT)) ++family;
    NEED(family<n,"no graphics queue");
    static const char *const extensions[]={"VK_ANDROID_external_memory_android_hardware_buffer","VK_EXT_queue_family_foreign","VK_KHR_external_semaphore_fd"};
    const float priority=1;
    const VkDeviceQueueCreateInfo queue_info={VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO,.queueFamilyIndex=family,.queueCount=1,.pQueuePriorities=&priority};
    VkPhysicalDeviceVulkan13Features features={VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES,.dynamicRendering=1,.synchronization2=1};
    VK(vkCreateDevice(gpu,&(VkDeviceCreateInfo){VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO,&features,.queueCreateInfoCount=1,.pQueueCreateInfos=&queue_info,
        .enabledExtensionCount=3,.ppEnabledExtensionNames=extensions},NULL,&device));
    vkGetDeviceQueue(device,family,0,&queue);
    import_semaphore=(PFN_vkImportSemaphoreFdKHR)vkGetDeviceProcAddr(device,"vkImportSemaphoreFdKHR");
    export_semaphore=(PFN_vkGetSemaphoreFdKHR)vkGetDeviceProcAddr(device,"vkGetSemaphoreFdKHR");
    buffer_properties=(PFN_vkGetAndroidHardwareBufferPropertiesANDROID)vkGetDeviceProcAddr(device,"vkGetAndroidHardwareBufferPropertiesANDROID");
    cmd_barrier=(PFN_vkCmdPipelineBarrier2)vkGetDeviceProcAddr(device,"vkCmdPipelineBarrier2");
    cmd_begin=(PFN_vkCmdBeginRendering)vkGetDeviceProcAddr(device,"vkCmdBeginRendering");
    cmd_end=(PFN_vkCmdEndRendering)vkGetDeviceProcAddr(device,"vkCmdEndRendering");
    NEED(import_semaphore && export_semaphore && buffer_properties && cmd_barrier && cmd_begin && cmd_end,"missing Vulkan functions");
}
static void make_slot(Slot *s, VkCommandPool pool) {
    const AHardwareBuffer_Desc desc={.width=W,.height=H,.layers=1,.format=AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM,
        .usage=AHARDWAREBUFFER_USAGE_GPU_COLOR_OUTPUT|AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE|AHARDWAREBUFFER_USAGE_COMPOSER_OVERLAY};
    NEED(!AHardwareBuffer_allocate(&desc,&s->ahb),"AHardwareBuffer_allocate");
    VkAndroidHardwareBufferFormatPropertiesANDROID format={VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_FORMAT_PROPERTIES_ANDROID};
    VkAndroidHardwareBufferPropertiesANDROID p={VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_PROPERTIES_ANDROID,&format};
    VK(buffer_properties(device,s->ahb,&p));
    NEED(format.format==VK_FORMAT_R8G8B8A8_UNORM,"the buffer's Vulkan format is %d",format.format);
    const VkExternalMemoryImageCreateInfo external={VK_STRUCTURE_TYPE_EXTERNAL_MEMORY_IMAGE_CREATE_INFO,.handleTypes=VK_EXTERNAL_MEMORY_HANDLE_TYPE_ANDROID_HARDWARE_BUFFER_BIT_ANDROID};
    VK(vkCreateImage(device,&(VkImageCreateInfo){VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO,&external,.imageType=VK_IMAGE_TYPE_2D,.format=format.format,
        .extent={W,H,1},.mipLevels=1,.arrayLayers=1,.samples=VK_SAMPLE_COUNT_1_BIT,
        .usage=VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT|VK_IMAGE_USAGE_TRANSFER_SRC_BIT|VK_IMAGE_USAGE_TRANSFER_DST_BIT|VK_IMAGE_USAGE_SAMPLED_BIT},NULL,&s->image));
    const VkMemoryDedicatedAllocateInfo dedicated={VK_STRUCTURE_TYPE_MEMORY_DEDICATED_ALLOCATE_INFO,.image=s->image};
    const VkImportAndroidHardwareBufferInfoANDROID import={VK_STRUCTURE_TYPE_IMPORT_ANDROID_HARDWARE_BUFFER_INFO_ANDROID,&dedicated,s->ahb};
    VK(vkAllocateMemory(device,&(VkMemoryAllocateInfo){VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO,&import,p.allocationSize,memory_type(p.memoryTypeBits,0)},NULL,&s->memory));
    VK(vkBindImageMemory(device,s->image,s->memory,0));
    VK(vkCreateImageView(device,&(VkImageViewCreateInfo){VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO,.image=s->image,.viewType=VK_IMAGE_VIEW_TYPE_2D,.format=format.format,
        .subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1}},NULL,&s->view));
    VK(vkAllocateCommandBuffers(device,&(VkCommandBufferAllocateInfo){VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO,.commandPool=pool,.commandBufferCount=1},&s->commands));
    VK(vkCreateFence(device,&(VkFenceCreateInfo){VK_STRUCTURE_TYPE_FENCE_CREATE_INFO,.flags=VK_FENCE_CREATE_SIGNALED_BIT},NULL,&s->fence));
    VK(vkCreateSemaphore(device,&(VkSemaphoreCreateInfo){VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO},NULL,&s->acquired));
    const VkExportSemaphoreCreateInfo export={VK_STRUCTURE_TYPE_EXPORT_SEMAPHORE_CREATE_INFO,.handleTypes=VK_EXTERNAL_SEMAPHORE_HANDLE_TYPE_SYNC_FD_BIT};
    VK(vkCreateSemaphore(device,&(VkSemaphoreCreateInfo){VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO,&export},NULL,&s->ready));
    s->release_fd=-1;
    s->free=1;
}
static void barrier(VkCommandBuffer c, VkImage image, VkImageLayout from, VkImageLayout to, uint32_t from_queue, uint32_t to_queue) {
    const VkImageMemoryBarrier2 b={VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER_2,.srcStageMask=VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT,.srcAccessMask=VK_ACCESS_2_MEMORY_WRITE_BIT,
        .dstStageMask=VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT,.dstAccessMask=VK_ACCESS_2_MEMORY_READ_BIT|VK_ACCESS_2_MEMORY_WRITE_BIT,.oldLayout=from,.newLayout=to,
        .srcQueueFamilyIndex=from_queue,.dstQueueFamilyIndex=to_queue,.image=image,.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1}};
    cmd_barrier(c,&(VkDependencyInfo){VK_STRUCTURE_TYPE_DEPENDENCY_INFO,.imageMemoryBarrierCount=1,.pImageMemoryBarriers=&b});
}
static void clear(VkCommandBuffer c, int x, int y, int w, int h, float r, float g, float b) {
    const VkClearAttachment what={VK_IMAGE_ASPECT_COLOR_BIT,0,{.color={.float32={r,g,b,1}}}};
    vkCmdClearAttachments(c,1,&what,1,&(VkClearRect){{{x,y},{(uint32_t)w,(uint32_t)h}},0,1});
}
static void draw(Slot *s, uint64_t frame, VkBuffer readback) {
    VkCommandBuffer c=s->commands;
    VK(vkBeginCommandBuffer(c,&(VkCommandBufferBeginInfo){VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO,.flags=VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT}));
    barrier(c,s->image,VK_IMAGE_LAYOUT_UNDEFINED,VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,VK_QUEUE_FAMILY_FOREIGN_EXT,family);
    const VkRenderingAttachmentInfo color={VK_STRUCTURE_TYPE_RENDERING_ATTACHMENT_INFO,.imageView=s->view,.imageLayout=VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
        .loadOp=VK_ATTACHMENT_LOAD_OP_CLEAR,.storeOp=VK_ATTACHMENT_STORE_OP_STORE,.clearValue={.color={.float32={0,0,0.4f,1}}}};
    cmd_begin(c,&(VkRenderingInfo){VK_STRUCTURE_TYPE_RENDERING_INFO,.renderArea={{0,0},{W,H}},.layerCount=1,.colorAttachmentCount=1,.pColorAttachments=&color});
    clear(c,W/2-150,H/2-150,300,300,1,0.4f,0);
    clear(c,(int)(frame*8%(W-60)),20,60,60,1,1,1);
    cmd_end(c);
    VkImageLayout layout=VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
    if (readback) {
        barrier(c,s->image,layout,VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,family,family);
        layout=VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
        vkCmdCopyImageToBuffer(c,s->image,layout,readback,1,&(VkBufferImageCopy){.imageSubresource={VK_IMAGE_ASPECT_COLOR_BIT,0,0,1},.imageExtent={W,H,1}});
    }
    barrier(c,s->image,layout,VK_IMAGE_LAYOUT_GENERAL,family,VK_QUEUE_FAMILY_FOREIGN_EXT);
    VK(vkEndCommandBuffer(c));
}
static void receive_release(void) {
    struct pollfd p={sock,POLLIN,0};
    NEED(poll(&p,1,5000)>0,"no RELEASE from the app within 5 s");
    bb_present_msg m;
    int fd;
    const int r=bb_present_recv(sock,&m,&fd,0);
    NEED(!r,"receiving from the app: %s",strerror(-r));
    NEED(m.type==BB_PRESENT_RELEASE && m.index<COUNT,"unexpected message type %u",m.type);
    if (slots[m.index].release_fd>=0) close(slots[m.index].release_fd);
    slots[m.index].release_fd=fd;
    slots[m.index].free=1;
}
static void send_message(const bb_present_msg *m, int fd) {
    const int r=bb_present_send(sock,m,fd);
    NEED(!r,"sending to the app: %s",strerror(-r));
}
static void connect_app(int fifo) {
    const char *path=getenv("BB_PRESENT_SOCKET");
    struct sockaddr_un a={.sun_family=AF_UNIX};
    NEED(path && strlen(path)<sizeof a.sun_path,"BB_PRESENT_SOCKET is not set or too long");
    strcpy(a.sun_path,path);
    sock=socket(AF_UNIX,SOCK_SEQPACKET|SOCK_CLOEXEC,0);
    NEED(!connect(sock,(struct sockaddr *)&a,sizeof a),"connect %s: %s",path,strerror(errno));
    bb_present_msg m=bb_present_make(BB_PRESENT_HELLO);
    m.generation=1; m.width=W; m.height=H; m.format=AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM; m.count=COUNT;
    m.flags=fifo ? BB_PRESENT_FLAG_FIFO : 0;
    send_message(&m,-1);
    int fd;
    NEED(!bb_present_recv(sock,&m,&fd,0) && m.type==BB_PRESENT_HELLO && m.version==BB_PRESENT_VERSION,"no answer to HELLO");
}

int main(int argc, char **argv) {
    setvbuf(stdout,NULL,_IOLBF,BUFSIZ);
    const uint64_t frames=argc>1 ? strtoull(argv[1],NULL,10) : 600;
    const int fifo=argc>2 ? atoi(argv[2]) : 1, hold=argc>3 ? atoi(argv[3]) : 0;
    start_vulkan();
    connect_app(fifo);
    puts("PASS  connected to the app from a separate process");
    VkCommandPool pool;
    VK(vkCreateCommandPool(device,&(VkCommandPoolCreateInfo){VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO,.flags=VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT,.queueFamilyIndex=family},NULL,&pool));
    for (uint32_t i=0;i<COUNT;++i) {
        make_slot(&slots[i],pool);
        bb_present_msg m=bb_present_make(BB_PRESENT_BUFFER);
        m.generation=1; m.index=i; m.width=W; m.height=H; m.format=AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM;
        send_message(&m,-1);
        const int r=AHardwareBuffer_sendHandleToUnixSocket(slots[i].ahb,sock);
        NEED(!r,"sending buffer %u: %s",i,strerror(-r));
    }
    printf("PASS  %d hardware buffers of %dx%d imported into Vulkan and sent to the app\n",COUNT,W,H);
    VkBuffer readback;
    VkDeviceMemory readback_memory;
    VK(vkCreateBuffer(device,&(VkBufferCreateInfo){VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO,.size=W*H*4,.usage=VK_BUFFER_USAGE_TRANSFER_DST_BIT},NULL,&readback));
    VkMemoryRequirements need;
    vkGetBufferMemoryRequirements(device,readback,&need);
    VK(vkAllocateMemory(device,&(VkMemoryAllocateInfo){VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO,NULL,need.size,
        memory_type(need.memoryTypeBits,VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT)},NULL,&readback_memory));
    VK(vkBindBufferMemory(device,readback,readback_memory,0));
    uint64_t fences=0;
    double start=now(), longest=0, last=start;
    Slot *s=NULL;
    for (uint64_t frame=1;frame<=frames;++frame) {
        for (s=NULL;!s;) {
            for (int i=0;i<COUNT && !s;++i) if (slots[i].free) s=&slots[i];
            if (!s) receive_release();
        }
        VK(vkWaitForFences(device,1,&s->fence,1,UINT64_MAX));
        VK(vkResetFences(device,1,&s->fence));
        const int wait=s->release_fd>=0;
        if (wait) {
            ++fences;
            VK(import_semaphore(device,&(VkImportSemaphoreFdInfoKHR){VK_STRUCTURE_TYPE_IMPORT_SEMAPHORE_FD_INFO_KHR,.semaphore=s->acquired,
                .flags=VK_SEMAPHORE_IMPORT_TEMPORARY_BIT,.handleType=VK_EXTERNAL_SEMAPHORE_HANDLE_TYPE_SYNC_FD_BIT,.fd=s->release_fd}));
            s->release_fd=-1; /* owned by Vulkan now */
        }
        draw(s,frame,frame==frames ? readback : VK_NULL_HANDLE);
        const VkPipelineStageFlags stage=VK_PIPELINE_STAGE_ALL_COMMANDS_BIT;
        VK(vkQueueSubmit(queue,1,&(VkSubmitInfo){VK_STRUCTURE_TYPE_SUBMIT_INFO,.waitSemaphoreCount=(uint32_t)wait,.pWaitSemaphores=&s->acquired,.pWaitDstStageMask=&stage,
            .commandBufferCount=1,.pCommandBuffers=&s->commands,.signalSemaphoreCount=1,.pSignalSemaphores=&s->ready},s->fence));
        int fd=-1;
        VK(export_semaphore(device,&(VkSemaphoreGetFdInfoKHR){VK_STRUCTURE_TYPE_SEMAPHORE_GET_FD_INFO_KHR,.semaphore=s->ready,
            .handleType=VK_EXTERNAL_SEMAPHORE_HANDLE_TYPE_SYNC_FD_BIT},&fd));
        bb_present_msg m=bb_present_make(BB_PRESENT_FRAME);
        m.generation=1; m.index=(uint32_t)(s-slots); m.frame=frame; m.width=W; m.height=H;
        s->free=0;
        send_message(&m,fd);
        if (fd>=0) close(fd);
        const double t=now();
        if (frame>10 && t-last>longest) longest=t-last;
        last=t;
    }
    const double seconds=now()-start;
    printf("PASS  %llu frames sent and released, %s: %.1f per second, longest gap %.1f ms, %llu with a display fence\n",
           (unsigned long long)frames,fifo ? "VSync on" : "newest wins",(double)frames/seconds,longest*1000,(unsigned long long)fences);
    VK(vkWaitForFences(device,1,&s->fence,1,UINT64_MAX));
    unsigned char *pixels;
    VK(vkMapMemory(device,readback_memory,0,VK_WHOLE_SIZE,0,(void **)&pixels));
    const unsigned char *middle=pixels+(H/2*W+W/2)*4, *corner=pixels+((H-10)*W+10)*4;
    NEED(middle[0]==255 && middle[1]==102 && middle[2]==0 && corner[0]==0 && corner[1]==0 && corner[2]==102,
         "pixels: middle %u,%u,%u corner %u,%u,%u",middle[0],middle[1],middle[2],corner[0],corner[1],corner[2]);
    puts("PASS  the last frame's pixels, read back from the buffer, are right");
    if (hold) { puts("HOLD"); sleep((unsigned)hold); }
    const bb_present_msg bye=bb_present_make(BB_PRESENT_BYE);
    send_message(&bye,-1);
    vkDeviceWaitIdle(device);
    return 0;
}
