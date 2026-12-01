// SPDX-License-Identifier: GPL-3.0-or-later
// Pocket Nexus: PyroWave decode and presentation on Android (see pw_session.hpp).
#ifndef VK_USE_PLATFORM_ANDROID_KHR
#define VK_USE_PLATFORM_ANDROID_KHR 1
#endif
#include "volk.h"
#include "pyrowave.h"

#include "pw_session.hpp"
#include "pw_framing.hpp"
#include "shaders/present_spv.h"

#include <android/log.h>
#include <android/native_window.h>

#include <algorithm>
#include <cstring>
#include <mutex>
#include <utility>
#include <vector>

#define LOG_TAG "PocketPyroWave"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace PwSession {

namespace {

const char* pwResult(pyrowave_result r)
{
    switch (r) {
        case PYROWAVE_SUCCESS: return "success";
        case PYROWAVE_TIMEOUT: return "timeout";
        case PYROWAVE_ERROR_INVALID_ARGUMENT: return "invalid argument";
        case PYROWAVE_ERROR_OUT_OF_HOST_MEMORY: return "out of host memory";
        case PYROWAVE_ERROR_OUT_OF_DEVICE_MEMORY: return "out of device memory";
        case PYROWAVE_ERROR_NO_VULKAN: return "no usable Vulkan device";
        case PYROWAVE_ERROR_NOT_IMPLEMENTED: return "not implemented";
        default: return "error";
    }
}

std::string vkErr(const char* what, VkResult r)
{
    return std::string(what) + " failed (" + std::to_string(int(r)) + ")";
}

bool loaderReady()
{
    static std::once_flag once;
    static bool ok = false;
    std::call_once(once, [] { ok = volkInitialize() == VK_SUCCESS; });
    return ok;
}

}

// The Vulkan instance and device, shared with PyroWave. Everything the create infos point to
// lives here, as long as the device does (PyroWave reads them back).
struct Device {
    VkApplicationInfo app = {};
    std::vector<const char*> instanceExts;
    VkInstanceCreateInfo instanceInfo = {};
    VkInstance instance = VK_NULL_HANDLE;
    VkPhysicalDevice gpu = VK_NULL_HANDLE;

    float priority = 1.0f;
    VkDeviceQueueCreateInfo queueInfo = {};
    std::vector<const char*> deviceExts;
    VkPhysicalDeviceFeatures2 features2 = {};
    VkPhysicalDeviceVulkan11Features features11 = {};
    VkPhysicalDeviceVulkan12Features features12 = {};
    VkPhysicalDeviceVulkan13Features features13 = {};
    VkDeviceCreateInfo deviceInfo = {};
    VkDevice device = VK_NULL_HANDLE;
    VolkDeviceTable vk = {};
    uint32_t family = 0;
    VkQueue queue = VK_NULL_HANDLE;
    std::mutex queueLock;

    pyrowave_device pw = nullptr;

