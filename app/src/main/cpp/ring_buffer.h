#pragma once
​#include <atomic>
#include <cstddef>
#include <cstdint>
#include <cstring>
​namespace vani {
​// Lock-free single-producer single-consumer (SPSC) PCM16 ring buffer.
// Capacity must be a power of two for bitmask wrap without modulo division.
template <size_t CapacitySamples>
class SpscRingBuffer {
static_assert((CapacitySamples & (CapacitySamples - 1)) == 0, "CapacitySamples must be power of 2");
​public:
SpscRingBuffer() : head_(0), tail_(0) {}
​void reset() {
head_.store(0, std::memory_order_relaxed);
tail_.store(0, std::memory_order_relaxed);
}
​size_t write(const int16_t* src, size_t count) {
const size_t head = head_.load(std::memory_order_relaxed);
const size_t tail = tail_.load(std::memory_order_acquire);
const size_t avail = CapacitySamples - (head - tail);
const size_t to_write = count < avail ? count : avail;
if (to_write == 0) return 0;
​const size_t idx = head & kMask;
const size_t first = CapacitySamples - idx;
if (to_write <= first) {
std::memcpy(&buf_[idx], src, to_write * sizeof(int16_t));
} else {
std::memcpy(&buf_[idx], src, first * sizeof(int16_t));
std::memcpy(&buf_[0], src + first, (to_write - first) * sizeof(int16_t));
}
head_.store(head + to_write, std::memory_order_release);
return to_write;
}
​size_t read(int16_t* dst, size_t max_count) {
const size_t tail = tail_.load(std::memory_order_relaxed);
const size_t head = head_.load(std::memory_order_acquire);
const size_t avail = head - tail;
const size_t to_read = max_count < avail ? max_count : avail;
if (to_read == 0) return 0;
​const size_t idx = tail & kMask;
const size_t first = CapacitySamples - idx;
if (to_read <= first) {
std::memcpy(dst, &buf_[idx], to_read * sizeof(int16_t));
} else {
std::memcpy(dst, &buf_[idx], first * sizeof(int16_t));
std::memcpy(dst + first, &buf_[0], (to_read - first) * sizeof(int16_t));
}
tail_.store(tail + to_read, std::memory_order_release);
return to_read;
}
​size_t available() const {
return head_.load(std::memory_order_acquire) - tail_.load(std::memory_order_relaxed);
}
​private:
static constexpr size_t kMask = CapacitySamples - 1;
alignas(64) std::atomic<size_t> head_;
alignas(64) std::atomic<size_t> tail_;
int16_t buf_[CapacitySamples]{};
};
​}  // namespace vani
