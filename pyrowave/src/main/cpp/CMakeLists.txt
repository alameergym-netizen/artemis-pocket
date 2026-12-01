cmake_minimum_required(VERSION 3.22.1)
project(pocketpw LANGUAGES C CXX)

# Pocket Nexus: the PyroWave codec (vendored as Nonary's moonlight-qt vendors it for Vibepollo:
# pyrowave 186f0393 with its local patches, and the Granite subset it links; see
# vendor/VENDOR.txt), and our decoder session (decode on the GPU, draw to the stream's surface).
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

set(PW "${CMAKE_CURRENT_SOURCE_DIR}/../../../vendor")

add_library(pyrowave-codec STATIC
    ${PW}/pyrowave_c.cpp
    ${PW}/pyrowave_common.cpp
    ${PW}/pyrowave_decoder.cpp
    ${PW}/pyrowave_encoder.cpp
    ${PW}/Granite/video/scaler.cpp
    ${PW}/Granite/math/aabb.cpp
    ${PW}/Granite/math/frustum.cpp
    ${PW}/Granite/math/interpolation.cpp
    ${PW}/Granite/math/math.cpp
    ${PW}/Granite/math/muglm/muglm.cpp
    ${PW}/Granite/math/transforms.cpp
    ${PW}/Granite/util/aligned_alloc.cpp
    ${PW}/Granite/util/arena_allocator.cpp
    ${PW}/Granite/util/cli_parser.cpp
    ${PW}/Granite/util/dynamic_library.cpp
    ${PW}/Granite/util/environment.cpp
    ${PW}/Granite/util/logging.cpp
    ${PW}/Granite/util/message_queue.cpp
    ${PW}/Granite/util/slab_allocator.cpp
    ${PW}/Granite/util/string_helpers.cpp
    ${PW}/Granite/util/thread_id.cpp
    ${PW}/Granite/util/thread_name.cpp
    ${PW}/Granite/util/thread_priority.cpp
    ${PW}/Granite/util/timeline_trace_file.cpp
    ${PW}/Granite/util/timer.cpp
    ${PW}/Granite/vulkan/breadcrumbs.cpp
    ${PW}/Granite/vulkan/buffer.cpp
    ${PW}/Granite/vulkan/buffer_pool.cpp
    ${PW}/Granite/vulkan/command_buffer.cpp
    ${PW}/Granite/vulkan/command_pool.cpp
    ${PW}/Granite/vulkan/context.cpp
    ${PW}/Granite/vulkan/cookie.cpp
    ${PW}/Granite/vulkan/descriptor_set.cpp
    ${PW}/Granite/vulkan/device.cpp
    ${PW}/Granite/vulkan/event_manager.cpp
    ${PW}/Granite/vulkan/fence.cpp
    ${PW}/Granite/vulkan/fence_manager.cpp
    ${PW}/Granite/vulkan/image.cpp
    ${PW}/Granite/vulkan/indirect_layout.cpp
    ${PW}/Granite/vulkan/memory_allocator.cpp
    ${PW}/Granite/vulkan/pipeline_cache.cpp
    ${PW}/Granite/vulkan/pipeline_event.cpp
    ${PW}/Granite/vulkan/query_pool.cpp
    ${PW}/Granite/vulkan/render_pass.cpp
    ${PW}/Granite/vulkan/renderdoc_capture.cpp
    ${PW}/Granite/vulkan/rtas.cpp
    ${PW}/Granite/vulkan/sampler.cpp
    ${PW}/Granite/vulkan/semaphore.cpp
    ${PW}/Granite/vulkan/semaphore_manager.cpp
    ${PW}/Granite/vulkan/shader.cpp
    ${PW}/Granite/vulkan/texture/texture_format.cpp
    ${PW}/Granite/vulkan/wsi.cpp
    ${PW}/Granite/vulkan/wsi_pacer.cpp
    ${PW}/Granite/third_party/volk/volk.c
)
target_include_directories(pyrowave-codec PUBLIC
    ${PW}
    ${PW}/shaders
    ${PW}/Granite/video
    ${PW}/Granite/vulkan
    ${PW}/Granite/util
    ${PW}/Granite/math
    ${PW}/Granite/application/global
    ${PW}/Granite/third_party/volk
    ${PW}/Granite/third_party/renderdoc
    ${PW}/Granite/third_party/khronos/vulkan-headers/include
)
# Upstream's standalone configuration: shipping Granite, FP32 math with reduced-range storage
target_compile_definitions(pyrowave-codec PUBLIC
    GRANITE_SHIPPING GRANITE_RENDERDOC_CAPTURE PYROWAVE_PRECISION=1 VK_USE_PLATFORM_ANDROID_KHR=1)
target_compile_options(pyrowave-codec PRIVATE -w -fvisibility=hidden -fvisibility-inlines-hidden)

find_library(log-lib log)
find_library(android-lib android)

add_library(pocketpw SHARED
    pw_jni.cpp
    pw_session.cpp
    pw_framing.cpp
)
target_include_directories(pocketpw PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
target_link_libraries(pocketpw PRIVATE pyrowave-codec ${android-lib} ${log-lib} dl)
target_compile_options(pocketpw PRIVATE -fvisibility=hidden)

# Granite's x86 math wants SSE4.1 (Android's x86_64 has it); arm64 uses NEON
if(ANDROID_ABI STREQUAL "x86_64")
    target_compile_options(pyrowave-codec PRIVATE -msse4.1)
endif()
