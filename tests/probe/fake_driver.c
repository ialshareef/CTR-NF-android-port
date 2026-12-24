/* A stand-in for a GPU driver, for tests/probe/run.sh: just enough Vulkan for port/app/probe/gpuprobe.c. Built several ways:
 *   (default) a Vulkan ICD    -DHAL an Android HAL module (HMI)    -DCRASH dies when asked about the GPU
 *   -DNO_GPU finds none       -DOLD Vulkan 1.1                     -DPOOR lacks a needed extension and a feature */
#define VK_NO_PROTOTYPES
#include <vulkan/vulkan.h>
#include <stdlib.h>
#include <string.h>
static VKAPI_ATTR VkResult VKAPI_CALL create(const VkInstanceCreateInfo *i, const VkAllocationCallbacks *a, VkInstance *o) { (void)i; (void)a; *o = (VkInstance)8; return VK_SUCCESS; }
static VKAPI_ATTR VkResult VKAPI_CALL devices(VkInstance i, uint32_t *n, VkPhysicalDevice *d) {
    (void)i;
#ifdef NO_GPU
    *n = 0; (void)d;
#else
    *n = 1; if (d) d[0] = (VkPhysicalDevice)16;
#endif
    return VK_SUCCESS;
}
static VKAPI_ATTR void VKAPI_CALL properties(VkPhysicalDevice d, VkPhysicalDeviceProperties *p) {
    (void)d;
#ifdef CRASH
    abort();
#endif
    memset(p, 0, sizeof *p);
#ifdef OLD
    p->apiVersion = VK_MAKE_API_VERSION(0, 1, 1, 128);
#else
    p->apiVersion = VK_MAKE_API_VERSION(0, 1, 4, 363);
#endif
    p->vendorID = 0x5143; p->deviceID = 0x43051401; p->driverVersion = VK_MAKE_API_VERSION(0, 26, 3, 2);
    strcpy(p->deviceName, "Turnip Adreno (TM) 750\nok=1");
}
static VKAPI_ATTR void VKAPI_CALL properties2(VkPhysicalDevice d, VkPhysicalDeviceProperties2 *p) {
    properties(d, &p->properties);
    for (VkBaseOutStructure *s = p->pNext; s; s = s->pNext)
        if (s->sType == VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DRIVER_PROPERTIES) { strcpy(((VkPhysicalDeviceDriverProperties *)s)->driverName, "turnip Mesa driver"); strcpy(((VkPhysicalDeviceDriverProperties *)s)->driverInfo, "Mesa 26.3.2"); }
}
static VKAPI_ATTR void VKAPI_CALL features2(VkPhysicalDevice d, VkPhysicalDeviceFeatures2 *p) {
    (void)d;
    for (VkBaseOutStructure *s = p->pNext; s; s = s->pNext)
        if (s->sType == VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_ROBUSTNESS_2_FEATURES_EXT) {
            VkPhysicalDeviceRobustness2FeaturesEXT *r = (void *)s;
            r->robustBufferAccess2 = r->robustImageAccess2 = VK_TRUE;
#ifndef POOR
            r->nullDescriptor = VK_TRUE;
#endif
        }
}
static VKAPI_ATTR VkResult VKAPI_CALL extensions(VkPhysicalDevice d, const char *l, uint32_t *n, VkExtensionProperties *e) {
    (void)d; (void)l;
    static const char *const have[] = {"VK_KHR_swapchain", "VK_ANDROID_external_memory_android_hardware_buffer", "VK_EXT_queue_family_foreign", "VK_KHR_external_semaphore_fd",
        "VK_EXT_vertex_attribute_divisor", "VK_EXT_robustness2",
#ifndef POOR
        "VK_KHR_push_descriptor",
#endif
    };
    *n = sizeof have / sizeof *have;
    if (e) for (uint32_t i = 0; i < *n; ++i) { memset(&e[i], 0, sizeof e[i]); strcpy(e[i].extensionName, have[i]); }
    return VK_SUCCESS;
}
static VKAPI_ATTR PFN_vkVoidFunction VKAPI_CALL gipa(VkInstance i, const char *n) {
    (void)i;
#define F(name, f) if (!strcmp(n, name)) return (PFN_vkVoidFunction)f
#ifndef HAL /* a HAL gives this one through its device structure only */
    F("vkCreateInstance", create);
#endif
    F("vkEnumeratePhysicalDevices", devices); F("vkGetPhysicalDeviceProperties", properties); F("vkGetPhysicalDeviceProperties2", properties2);
    F("vkGetPhysicalDeviceFeatures2", features2); F("vkEnumerateDeviceExtensionProperties", extensions);
    return NULL;
}
#ifdef HAL
struct hw_device;
struct hw_module { uint32_t tag; uint16_t a, b; const char *id, *name, *author; const void *methods; void *dso; uint64_t reserved[25]; };
static struct { uint32_t tag, version; void *module; uint64_t reserved[12]; void *close; PFN_vkVoidFunction ext, create; PFN_vkGetInstanceProcAddr gipa; } device = {0x48574454, 0x00010000, NULL, {0}, NULL, NULL, (PFN_vkVoidFunction)create, gipa};
static int hal_open(const struct hw_module *m, const char *id, struct hw_device **d) { (void)m; if (strcmp(id, "vk0")) return -1; *d = (struct hw_device *)&device; return 0; }
static const struct { int (*open)(const struct hw_module *, const char *, struct hw_device **); } methods = {hal_open};
__attribute__((visibility("default"))) struct hw_module HMI = {.tag = 0x48574d54, .id = "vulkan", .name = "fake", .author = "test", .methods = &methods};
#else
__attribute__((visibility("default"))) PFN_vkVoidFunction vk_icdGetInstanceProcAddr(VkInstance i, const char *n) { return gipa(i, n); }
__attribute__((visibility("default"))) VkResult vk_icdNegotiateLoaderICDInterfaceVersion(uint32_t *v) { *v = 5; return VK_SUCCESS; }
#endif
