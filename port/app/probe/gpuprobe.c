/* Asks one Vulkan driver what GPU it drives, prints it as "key=value" lines, and ends.
 *   libgpuprobe.so             the phone's own driver, through Android's libvulkan.so
 *   libgpuprobe.so DRIVER.so   that driver, opened directly, the way the game's loader does (gpu/shim/vk_driver_loader.cpp:
 *                              a Vulkan ICD, or an Android HAL module exporting HMI)
 * It makes a Vulkan instance and reads properties. No device, no memory, no work for the GPU. It is a program of its own so that a driver
 * that crashes ends this one and nothing else. The last line is "ok=1", or "error=..." with the reason; GpuProbe.java reads them. */
#define VK_NO_PROTOTYPES
#include <vulkan/vulkan.h>
#include <dlfcn.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

/* AOSP hardware.h / hwvulkan.h, as in vk_driver_loader.cpp */
struct hw_device;
struct hw_module {
    uint32_t tag; uint16_t module_api, hal_api; const char *id, *name, *author;
    struct { int (*open)(const struct hw_module *, const char *, struct hw_device **); } *methods;
    void *dso; uint64_t reserved[32 - 7];
};
struct hw_device { uint32_t tag, version; struct hw_module *module; uint64_t reserved[12]; int (*close)(struct hw_device *); };
struct hwvulkan_device { struct hw_device common; PFN_vkVoidFunction extensions, create; PFN_vkGetInstanceProcAddr gipa; };
_Static_assert(sizeof(struct hw_module) == 248 && sizeof(struct hw_device) == 120 && offsetof(struct hwvulkan_device, gipa) == 136, "HAL layout");

static struct hwvulkan_device *hal;
static PFN_vkVoidFunction hal_gipa(VkInstance i, const char *name) {
    PFN_vkVoidFunction f = hal->gipa(i, name);
    if (f || i) return f;
    if (!strcmp(name, "vkEnumerateInstanceExtensionProperties")) return hal->extensions;
    if (!strcmp(name, "vkCreateInstance")) return hal->create;
    return NULL;
}

static void line(const char *key, const char *value) { /* one line whatever the driver's text holds */
    printf("%s=", key);
    for (const char *c = value; *c; ++c) putchar((unsigned char)*c < 32 ? ' ' : *c);
    putchar('\n');
}
static int fail(const char *what, const char *detail) {
    char b[600];
    snprintf(b, sizeof b, "%s%s%s", what, detail ? ": " : "", detail ? detail : "");
    line("error", b);
    fflush(stdout);
    _Exit(1); /* no exit handlers of a driver that already failed */
}

