#pragma once
​#include <atomic>
#include <cstdint>
#include <memory>
#include <oboe/Oboe.h>
​#include "energy_vad.h"
#include "ring_buffer.h"
​namespace vani {
​struct MicChunkHeader {
int64_t capture_ns;
int64_t read_latency_ns;
int64_t vad_ns;
int32_t vad_state;
float rms_db;
int32_t sample_count;
};
​class OboeMicPipe : public oboe::AudioStreamDataCallback,
public oboe::AudioStreamErrorCallback {
public:
static constexpr int32_t kSampleRate = 16000;
static constexpr int32_t kChannelCount = 1;
static constexpr int32_t kChunkSamples = 160;  // 10 ms micro-chunks @ 16kHz
static constexpr size_t kRingCapacity = 32768; // ~2.0s buffer (power of 2)
​OboeMicPipe();
~OboeMicPipe() override;
​bool start(float vad_threshold_db, int32_t hangover_frames);
void stop();
bool isRunning() const { return running_.load(std::memory_order_acquire); }
​void setVadThreshold(float threshold_db, int32_t hangover_frames);
int32_t drain(int16_t* dst, int32_t max_samples, MicChunkHeader* out_header);
​bool isExclusive() const { return exclusive_.load(std::memory_order_relaxed); }
int32_t audioApi() const { return audio_api_.load(std::memory_order_relaxed); }
int32_t framesPerBurst() const { return frames_per_burst_.load(std::memory_order_relaxed); }
​oboe::DataCallbackResult onAudioReady(
oboe::AudioStream* stream,
void* audio_data,
int32_t num_frames) override;
​void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override;
​private:
bool openStream();
​std::shared_ptroboe::AudioStream stream_;
SpscRingBuffer<kRingCapacity> ring_;
EnergyVad vad_;
​std::atomic<bool> running_{false};
std::atomic<bool> exclusive_{false};
std::atomic<int32_t> audio_api_{0};
std::atomic<int32_t> frames_per_burst_{kChunkSamples};
​std::atomic<int64_t> last_capture_ns_{0};
std::atomic<int64_t> last_read_latency_ns_{1500000};
std::atomic<int64_t> last_vad_ns_{0};
std::atomic<int32_t> last_vad_state_{0};
std::atomic<float> last_rms_db_{-90.0f};
std::atomic<float> vad_threshold_db_{-36.0f};
std::atomic<int32_t> hangover_frames_{14};
};
​}  // namespace vani
