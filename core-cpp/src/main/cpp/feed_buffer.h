#pragma once

#include <cstddef>
#include <cstdint>

namespace efal::wire {

struct FeedPacketHeader {
    uint32_t magic;
    uint16_t version;
    uint16_t itemCount;
    int64_t serverTimestampMs;
};

bool parseFeedPacketHeader(
    const uint8_t* buffer,
    size_t byteLength,
    FeedPacketHeader& outHeader
) noexcept;

} // namespace efal::wire