    bool init(bool withSurface, std::string* why)
    {
        if (!loaderReady()) {
            *why = "no Vulkan loader";
            return false;
        }
        uint32_t loaderVersion = VK_API_VERSION_1_0;
        if (vkEnumerateInstanceVersion) {
            vkEnumerateInstanceVersion(&loaderVersion);
        }
        if (loaderVersion < VK_API_VERSION_1_3) {
            *why = "Vulkan 1.3 is needed (this handheld has " + std::to_string(VK_API_VERSION_MAJOR(loaderVersion)) +
                   "." + std::to_string(VK_API_VERSION_MINOR(loaderVersion)) + ")";
            return false;
        }

        app.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
        app.pApplicationName = "Pocket Nexus PyroWave";
        app.pEngineName = "Granite";
        app.apiVersion = VK_API_VERSION_1_3;
        if (withSurface) {
            instanceExts.push_back(VK_KHR_SURFACE_EXTENSION_NAME);
            instanceExts.push_back(VK_KHR_ANDROID_SURFACE_EXTENSION_NAME);
        }
        instanceInfo.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
        instanceInfo.pApplicationInfo = &app;
        instanceInfo.enabledExtensionCount = uint32_t(instanceExts.size());
        instanceInfo.ppEnabledExtensionNames = instanceExts.empty() ? nullptr : instanceExts.data();
        VkResult r = vkCreateInstance(&instanceInfo, nullptr, &instance);
        if (r != VK_SUCCESS) {
            *why = vkErr("vkCreateInstance", r);
            return false;
        }
        volkLoadInstanceOnly(instance);

        uint32_t count = 0;
        vkEnumeratePhysicalDevices(instance, &count, nullptr);
        std::vector<VkPhysicalDevice> gpus(count);
        if (count) {
            vkEnumeratePhysicalDevices(instance, &count, gpus.data());
        }
        for (VkPhysicalDevice g : gpus) {
            VkPhysicalDeviceProperties props;
            vkGetPhysicalDeviceProperties(g, &props);
            if (props.apiVersion >= VK_API_VERSION_1_3) {
                gpu = g;
                LOGI("GPU: %s (Vulkan %u.%u)", props.deviceName, VK_API_VERSION_MAJOR(props.apiVersion),
                     VK_API_VERSION_MINOR(props.apiVersion));
                break;
            }
        }
        if (gpu == VK_NULL_HANDLE) {
            *why = "the GPU has no Vulkan 1.3";
            return false;
        }

        // One queue that draws and computes (PyroWave's decode, then our picture)
        uint32_t families = 0;
        vkGetPhysicalDeviceQueueFamilyProperties(gpu, &families, nullptr);
        std::vector<VkQueueFamilyProperties> fam(families);
        vkGetPhysicalDeviceQueueFamilyProperties(gpu, &families, fam.data());
        bool found = false;
        for (uint32_t i = 0; i < families; i++) {
            if ((fam[i].queueFlags & (VK_QUEUE_GRAPHICS_BIT | VK_QUEUE_COMPUTE_BIT)) ==
                    (VK_QUEUE_GRAPHICS_BIT | VK_QUEUE_COMPUTE_BIT)) {
                family = i;
                found = true;
                break;
            }
        }
        if (!found) {
            *why = "no graphics queue";
            return false;
        }

        // Every feature the GPU has (as Granite does for its own devices), robustness aside
        features13.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES;
        features12.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_2_FEATURES;
        features12.pNext = &features13;
        features11.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_1_FEATURES;
        features11.pNext = &features12;
        features2.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2;
        features2.pNext = &features11;
        vkGetPhysicalDeviceFeatures2(gpu, &features2);
        features2.features.robustBufferAccess = VK_FALSE;
        features13.robustImageAccess = VK_FALSE;
        if (!features13.subgroupSizeControl || !features13.synchronization2 || !features12.timelineSemaphore) {
            *why = "the GPU lacks subgroup size control, synchronization2 or timeline semaphores";
            return false;
        }

        uint32_t extCount = 0;
        vkEnumerateDeviceExtensionProperties(gpu, nullptr, &extCount, nullptr);
        std::vector<VkExtensionProperties> exts(extCount);
        vkEnumerateDeviceExtensionProperties(gpu, nullptr, &extCount, exts.data());
        auto has = [&](const char* name) {
            for (auto& e : exts) {
                if (strcmp(e.extensionName, name) == 0) {
                    return true;
                }
            }
            return false;
        };
        if (withSurface) {
            if (!has(VK_KHR_SWAPCHAIN_EXTENSION_NAME)) {
                *why = "no swapchain";
                return false;
            }
            deviceExts.push_back(VK_KHR_SWAPCHAIN_EXTENSION_NAME);
        }

        queueInfo.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
        queueInfo.queueFamilyIndex = family;
        queueInfo.queueCount = 1;
        queueInfo.pQueuePriorities = &priority;
        deviceInfo.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
        // PyroWave (Granite) expects the features as a VkPhysicalDeviceFeatures2 first in pNext
        deviceInfo.pNext = &features2;
        deviceInfo.queueCreateInfoCount = 1;
        deviceInfo.pQueueCreateInfos = &queueInfo;
        deviceInfo.enabledExtensionCount = uint32_t(deviceExts.size());
        deviceInfo.ppEnabledExtensionNames = deviceExts.empty() ? nullptr : deviceExts.data();
        r = vkCreateDevice(gpu, &deviceInfo, nullptr, &device);
        if (r != VK_SUCCESS) {
            *why = vkErr("vkCreateDevice", r);
            return false;
        }
        volkLoadDeviceTable(&vk, device);
        vk.vkGetDeviceQueue(device, family, 0, &queue);

        pyrowave_device_create_queue_info qi = {};
        qi.queue = queue;
        qi.familyIndex = family;
        qi.index = 0;
        pyrowave_device_create_info info = {};
        info.GetInstanceProcAddr = vkGetInstanceProcAddr;
        info.instance = instance;
        info.physical_device = gpu;
        info.device = device;
        info.instance_create_info = &instanceInfo;
        info.device_create_info = &deviceInfo;
        info.queue_info = &qi;
        info.queue_info_count = 1;
        info.queue_lock_callback = [](void* u) { static_cast<Device*>(u)->queueLock.lock(); };
        info.queue_unlock_callback = [](void* u) { static_cast<Device*>(u)->queueLock.unlock(); };
        info.userdata = this;
        pyrowave_result pr = pyrowave_create_device(&info, &pw);
        if (pr != PYROWAVE_SUCCESS) {
            pw = nullptr;
            *why = std::string("PyroWave device: ") + pwResult(pr);
            return false;
        }
        // Granite set the loader's global entry points again; ours stay in the device table
        volkLoadInstanceOnly(instance);
        return true;
    }

    void release()
    {
        if (pw) {
            pyrowave_device_destroy(pw);
            pw = nullptr;
        }
        if (device) {
            vk.vkDestroyDevice(device, nullptr);
            device = VK_NULL_HANDLE;
        }
        if (instance) {
            vkDestroyInstance(instance, nullptr);
            instance = VK_NULL_HANDLE;
        }
    }
};

struct Session {
    Config config;
    Device dev;
    pyrowave_decoder decoder = nullptr;
    PwFraming::Geometry geometry = {};
    PwFraming::Frame parsed;
    std::string error;

    // The decoded planes (R8 UNORM), always in GENERAL layout
    VkImage planes[3] = {};
    VkDeviceMemory planeMemory[3] = {};
    VkImageView planeViews[3] = {};
    uint32_t planeWidth[3] = {};
    uint32_t planeHeight[3] = {};

    // decode -> draw -> next decode, in order on the GPU
    VkSemaphore timeline = VK_NULL_HANDLE;
    uint64_t timelineValue = 0;

    ANativeWindow* window = nullptr;
    VkSurfaceKHR surface = VK_NULL_HANDLE;
    VkSwapchainKHR swapchain = VK_NULL_HANDLE;
    VkFormat swapFormat = VK_FORMAT_UNDEFINED;
    VkExtent2D extent = {};
    std::vector<VkImage> swapImages;
    std::vector<VkImageView> swapViews;
    std::vector<VkFramebuffer> framebuffers;
    std::vector<VkSemaphore> renderDone;

    VkRenderPass renderPass = VK_NULL_HANDLE;
    VkFormat renderPassFormat = VK_FORMAT_UNDEFINED;
    VkDescriptorSetLayout setLayout = VK_NULL_HANDLE;
    VkPipelineLayout pipelineLayout = VK_NULL_HANDLE;
    VkPipeline pipeline = VK_NULL_HANDLE;
    VkSampler sampler = VK_NULL_HANDLE;
    VkDescriptorPool pool = VK_NULL_HANDLE;
    VkDescriptorSet set = VK_NULL_HANDLE;

