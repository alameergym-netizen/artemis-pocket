// SPDX-License-Identifier: GPL-3.0-or-later
// Pocket Nexus: one PyroWave stream on a Vulkan device of its own: the frames decoded on the GPU
// (PyroWave's own decoder, the fragment path on mobile GPUs) into three planes, then drawn to the
// stream's surface (a swapchain on its ANativeWindow) with the stream's YCbCr matrix and range.
#pragma once

#include <cstddef>
#include <cstdint>
#include <string>

struct ANativeWindow;

namespace PwSession {

struct Config {
    int width = 0;
    int height = 0;
    // 0: BT.601, 1: BT.709, 2: BT.2020 (Moonlight's COLORSPACE_* values)
    int colorSpace = 1;
    bool fullRange = false;
};

struct Session;

// The device can run the decoder (Vulkan 1.3 and the features PyroWave needs). Blocking; why
// not goes to *why.
bool probe(std::string* why);

// Takes a reference on window. null on failure (why says why).
Session* create(ANativeWindow* window, const Config& config, std::string* why);

enum Result {
    DECODED = 0,
    // Not a complete or valid frame (or no picture to show it on right now): the next one replaces it
    DROPPED = 1,
    // The device was lost: the stream can't go on with PyroWave
    FAILED = -1,
};

Result decode(Session* s, const uint8_t* data, size_t size);

const std::string& lastError(Session* s);

void destroy(Session* s);

}