static PFN_vkGetInstanceProcAddr load(const char *driver) {
    void *lib = dlopen(driver ? driver : "libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    if (!lib && !driver) lib = dlopen("libvulkan.so.1", RTLD_NOW | RTLD_LOCAL);
    if (!lib) fail("load", dlerror());
    void *f;
    if (!driver) {
        if (!(f = dlsym(lib, "vkGetInstanceProcAddr"))) fail("entry", "vkGetInstanceProcAddr");
        line("entry", "system");
        return (PFN_vkGetInstanceProcAddr)f;
    }
    int (*negotiate)(uint32_t *) = (int (*)(uint32_t *))dlsym(lib, "vk_icdNegotiateLoaderICDInterfaceVersion");
    uint32_t version = 5;
    if (negotiate && negotiate(&version)) fail("entry", "ICD interface 5 refused");
    const char *names[] = {"vk_icdGetInstanceProcAddr", "vkGetInstanceProcAddr"};
    for (int i = 0; i < 2; ++i)
        if ((f = dlsym(lib, names[i]))) { line("entry", names[i]); return (PFN_vkGetInstanceProcAddr)f; }
    struct hw_module *m = dlsym(lib, "HMI");
    if (!m) fail("entry", "none");
    if (m->tag != 0x48574d54 || !m->id || strcmp(m->id, "vulkan") || !m->methods || !m->methods->open) fail("entry", "HMI is not a Vulkan module");
    struct hw_device *d = NULL;
    if (m->methods->open(m, "vk0", &d) || !d) fail("open", "vk0");
    if (d->tag != 0x48574454 || (d->version & 0xffff0000) != 0x00010000 || !((struct hwvulkan_device *)d)->gipa) fail("open", "unexpected HAL device");
    hal = (struct hwvulkan_device *)d;
    line("entry", "HMI");
    return hal_gipa;
}

/* What the renderer cannot start without (vk_instance.cpp, Instance::CreateDevice) */
static const char *const REQUIRED[] = {
    "VK_ANDROID_external_memory_android_hardware_buffer", "VK_EXT_queue_family_foreign", "VK_KHR_external_semaphore_fd",
    "VK_KHR_push_descriptor", "VK_EXT_vertex_attribute_divisor", "VK_EXT_robustness2"};

int main(int argc, char **argv) {
    char b[64];
    line("probe", "1");
    fflush(stdout);
    PFN_vkGetInstanceProcAddr gipa = load(argc > 1 && argv[1][0] ? argv[1] : NULL);
    PFN_vkCreateInstance create = (PFN_vkCreateInstance)gipa(NULL, "vkCreateInstance");
    if (!create) fail("entry", "vkCreateInstance");
    VkApplicationInfo app = {.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO, .pApplicationName = "gpuprobe", .apiVersion = VK_API_VERSION_1_1};
    VkInstanceCreateInfo ci = {.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO, .pApplicationInfo = &app};
    VkInstance instance = VK_NULL_HANDLE;
    VkResult r = create(&ci, NULL, &instance);
    if (r != VK_SUCCESS || !instance) { snprintf(b, sizeof b, "%d", r); fail("instance", b); }
#define FN(name) PFN_##name name = (PFN_##name)gipa(instance, #name); if (!name) fail("entry", #name)
    FN(vkEnumeratePhysicalDevices);
    FN(vkGetPhysicalDeviceProperties);
    FN(vkGetPhysicalDeviceProperties2);
    FN(vkGetPhysicalDeviceFeatures2);
    FN(vkEnumerateDeviceExtensionProperties);
    VkPhysicalDevice devices[8];
    uint32_t n = 8;
    r = vkEnumeratePhysicalDevices(instance, &n, devices);
    if (r != VK_SUCCESS && r != VK_INCOMPLETE) { snprintf(b, sizeof b, "%d", r); fail("devices", b); }
    if (!n) fail("devices", "0");
    VkPhysicalDevice d = devices[0];
    VkPhysicalDeviceProperties p;
    vkGetPhysicalDeviceProperties(d, &p);
    line("device", p.deviceName);
    snprintf(b, sizeof b, "0x%04x", p.vendorID); line("vendor", b);
    snprintf(b, sizeof b, "0x%08x", p.deviceID); line("id", b);
    snprintf(b, sizeof b, "%u.%u.%u", VK_API_VERSION_MAJOR(p.apiVersion), VK_API_VERSION_MINOR(p.apiVersion), VK_API_VERSION_PATCH(p.apiVersion)); line("api", b);
    if (p.vendorID == 0x5143 && (p.driverVersion & 0x80000000u)) /* Qualcomm's own numbering: V@major.minor */
        snprintf(b, sizeof b, "%u.%u", p.driverVersion >> 22 & 0x1ff, p.driverVersion >> 12 & 0x3ff);
    else snprintf(b, sizeof b, "%u.%u.%u", VK_API_VERSION_MAJOR(p.driverVersion), VK_API_VERSION_MINOR(p.driverVersion), VK_API_VERSION_PATCH(p.driverVersion));
    line("version", b);

    uint32_t count = 0;
    vkEnumerateDeviceExtensionProperties(d, NULL, &count, NULL);
    VkExtensionProperties *e = calloc(count + 1, sizeof *e);
    if (!e) fail("memory", NULL);
    r = vkEnumerateDeviceExtensionProperties(d, NULL, &count, e);
    if (r != VK_SUCCESS && r != VK_INCOMPLETE) count = 0;
    char missing[600] = "";
    int robustness = 0;
    for (size_t i = 0; i < sizeof REQUIRED / sizeof *REQUIRED; ++i) {
        int has = 0;
        for (uint32_t k = 0; k < count && !has; ++k) has = !strcmp(e[k].extensionName, REQUIRED[i]);
        if (has) { if (i == 5) robustness = 1; continue; }
        if (*missing) strcat(missing, ",");
        strcat(missing, REQUIRED[i]);
    }
    if (p.apiVersion >= VK_API_VERSION_1_1) {
        VkPhysicalDeviceRobustness2FeaturesEXT rb = {.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_ROBUSTNESS_2_FEATURES_EXT};
        VkPhysicalDeviceFeatures2 f = {.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2, .pNext = robustness ? &rb : NULL};
        vkGetPhysicalDeviceFeatures2(d, &f);
        if (robustness && !(rb.robustBufferAccess2 && rb.robustImageAccess2 && rb.nullDescriptor)) {
            if (*missing) strcat(missing, ",");
            strcat(missing, "robustness2 features");
        }
    }
    line("missing", missing);
    if (p.apiVersion >= VK_API_VERSION_1_2) {
        VkPhysicalDeviceDriverProperties dp = {.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DRIVER_PROPERTIES};
        VkPhysicalDeviceProperties2 p2 = {.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2, .pNext = &dp};
        vkGetPhysicalDeviceProperties2(d, &p2);
        line("driver", dp.driverName);
        line("info", dp.driverInfo);
    }
    line("ok", "1");
    fflush(stdout);
    _Exit(0); /* the process ends here: nothing of the driver's is worth its exit handlers */
}