    VkCommandPool commandPool = VK_NULL_HANDLE;
    static constexpr int kSlots = 3;
    struct Slot {
        VkCommandBuffer cmd = VK_NULL_HANDLE;
        VkFence fence = VK_NULL_HANDLE;
        VkSemaphore acquired = VK_NULL_HANDLE;
    } slots[kSlots];
    int slot = 0;

    float push[16] = {};

    const VolkDeviceTable& vk() const { return dev.vk; }
    VkDevice device() const { return dev.device; }

    bool fail(const std::string& why)
    {
        error = why;
        LOGE("%s", why.c_str());
        return false;
    }

    bool createDecoder()
    {
        pyrowave_decoder_create_info info = {};
        info.device = dev.pw;
        info.width = config.width;
        info.height = config.height;
        info.chroma = PYROWAVE_CHROMA_SUBSAMPLING_420;
        info.fragment_path = pyrowave_decoder_device_prefers_fragment_path(dev.pw);
        pyrowave_result r = pyrowave_decoder_create(&info, &decoder);
        if (r != PYROWAVE_SUCCESS) {
            decoder = nullptr;
            return fail(std::string("PyroWave decoder: ") + pwResult(r));
        }
        LOGI("decoder %dx%d, %s path", config.width, config.height, info.fragment_path ? "fragment" : "compute");
        // Our planes live as long as the decoder: their views can be kept
        pyrowave_decoder_set_output_view_cache(decoder, true);
        geometry = {config.width, config.height, false};
        return true;
    }

    uint32_t memoryType(uint32_t bits, VkMemoryPropertyFlags want)
    {
        VkPhysicalDeviceMemoryProperties props;
        vkGetPhysicalDeviceMemoryProperties(dev.gpu, &props);
        for (uint32_t i = 0; i < props.memoryTypeCount; i++) {
            if ((bits & (1u << i)) && (props.memoryTypes[i].propertyFlags & want) == want) {
                return i;
            }
        }
        return UINT32_MAX;
    }

