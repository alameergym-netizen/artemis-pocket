// SPDX-License-Identifier: GPL-3.0-or-later
// Ported from Nonary's moonlight-qt pyrowaveframing.cpp (GPLv3); see pw_framing.hpp.
#include "pw_framing.hpp"

#include <algorithm>

namespace PwFraming {

namespace {

// Bitstream constants (pyrowave bitstream/bitstream.md)
constexpr int kDecompositionLevels = 5;
constexpr int kBlockSize = 32;
constexpr int kMinimumImageSize = 128;
constexpr size_t kHeaderBytes = 8;
constexpr uint32_t kHeaderWords = 2;
constexpr uint32_t kPaddingMagic = 0xFFFFFFFFu;

uint32_t readU32(const uint8_t* p)
{
    return uint32_t(p[0]) | (uint32_t(p[1]) << 8) | (uint32_t(p[2]) << 16) | (uint32_t(p[3]) << 24);
}

int alignedExtent(int extent)
{
    int aligned = (extent + kBlockSize - 1) / kBlockSize * kBlockSize;
    return std::max(aligned, kMinimumImageSize);
}

bool checkSequenceHeader(uint32_t word0, uint32_t word1, const Geometry& g, uint32_t maxBlocks,
                         Frame& frame, std::string& error)
{
    const int width = int(word0 & 0x3FFF) + 1;
    const int height = int((word0 >> 14) & 0x3FFF) + 1;
    const uint32_t totalBlocks = word1 & 0xFFFFFF;
    const uint32_t code = (word1 >> 24) & 0x3;
    const bool chroma444 = ((word1 >> 26) & 0x1) != 0;

    if (code != 0) {
        error = "unsupported sequence header code " + std::to_string(code);
        return false;
    }
    if (width != g.width || height != g.height) {
        error = "sequence header size " + std::to_string(width) + "x" + std::to_string(height) +
                " differs from the stream";
        return false;
    }
    if (chroma444 != g.chroma444) {
        error = "sequence header chroma subsampling differs from the stream";
        return false;
    }
    if (totalBlocks > maxBlocks) {
        error = "sequence header announces more blocks than the frame can hold";
        return false;
    }
    frame.sequenceHeaderSeen = true;
    frame.announcedBlocks = totalBlocks;
    return true;
}

bool walkRecordFrame(const uint8_t* data, size_t size, uint32_t maxBlocks, const Geometry& g,
                     Frame& frame, std::string& error)
{
    size_t pos = 0;
    size_t spanStart = 0;
    uint32_t sequence = 0;

    auto skipTo = [&](size_t next) {
        if (pos > spanStart) {
            frame.spans.push_back({spanStart, pos - spanStart});
        }
        pos = spanStart = next;
    };

    while (pos < size) {
        if (size - pos < kHeaderBytes) {
            error = "trailing bytes shorter than a record header";
            return false;
        }
        const uint32_t word0 = readU32(data + pos);
        const uint32_t word1 = readU32(data + pos + 4);

        if (word0 == kPaddingMagic) {
            const uint64_t padBytes = kHeaderBytes + uint64_t(word1) * 4;
            if (padBytes > size - pos) {
                error = "padding record runs past the end of the frame";
                return false;
            }
            skipTo(pos + size_t(padBytes));
            continue;
        }

        if (word0 & 0x80000000u) {
            if (frame.sequenceHeaderSeen) {
                error = "second sequence header";
                return false;
            }
            if (!checkSequenceHeader(word0, word1, g, maxBlocks, frame, error)) {
                return false;
            }
            sequence = (word0 >> 28) & 0x7;
            pos += kHeaderBytes;
            continue;
        }

        // BitstreamHeader
        const uint32_t payloadWords = (word0 >> 16) & 0xFFF;
        const uint32_t blockIndex = word1 >> 8;
        if (!frame.sequenceHeaderSeen) {
            error = "block record before the sequence header";
            return false;
        }
        if (((word0 >> 28) & 0x7) != sequence) {
            error = "block record from another frame";
            return false;
        }
        if (payloadWords < kHeaderWords) {
            error = "block record shorter than its header";
            return false;
        }
        if (uint64_t(payloadWords) * 4 > size - pos) {
            error = "block record runs past the end of the frame";
            return false;
        }
        if (blockIndex >= maxBlocks) {
            error = "block index " + std::to_string(blockIndex) + " is out of range";
            return false;
        }
        frame.blockRecords++;
        pos += size_t(payloadWords) * 4;
    }
    skipTo(pos);
    return true;
}

bool walkPacket(const uint8_t* data, size_t base, size_t size, const Geometry& g, uint32_t maxBlocks,
                Frame& frame, std::string& error)
{
    size_t pos = 0;
    while (pos < size) {
        if (size - pos < kHeaderBytes) {
            error = "trailing bytes shorter than a record header";
            return false;
        }
        const uint32_t word0 = readU32(data + base + pos);
        const uint32_t word1 = readU32(data + base + pos + 4);
        if (word0 == kPaddingMagic) {
            error = "padding record inside a length-prefixed packet";
            return false;
        }
        if (word0 & 0x80000000u) {
            if (!checkSequenceHeader(word0, word1, g, maxBlocks, frame, error)) {
                return false;
            }
            pos += kHeaderBytes;
            continue;
        }
        const uint32_t payloadWords = (word0 >> 16) & 0xFFF;
        const uint32_t blockIndex = word1 >> 8;
        if (payloadWords < kHeaderWords) {
            error = "block record shorter than its header";
            return false;
        }
        if (uint64_t(payloadWords) * 4 > size - pos) {
            error = "block record runs past the end of the frame";
            return false;
        }
        if (blockIndex >= maxBlocks) {
            error = "block index " + std::to_string(blockIndex) + " is out of range";
            return false;
        }
        frame.blockRecords++;
        pos += size_t(payloadWords) * 4;
    }
    if (size != 0) {
        frame.spans.push_back({base, size});
    }
    return true;
}

}

uint32_t maxBlockCount(const Geometry& g)
{
    const int alignedWidth = alignedExtent(g.width);
    const int alignedHeight = alignedExtent(g.height);
    uint32_t blocks = 0;
    for (int level = 0; level < kDecompositionLevels; level++) {
        const int bandWidth = alignedWidth >> (level + 1);
        const int bandHeight = alignedHeight >> (level + 1);
        const uint32_t perBand = uint32_t((bandWidth + kBlockSize - 1) / kBlockSize) *
                                 uint32_t((bandHeight + kBlockSize - 1) / kBlockSize);
        const uint32_t bands = level == kDecompositionLevels - 1 ? 4 : 3;
        const uint32_t components = (level == 0 && !g.chroma444) ? 1 : 3;
        blocks += perBand * bands * components;
    }
    return blocks;
}

bool parse(const uint8_t* data, size_t size, const Geometry& g, Frame& frame, std::string& error)
{
    frame.spans.clear();
    frame.blockRecords = 0;
    frame.announcedBlocks = 0;
    frame.sequenceHeaderSeen = false;

    if (data == nullptr || size < kHeaderBytes || (size % 4) != 0) {
        error = "frame is empty or not word aligned";
        return false;
    }
    const uint32_t maxBlocks = maxBlockCount(g);
    const uint32_t firstWord = readU32(data);

    // A record-framed frame starts with a sequence header (bit 31 set); a packet count never does
    if (firstWord & 0x80000000u) {
        if (!walkRecordFrame(data, size, maxBlocks, g, frame, error)) {
            return false;
        }
    }
    else {
        const uint32_t count = firstWord;
        if (count == 0 || count > (size - 4) / 8) {
            error = "invalid packet count " + std::to_string(count);
            return false;
        }
        size_t pos = 4;
        for (uint32_t i = 0; i < count; i++) {
            if (size - pos < 4) {
                error = "packet length runs past the end of the frame";
                return false;
            }
            const uint32_t packetSize = readU32(data + pos);
            pos += 4;
            if (packetSize == 0 || (packetSize % 4) != 0 || packetSize > size - pos) {
                error = "invalid packet length " + std::to_string(packetSize);
                return false;
            }
            if (!walkPacket(data, pos, packetSize, g, maxBlocks, frame, error)) {
                return false;
            }
            pos += packetSize;
        }
        if (pos != size) {
            error = "bytes after the last packet";
            return false;
        }
    }

    if (!frame.sequenceHeaderSeen) {
        error = "frame has no sequence header";
        return false;
    }
    if (frame.blockRecords != frame.announcedBlocks) {
        error = "frame carries " + std::to_string(frame.blockRecords) + " of " +
                std::to_string(frame.announcedBlocks) + " announced blocks";
        return false;
    }
    return true;
}

}
