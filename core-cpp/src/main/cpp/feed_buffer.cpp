#include "feed_buffer.h"
#include <cstring>

namespace efal::wire {

namespace {
constexpr uint32_t kEfalWireMagic = 0x4546414CU; // "EFAL"
}

bool parseFeedPacketHeader(
    const uint8_t* buffer,
    size_t byteLength,
    FeedPacketHeader& outHeader
) noexcept {
    if (!buffer || byteLength < 16U) {
        return false;
    }

    uint32_t magic = 0;
    uint16_t version = 0;
    uint16_t count = 0;
    int64_t ts = 0;

    std::memcpy(&magic, buffer + 0, sizeof(uint32_t));
    std::memcpy(&version, buffer + 4, sizeof(uint16_t));
    std::memcpy(&count, buffer + 6, sizeof(uint16_t));
    std::memcpy(&ts, buffer + 8, sizeof(int64_t));

    if (magic != kEfalWireMagic || version == 0U) {
        return false;
    }

    outHeader.magic = magic;
    outHeader.version = version;
    outHeader.itemCount = count;
    outHeader.serverTimestampMs = ts;
    return true;
}

} // namespace efal::wire