    bool createPlanes()
    {
        const VkFormat format = VK_FORMAT_R8_UNORM;
        VkFormatProperties fp;
        vkGetPhysicalDeviceFormatProperties(dev.gpu, format, &fp);
        VkImageUsageFlags usage = VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
        if (fp.optimalTilingFeatures & VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT) {
            usage |= VK_IMAGE_USAGE_STORAGE_BIT;
        }
        for (int p = 0; p < 3; p++) {
            planeWidth[p] = p == 0 ? uint32_t(config.width) : uint32_t(config.width + 1) / 2;
            planeHeight[p] = p == 0 ? uint32_t(config.height) : uint32_t(config.height + 1) / 2;
            VkImageCreateInfo ii = {VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
            ii.imageType = VK_IMAGE_TYPE_2D;
            ii.format = format;
            ii.extent = {planeWidth[p], planeHeight[p], 1};
            ii.mipLevels = 1;
            ii.arrayLayers = 1;
            ii.samples = VK_SAMPLE_COUNT_1_BIT;
            ii.tiling = VK_IMAGE_TILING_OPTIMAL;
            ii.usage = usage;
            ii.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
            ii.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
            VkResult r = vk().vkCreateImage(device(), &ii, nullptr, &planes[p]);
            if (r != VK_SUCCESS) {
                return fail(vkErr("vkCreateImage", r));
            }
            VkMemoryRequirements req;
            vk().vkGetImageMemoryRequirements(device(), planes[p], &req);
            VkMemoryAllocateInfo ai = {VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
            ai.allocationSize = req.size;
            ai.memoryTypeIndex = memoryType(req.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            if (ai.memoryTypeIndex == UINT32_MAX) {
                ai.memoryTypeIndex = memoryType(req.memoryTypeBits, 0);
            }
            r = vk().vkAllocateMemory(device(), &ai, nullptr, &planeMemory[p]);
            if (r != VK_SUCCESS) {
                return fail(vkErr("vkAllocateMemory", r));
            }
            vk().vkBindImageMemory(device(), planes[p], planeMemory[p], 0);
            VkImageViewCreateInfo vi = {VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
            vi.image = planes[p];
            vi.viewType = VK_IMAGE_VIEW_TYPE_2D;
            vi.format = format;
            vi.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            r = vk().vkCreateImageView(device(), &vi, nullptr, &planeViews[p]);
            if (r != VK_SUCCESS) {
                return fail(vkErr("vkCreateImageView", r));
            }
        }

        // Into GENERAL once (black), where they stay
        VkCommandBuffer cmd = slots[0].cmd;
        VkCommandBufferBeginInfo bi = {VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        bi.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        vk().vkBeginCommandBuffer(cmd, &bi);
        for (int p = 0; p < 3; p++) {
            VkImageMemoryBarrier b = {VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            b.srcAccessMask = 0;
            b.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
            b.oldLayout = VK_IMAGE_LAYOUT_UNDEFINED;
            b.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            b.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            b.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            b.image = planes[p];
            b.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            vk().vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,
                                      0, 0, nullptr, 0, nullptr, 1, &b);
        }
        vk().vkEndCommandBuffer(cmd);
        VkSubmitInfo si = {VK_STRUCTURE_TYPE_SUBMIT_INFO};
        si.commandBufferCount = 1;
        si.pCommandBuffers = &cmd;
        {
            std::lock_guard<std::mutex> hold(dev.queueLock);
            vk().vkQueueSubmit(dev.queue, 1, &si, VK_NULL_HANDLE);
            vk().vkQueueWaitIdle(dev.queue);
        }
        return true;
    }

    bool createCommands()
    {
        VkCommandPoolCreateInfo pi = {VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};
        pi.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
        pi.queueFamilyIndex = dev.family;
        VkResult r = vk().vkCreateCommandPool(device(), &pi, nullptr, &commandPool);
        if (r != VK_SUCCESS) {
            return fail(vkErr("vkCreateCommandPool", r));
        }
        for (auto& s : slots) {
            VkCommandBufferAllocateInfo ai = {VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
            ai.commandPool = commandPool;
            ai.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
            ai.commandBufferCount = 1;
            vk().vkAllocateCommandBuffers(device(), &ai, &s.cmd);
            VkFenceCreateInfo fi = {VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
            fi.flags = VK_FENCE_CREATE_SIGNALED_BIT;
            vk().vkCreateFence(device(), &fi, nullptr, &s.fence);
            VkSemaphoreCreateInfo si = {VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
            vk().vkCreateSemaphore(device(), &si, nullptr, &s.acquired);
        }
        VkSemaphoreTypeCreateInfo ti = {VK_STRUCTURE_TYPE_SEMAPHORE_TYPE_CREATE_INFO};
        ti.semaphoreType = VK_SEMAPHORE_TYPE_TIMELINE;
        ti.initialValue = 0;
        VkSemaphoreCreateInfo si = {VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
        si.pNext = &ti;
        r = vk().vkCreateSemaphore(device(), &si, nullptr, &timeline);
        if (r != VK_SUCCESS) {
            return fail(vkErr("timeline semaphore", r));
        }
        return true;
    }

    bool createPipeline(VkFormat format)
    {
        if (renderPass && renderPassFormat == format) {
            return true;
        }
        destroyPipeline();
        renderPassFormat = format;

        VkAttachmentDescription att = {};
        att.format = format;
        att.samples = VK_SAMPLE_COUNT_1_BIT;
        att.loadOp = VK_ATTACHMENT_LOAD_OP_CLEAR;
        att.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
        att.stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
        att.stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
        att.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        att.finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
        VkAttachmentReference ref = {0, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL};
        VkSubpassDescription sub = {};
        sub.pipelineBindPoint = VK_PIPELINE_BIND_POINT_GRAPHICS;
        sub.colorAttachmentCount = 1;
        sub.pColorAttachments = &ref;
        VkSubpassDependency dep = {};
        dep.srcSubpass = VK_SUBPASS_EXTERNAL;
        dep.dstSubpass = 0;
        dep.srcStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        dep.dstStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        dep.srcAccessMask = 0;
        dep.dstAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        VkRenderPassCreateInfo rpi = {VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO};
        rpi.attachmentCount = 1;
        rpi.pAttachments = &att;
        rpi.subpassCount = 1;
        rpi.pSubpasses = &sub;
        rpi.dependencyCount = 1;
        rpi.pDependencies = &dep;
        VkResult r = vk().vkCreateRenderPass(device(), &rpi, nullptr, &renderPass);
        if (r != VK_SUCCESS) {
            return fail(vkErr("vkCreateRenderPass", r));
        }

        if (!setLayout) {
            VkSamplerCreateInfo smp = {VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO};
            smp.magFilter = VK_FILTER_LINEAR;
            smp.minFilter = VK_FILTER_LINEAR;
            smp.mipmapMode = VK_SAMPLER_MIPMAP_MODE_NEAREST;
            smp.addressModeU = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
            smp.addressModeV = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
            smp.addressModeW = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
            smp.maxLod = 0.0f;
            vk().vkCreateSampler(device(), &smp, nullptr, &sampler);

            VkDescriptorSetLayoutBinding b[3] = {};
            for (uint32_t i = 0; i < 3; i++) {
                b[i].binding = i;
                b[i].descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
                b[i].descriptorCount = 1;
                b[i].stageFlags = VK_SHADER_STAGE_FRAGMENT_BIT;
                b[i].pImmutableSamplers = &sampler;
            }
            VkDescriptorSetLayoutCreateInfo dl = {VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            dl.bindingCount = 3;
            dl.pBindings = b;
            vk().vkCreateDescriptorSetLayout(device(), &dl, nullptr, &setLayout);

            VkPushConstantRange pc = {VK_SHADER_STAGE_FRAGMENT_BIT, 0, sizeof(push)};
            VkPipelineLayoutCreateInfo pl = {VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            pl.setLayoutCount = 1;
            pl.pSetLayouts = &setLayout;
            pl.pushConstantRangeCount = 1;
            pl.pPushConstantRanges = &pc;
            vk().vkCreatePipelineLayout(device(), &pl, nullptr, &pipelineLayout);

            VkDescriptorPoolSize ps = {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 3};
            VkDescriptorPoolCreateInfo dp = {VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            dp.maxSets = 1;
            dp.poolSizeCount = 1;
            dp.pPoolSizes = &ps;
            vk().vkCreateDescriptorPool(device(), &dp, nullptr, &pool);
            VkDescriptorSetAllocateInfo sa = {VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            sa.descriptorPool = pool;
            sa.descriptorSetCount = 1;
            sa.pSetLayouts = &setLayout;
            vk().vkAllocateDescriptorSets(device(), &sa, &set);
            VkDescriptorImageInfo ii[3];
            VkWriteDescriptorSet w[3] = {};
            for (uint32_t i = 0; i < 3; i++) {
                ii[i] = {sampler, planeViews[i], VK_IMAGE_LAYOUT_GENERAL};
                w[i].sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
                w[i].dstSet = set;
                w[i].dstBinding = i;
                w[i].descriptorCount = 1;
                w[i].descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
                w[i].pImageInfo = &ii[i];
            }
            vk().vkUpdateDescriptorSets(device(), 3, w, 0, nullptr);
        }

        VkShaderModule vs = VK_NULL_HANDLE, fs = VK_NULL_HANDLE;
        VkShaderModuleCreateInfo sm = {VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};
        sm.codeSize = sizeof(kPresentVert);
        sm.pCode = kPresentVert;
        vk().vkCreateShaderModule(device(), &sm, nullptr, &vs);
        sm.codeSize = sizeof(kPresentFrag);
        sm.pCode = kPresentFrag;
        vk().vkCreateShaderModule(device(), &sm, nullptr, &fs);
        VkPipelineShaderStageCreateInfo st[2] = {};
        st[0].sType = st[1].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        st[0].stage = VK_SHADER_STAGE_VERTEX_BIT;
        st[0].module = vs;
        st[0].pName = "main";
        st[1].stage = VK_SHADER_STAGE_FRAGMENT_BIT;
        st[1].module = fs;
        st[1].pName = "main";
        VkPipelineVertexInputStateCreateInfo vin = {VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO};
        VkPipelineInputAssemblyStateCreateInfo ia = {VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO};
        ia.topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
        VkPipelineViewportStateCreateInfo vp = {VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO};
        vp.viewportCount = 1;
        vp.scissorCount = 1;
        VkPipelineRasterizationStateCreateInfo rs = {VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO};
        rs.polygonMode = VK_POLYGON_MODE_FILL;
        rs.cullMode = VK_CULL_MODE_NONE;
        rs.frontFace = VK_FRONT_FACE_COUNTER_CLOCKWISE;
        rs.lineWidth = 1.0f;
        VkPipelineMultisampleStateCreateInfo ms = {VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO};
        ms.rasterizationSamples = VK_SAMPLE_COUNT_1_BIT;
        VkPipelineColorBlendAttachmentState cba = {};
        cba.colorWriteMask = 0xF;
        VkPipelineColorBlendStateCreateInfo cb = {VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO};
        cb.attachmentCount = 1;
        cb.pAttachments = &cba;
        VkDynamicState dyn[2] = {VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR};
        VkPipelineDynamicStateCreateInfo ds = {VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO};
        ds.dynamicStateCount = 2;
        ds.pDynamicStates = dyn;
        VkGraphicsPipelineCreateInfo gp = {VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO};
        gp.stageCount = 2;
        gp.pStages = st;
        gp.pVertexInputState = &vin;
        gp.pInputAssemblyState = &ia;
        gp.pViewportState = &vp;
        gp.pRasterizationState = &rs;
        gp.pMultisampleState = &ms;
        gp.pColorBlendState = &cb;
        gp.pDynamicState = &ds;
        gp.layout = pipelineLayout;
        gp.renderPass = renderPass;
        gp.subpass = 0;
        r = vk().vkCreateGraphicsPipelines(device(), VK_NULL_HANDLE, 1, &gp, nullptr, &pipeline);
        vk().vkDestroyShaderModule(device(), vs, nullptr);
        vk().vkDestroyShaderModule(device(), fs, nullptr);
        if (r != VK_SUCCESS) {
            return fail(vkErr("vkCreateGraphicsPipelines", r));
        }
        return true;
    }

    void destroyPipeline()
    {
        if (pipeline) {
            vk().vkDestroyPipeline(device(), pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        if (renderPass) {
            vk().vkDestroyRenderPass(device(), renderPass, nullptr);
            renderPass = VK_NULL_HANDLE;
        }
    }

    void destroySwapchain()
    {
        for (auto f : framebuffers) {
            vk().vkDestroyFramebuffer(device(), f, nullptr);
        }
        framebuffers.clear();
        for (auto v : swapViews) {
            vk().vkDestroyImageView(device(), v, nullptr);
        }
        swapViews.clear();
        for (auto s : renderDone) {
            vk().vkDestroySemaphore(device(), s, nullptr);
        }
        renderDone.clear();
        swapImages.clear();
        if (swapchain) {
            vk().vkDestroySwapchainKHR(device(), swapchain, nullptr);
            swapchain = VK_NULL_HANDLE;
        }
    }

    bool createSwapchain()
    {
        // Nothing may still use the old one
        {
            std::lock_guard<std::mutex> hold(dev.queueLock);
            vk().vkQueueWaitIdle(dev.queue);
        }
        VkSwapchainKHR old = swapchain;
        swapchain = VK_NULL_HANDLE;
        for (auto f : framebuffers) {
            vk().vkDestroyFramebuffer(device(), f, nullptr);
        }
        framebuffers.clear();
        for (auto v : swapViews) {
            vk().vkDestroyImageView(device(), v, nullptr);
        }
        swapViews.clear();
        for (auto s : renderDone) {
            vk().vkDestroySemaphore(device(), s, nullptr);
        }
        renderDone.clear();

        VkSurfaceCapabilitiesKHR caps;
        VkResult r = vkGetPhysicalDeviceSurfaceCapabilitiesKHR(dev.gpu, surface, &caps);
        if (r != VK_SUCCESS) {
            if (old) {
                vk().vkDestroySwapchainKHR(device(), old, nullptr);
            }
            return fail(vkErr("surface capabilities", r));
        }

        uint32_t count = 0;
        vkGetPhysicalDeviceSurfaceFormatsKHR(dev.gpu, surface, &count, nullptr);
        std::vector<VkSurfaceFormatKHR> formats(count);
        vkGetPhysicalDeviceSurfaceFormatsKHR(dev.gpu, surface, &count, formats.data());
        VkSurfaceFormatKHR chosen = formats.empty() ? VkSurfaceFormatKHR{VK_FORMAT_R8G8B8A8_UNORM, VK_COLOR_SPACE_SRGB_NONLINEAR_KHR}
                                                    : formats[0];
        for (auto& f : formats) {
            // UNORM: the stream's values are already gamma encoded
            if ((f.format == VK_FORMAT_R8G8B8A8_UNORM || f.format == VK_FORMAT_B8G8R8A8_UNORM) &&
                    f.colorSpace == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) {
                chosen = f;
                break;
            }
        }

        vkGetPhysicalDeviceSurfacePresentModesKHR(dev.gpu, surface, &count, nullptr);
        std::vector<VkPresentModeKHR> modes(count);
        vkGetPhysicalDeviceSurfacePresentModesKHR(dev.gpu, surface, &count, modes.data());
        // Latest frame first, no waiting for the display when another comes
        VkPresentModeKHR mode = VK_PRESENT_MODE_FIFO_KHR;
        for (auto m : modes) {
            if (m == VK_PRESENT_MODE_MAILBOX_KHR) {
                mode = m;
            }
        }

        // Never pre-rotated: on a panel that's portrait by nature (Retroid Pocket 6) the window
        // reports a quarter turn and a swapped extent; with IDENTITY at the window's own size, the
        // compositor turns it as it does any window (as for the built-in Lossless Scaling)
        VkSurfaceTransformFlagBitsKHR transform = VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR;
        if (!(caps.supportedTransforms & VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR)) {
            transform = caps.currentTransform;
        }
        VkExtent2D ext = caps.currentExtent;
        const bool quarterTurn = (caps.currentTransform & (VK_SURFACE_TRANSFORM_ROTATE_90_BIT_KHR |
                VK_SURFACE_TRANSFORM_ROTATE_270_BIT_KHR | VK_SURFACE_TRANSFORM_HORIZONTAL_MIRROR_ROTATE_90_BIT_KHR |
                VK_SURFACE_TRANSFORM_HORIZONTAL_MIRROR_ROTATE_270_BIT_KHR)) != 0;
        if (transform == VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR && quarterTurn &&
                ext.width != UINT32_MAX && ext.height != UINT32_MAX) {
            std::swap(ext.width, ext.height);
        }
        const int ww = ANativeWindow_getWidth(window);
        const int wh = ANativeWindow_getHeight(window);
        if (ext.width == 0 || ext.width == UINT32_MAX || ext.height == 0 || ext.height == UINT32_MAX) {
            ext.width = ww > 0 ? uint32_t(ww) : uint32_t(config.width);
            ext.height = wh > 0 ? uint32_t(wh) : uint32_t(config.height);
        }
        if (ww > 0 && wh > 0 && (ext.width > ext.height) != (ww > wh)) {
            std::swap(ext.width, ext.height);
        }
        extent = ext;

        VkCompositeAlphaFlagBitsKHR alpha = VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
        if (!(caps.supportedCompositeAlpha & alpha)) {
            const VkCompositeAlphaFlagBitsKHR order[] = {VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR,
                    VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR, VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR};
            for (auto a : order) {
                if (caps.supportedCompositeAlpha & a) {
                    alpha = a;
                    break;
                }
            }
        }

        uint32_t images = std::max(caps.minImageCount, 3u);
        if (caps.maxImageCount > 0) {
            images = std::min(images, caps.maxImageCount);
        }
        VkSwapchainCreateInfoKHR ci = {VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR};
        ci.surface = surface;
        ci.minImageCount = images;
        ci.imageFormat = chosen.format;
        ci.imageColorSpace = chosen.colorSpace;
        ci.imageExtent = extent;
        ci.imageArrayLayers = 1;
        ci.imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
        ci.imageSharingMode = VK_SHARING_MODE_EXCLUSIVE;
        ci.preTransform = transform;
        ci.compositeAlpha = alpha;
        ci.presentMode = mode;
        ci.clipped = VK_TRUE;
        ci.oldSwapchain = old;
        r = vk().vkCreateSwapchainKHR(device(), &ci, nullptr, &swapchain);
        if (old) {
            vk().vkDestroySwapchainKHR(device(), old, nullptr);
        }
        if (r != VK_SUCCESS) {
            swapchain = VK_NULL_HANDLE;
            return fail(vkErr("vkCreateSwapchainKHR", r));
        }
        swapFormat = chosen.format;
        LOGI("swapchain %ux%u (window %dx%d, transform 0x%x, %s)", extent.width, extent.height, ww, wh,
             unsigned(caps.currentTransform), mode == VK_PRESENT_MODE_MAILBOX_KHR ? "mailbox" : "fifo");

        if (!createPipeline(swapFormat)) {
            return false;
        }

        vk().vkGetSwapchainImagesKHR(device(), swapchain, &count, nullptr);
        swapImages.resize(count);
        vk().vkGetSwapchainImagesKHR(device(), swapchain, &count, swapImages.data());
        for (VkImage img : swapImages) {
            VkImageViewCreateInfo vi = {VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
            vi.image = img;
            vi.viewType = VK_IMAGE_VIEW_TYPE_2D;
            vi.format = swapFormat;
            vi.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            VkImageView view = VK_NULL_HANDLE;
            vk().vkCreateImageView(device(), &vi, nullptr, &view);
            swapViews.push_back(view);
            VkFramebufferCreateInfo fi = {VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO};
            fi.renderPass = renderPass;
            fi.attachmentCount = 1;
            fi.pAttachments = &view;
            fi.width = extent.width;
            fi.height = extent.height;
            fi.layers = 1;
            VkFramebuffer fb = VK_NULL_HANDLE;
            vk().vkCreateFramebuffer(device(), &fi, nullptr, &fb);
            framebuffers.push_back(fb);
            VkSemaphoreCreateInfo si = {VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
            VkSemaphore done = VK_NULL_HANDLE;
            vk().vkCreateSemaphore(device(), &si, nullptr, &done);
            renderDone.push_back(done);
        }
        return true;
    }

    void setColor()
    {
        // rgb = col0 * y + col1 * cb + col2 * cr
        float kr, kb;
        switch (config.colorSpace) {
            case 0: kr = 0.299f; kb = 0.114f; break;     // BT.601
            case 2: kr = 0.2627f; kb = 0.0593f; break;   // BT.2020
            default: kr = 0.2126f; kb = 0.0722f; break;  // BT.709
        }
        const float kg = 1.0f - kr - kb;
        const float crR = 2.0f * (1.0f - kr);
        const float cbB = 2.0f * (1.0f - kb);
        const float cbG = -cbB * kb / kg;
        const float crG = -crR * kr / kg;
        const float m[12] = {
                1.0f, 1.0f, 1.0f, 0.0f,
                0.0f, cbG, cbB, 0.0f,
                crR, crG, 0.0f, 0.0f,
        };
        memcpy(push, m, sizeof(m));
        if (config.fullRange) {
            push[12] = 0.0f;
            push[13] = 1.0f;
            push[14] = 1.0f;
        }
        else {
            push[12] = 16.0f / 255.0f;
            push[13] = 255.0f / 219.0f;
            push[14] = 255.0f / 224.0f;
        }
        push[15] = 128.0f / 255.0f;
    }

    bool init(ANativeWindow* w)
    {
        if (!dev.init(true, &error)) {
            LOGE("%s", error.c_str());
            return false;
        }
        window = w;
        ANativeWindow_acquire(window);
        VkAndroidSurfaceCreateInfoKHR si = {VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR};
        si.window = window;
        VkResult r = vkCreateAndroidSurfaceKHR(dev.instance, &si, nullptr, &surface);
        if (r != VK_SUCCESS) {
            return fail(vkErr("vkCreateAndroidSurfaceKHR", r));
        }
        setColor();
        return createDecoder() && createCommands() && createPlanes() && createSwapchain();
    }

    Result decodeFrame(const uint8_t* data, size_t size)
    {
        if (!PwFraming::parse(data, size, geometry, parsed, error)) {
            return DROPPED;
        }
        // Every frame on its own: a run of dropped frames can't leave stale sequence state behind
        pyrowave_decoder_clear(decoder);
        for (const auto& span : parsed.spans) {
            pyrowave_result pr = pyrowave_decoder_push_packet(decoder, data + span.offset, span.size);
            if (pr != PYROWAVE_SUCCESS) {
                error = std::string("decoder refused a packet: ") + pwResult(pr);
                return DROPPED;
            }
        }
        if (!pyrowave_decoder_decode_is_ready(decoder, false)) {
            error = "frame is incomplete";
            return DROPPED;
        }

        Slot& s = slots[slot];
        vk().vkWaitForFences(device(), 1, &s.fence, VK_TRUE, UINT64_MAX);

        uint32_t index = 0;
        VkResult r = vk().vkAcquireNextImageKHR(device(), swapchain, 200000000ull, s.acquired, VK_NULL_HANDLE, &index);
        if (r == VK_ERROR_OUT_OF_DATE_KHR) {
            if (!createSwapchain()) {
                return DROPPED;
            }
            r = vk().vkAcquireNextImageKHR(device(), swapchain, 200000000ull, s.acquired, VK_NULL_HANDLE, &index);
        }
        if (r == VK_TIMEOUT || r == VK_NOT_READY) {
            error = "no picture to draw on yet";
            return DROPPED;
        }
        if (r == VK_ERROR_SURFACE_LOST_KHR) {
            error = "the surface went away";
            return DROPPED;
        }
        if (r != VK_SUCCESS && r != VK_SUBOPTIMAL_KHR) {
            error = vkErr("vkAcquireNextImageKHR", r);
            return r == VK_ERROR_DEVICE_LOST ? FAILED : DROPPED;
        }

        // Decode after the last draw read the planes, then draw after the decode wrote them
        pyrowave_gpu_buffers buffers = {};
        for (int p = 0; p < 3; p++) {
            auto& v = buffers.planes[p];
            v.image = planes[p];
            v.width = planeWidth[p];
            v.height = planeHeight[p];
            v.image_format = VK_FORMAT_R8_UNORM;
            v.view_format = VK_FORMAT_R8_UNORM;
            v.aspect = VK_IMAGE_ASPECT_COLOR_BIT;
            v.swizzle = VK_COMPONENT_SWIZZLE_IDENTITY;
            v.layout = VK_IMAGE_LAYOUT_GENERAL;
        }
        // (PyroWave reads a wait value of 0 as a binary semaphore: before the first draw there's
        // nothing to wait for anyway)
        pyrowave_gpu_sync_operation acquire = {};
        acquire.sync = {timelineValue != 0 ? timeline : VK_NULL_HANDLE, timelineValue};
        pyrowave_gpu_sync_operation release = {};
        release.sync = {timeline, timelineValue + 1};
        pyrowave_result pr = pyrowave_decoder_decode_gpu_buffer(decoder, &acquire, &release, &buffers);
        if (pr != PYROWAVE_SUCCESS) {
            error = std::string("GPU decode: ") + pwResult(pr);
            // The acquired image still has to go back: present nothing new by drawing black
        }
        else {
            timelineValue++;
        }

        VkCommandBuffer cmd = s.cmd;
        vk().vkResetCommandBuffer(cmd, 0);
        VkCommandBufferBeginInfo bi = {VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        bi.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        vk().vkBeginCommandBuffer(cmd, &bi);
        VkClearValue clear = {};
        VkRenderPassBeginInfo rb = {VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO};
        rb.renderPass = renderPass;
        rb.framebuffer = framebuffers[index];
        rb.renderArea = {{0, 0}, extent};
        rb.clearValueCount = 1;
        rb.pClearValues = &clear;
        vk().vkCmdBeginRenderPass(cmd, &rb, VK_SUBPASS_CONTENTS_INLINE);
        if (pr == PYROWAVE_SUCCESS) {
            // The whole picture, its shape kept (bars where the window is another shape)
            const float sx = float(extent.width) / float(config.width);
            const float sy = float(extent.height) / float(config.height);
            const float scale = std::min(sx, sy);
            const float w = float(config.width) * scale;
            const float h = float(config.height) * scale;
            VkViewport vp = {(float(extent.width) - w) * 0.5f, (float(extent.height) - h) * 0.5f, w, h, 0.0f, 1.0f};
            VkRect2D sc = {{0, 0}, extent};
            vk().vkCmdSetViewport(cmd, 0, 1, &vp);
            vk().vkCmdSetScissor(cmd, 0, 1, &sc);
            vk().vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline);
            vk().vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pipelineLayout, 0, 1, &set, 0, nullptr);
            vk().vkCmdPushConstants(cmd, pipelineLayout, VK_SHADER_STAGE_FRAGMENT_BIT, 0, sizeof(push), push);
            vk().vkCmdDraw(cmd, 3, 1, 0, 0);
        }
        vk().vkCmdEndRenderPass(cmd);
        vk().vkEndCommandBuffer(cmd);

        VkSemaphore waits[2] = {s.acquired, timeline};
        VkPipelineStageFlags stages[2] = {VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
                                          VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT};
        uint64_t waitValues[2] = {0, timelineValue};
        VkSemaphore signals[2] = {renderDone[index], timeline};
        uint64_t signalValues[2] = {0, timelineValue + 1};
        VkTimelineSemaphoreSubmitInfo ts = {VK_STRUCTURE_TYPE_TIMELINE_SEMAPHORE_SUBMIT_INFO};
        ts.waitSemaphoreValueCount = 2;
        ts.pWaitSemaphoreValues = waitValues;
        ts.signalSemaphoreValueCount = 2;
        ts.pSignalSemaphoreValues = signalValues;
        VkSubmitInfo si = {VK_STRUCTURE_TYPE_SUBMIT_INFO};
        si.pNext = &ts;
        si.waitSemaphoreCount = 2;
        si.pWaitSemaphores = waits;
        si.pWaitDstStageMask = stages;
        si.commandBufferCount = 1;
        si.pCommandBuffers = &cmd;
        si.signalSemaphoreCount = 2;
        si.pSignalSemaphores = signals;
        vk().vkResetFences(device(), 1, &s.fence);
        {
            std::lock_guard<std::mutex> hold(dev.queueLock);
            r = vk().vkQueueSubmit(dev.queue, 1, &si, s.fence);
            if (r == VK_SUCCESS) {
                timelineValue++;
                VkPresentInfoKHR pi = {VK_STRUCTURE_TYPE_PRESENT_INFO_KHR};
                pi.waitSemaphoreCount = 1;
                pi.pWaitSemaphores = &renderDone[index];
                pi.swapchainCount = 1;
                pi.pSwapchains = &swapchain;
                pi.pImageIndices = &index;
                VkResult pres = vk().vkQueuePresentKHR(dev.queue, &pi);
                if (pres == VK_ERROR_OUT_OF_DATE_KHR || pres == VK_SUBOPTIMAL_KHR) {
                    needsSwapchain = true;
                }
            }
        }
        slot = (slot + 1) % kSlots;
        if (r != VK_SUCCESS) {
            error = vkErr("vkQueueSubmit", r);
            return r == VK_ERROR_DEVICE_LOST ? FAILED : DROPPED;
        }
        if (needsSwapchain) {
            needsSwapchain = false;
            createSwapchain();
        }
        return pr == PYROWAVE_SUCCESS ? DECODED : DROPPED;
    }

    bool needsSwapchain = false;

    void release()
    {
        if (dev.device) {
            std::lock_guard<std::mutex> hold(dev.queueLock);
            vk().vkDeviceWaitIdle(device());
        }
        if (decoder) {
            pyrowave_decoder_destroy(decoder);
            decoder = nullptr;
        }
        if (dev.device) {
            destroySwapchain();
            destroyPipeline();
            if (pool) vk().vkDestroyDescriptorPool(device(), pool, nullptr);
            if (pipelineLayout) vk().vkDestroyPipelineLayout(device(), pipelineLayout, nullptr);
            if (setLayout) vk().vkDestroyDescriptorSetLayout(device(), setLayout, nullptr);
            if (sampler) vk().vkDestroySampler(device(), sampler, nullptr);
            for (int p = 0; p < 3; p++) {
                if (planeViews[p]) vk().vkDestroyImageView(device(), planeViews[p], nullptr);
                if (planes[p]) vk().vkDestroyImage(device(), planes[p], nullptr);
                if (planeMemory[p]) vk().vkFreeMemory(device(), planeMemory[p], nullptr);
            }
            for (auto& s : slots) {
                if (s.fence) vk().vkDestroyFence(device(), s.fence, nullptr);
                if (s.acquired) vk().vkDestroySemaphore(device(), s.acquired, nullptr);
            }
            if (commandPool) vk().vkDestroyCommandPool(device(), commandPool, nullptr);
            if (timeline) vk().vkDestroySemaphore(device(), timeline, nullptr);
        }
        if (surface && dev.instance) {
            vkDestroySurfaceKHR(dev.instance, surface, nullptr);
            surface = VK_NULL_HANDLE;
        }
        dev.release();
        if (window) {
            ANativeWindow_release(window);
            window = nullptr;
        }
    }
};

bool probe(std::string* why)
{
    // A device and a small decoder, then gone again
    Device d;
    bool ok = d.init(false, why);
    if (ok) {
        pyrowave_decoder_create_info info = {};
        info.device = d.pw;
        info.width = 256;
        info.height = 256;
        info.chroma = PYROWAVE_CHROMA_SUBSAMPLING_420;
        info.fragment_path = pyrowave_decoder_device_prefers_fragment_path(d.pw);
        pyrowave_decoder dec = nullptr;
        pyrowave_result r = pyrowave_decoder_create(&info, &dec);
        if (r != PYROWAVE_SUCCESS) {
            *why = std::string("PyroWave decoder: ") + pwResult(r);
            ok = false;
        }
        else {
            pyrowave_decoder_destroy(dec);
        }
    }
    d.release();
    return ok;
}

Session* create(ANativeWindow* window, const Config& config, std::string* why)
{
    if (!window || config.width <= 0 || config.height <= 0 || (config.width & 1) || (config.height & 1)) {
        *why = "no surface, or an odd picture size";
        return nullptr;
    }
    auto* s = new Session();
    s->config = config;
    if (!s->init(window)) {
        *why = s->error;
        s->release();
        delete s;
        return nullptr;
    }
    return s;
}

Result decode(Session* s, const uint8_t* data, size_t size)
{
    return s ? s->decodeFrame(data, size) : FAILED;
}

const std::string& lastError(Session* s)
{
    static const std::string none;
    return s ? s->error : none;
}

void destroy(Session* s)
{
    if (s) {
        s->release();
        delete s;
    }
}

}
