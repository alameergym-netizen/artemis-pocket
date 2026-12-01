// SPDX-License-Identifier: GPL-3.0-or-later
// Pocket Nexus: a PyroWave frame, as moonlight-common-c delivers it, split into the runs of
// records pyrowave_decoder_push_packet() takes. Ported from Nonary's moonlight-qt
// (app/streaming/video/pyrowave/pyrowaveframing.cpp, GPLv3) for whole frames only: a frame that
// lost packets never reaches the decoder (moonlight-common-c drops it), and the optional LZ4
// detail compression is never negotiated, so neither is handled here.
//
// Both framings of Vibepollo's docs/pyrowave-protocol.md:
//  - Record framing: a sequence header, block records and padding records
//    (0xFFFFFFFF, N, then N zero words), concatenated.
//  - Length-prefixed framing: [u32 count] { [u32 size] [packet] } * count.
// Every record is checked before it reaches the decoder: a block record shorter than its header,
// one running past the frame, a sequence header for another size or chroma mode, or an
// out-of-range block index rejects the whole frame. Frames are independent: the next one simply
// replaces it.
#pragma once

#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace PwFraming {

struct Span {
    size_t offset;
    size_t size;
};

struct Geometry {
    int width;
    int height;
    bool chroma444;
};

struct Frame {
    std::vector<Span> spans;
    uint32_t blockRecords = 0;
    uint32_t announcedBlocks = 0;
    bool sequenceHeaderSeen = false;
};

uint32_t maxBlockCount(const Geometry& g);

bool parse(const uint8_t* data, size_t size, const Geometry& g, Frame& frame, std::string& error);

}
