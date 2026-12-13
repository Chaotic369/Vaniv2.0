#include "oboe_mic_pipe.h"
​#include <android/log.h>
#include <ctime>
​#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "VaniOboe", VA_ARGS)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "VaniOboe", VA_ARGS)
​namespace vani {
​static inline int64_t monoNowNs() {
timespec ts{};
clock_gettime(CLOCK_MONOTONIC, &ts);
return static_cast<int64_t>(ts.tv_sec) * 1000000000LL + ts.tv_nsec;
}
​OboeMicPipe::OboeMicPipe() = default;
​OboeMicPipe::~OboeMicPipe() {
stop();
}
​void OboeMicPipe::setVadThreshold(float threshold_db, int32_t hangover_frames) {
vad_threshold_db_.store(threshold_db, std::memory_order_relaxed);
hangover_frames_.store(hangover_frames, std::memory_order_relaxed);
vad_.configure(threshold_db, hangover_frames);
}
​bool OboeMicPipe::openStream() {
oboe::AudioStreamBuilder builder;
builder.setDirection(oboe::Direction::Input)
->setPerformanceMode(oboe::PerformanceMode::LowLatency)
->setSharingMode(oboe::SharingMode::Exclusive)
->setFormat(oboe::AudioFormat::I16)
->setChannelCount(kChannelCount)
->setSampleRate(kSampleRate)
->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Fastest)
->setInputPreset(oboe::InputPreset::VoiceRecognition)
->setFramesPerDataCallback(kChunkSamples)
->setDataCallback(this)
->setErrorCallback(this);
​oboe::Result result = builder.openStream(stream_);
if (result != oboe::Result::OK) {
LOGE("Exclusive open failed (%s), falling back to Shared", oboe::convertToText(result));
builder.setSharingMode(oboe::SharingMode::Shared);
result = builder.openStream(stream_);
if (result != oboe::Result::OK) {
LOGE("Shared open failed: %s", oboe::convertToText(result));
return false;
}
}
​exclusive_.store(stream_->getSharingMode() == oboe::SharingMode::Exclusive, std::memory_order_relaxed);
audio_api_.store(static_cast<int32_t>(stream_->getAudioApi()), std::memory_order_relaxed);
frames_per_burst_.store(stream_->getFramesPerBurst(), std::memory_order_relaxed);
​LOGI("Oboe opened: api=%d exclusive=%d rate=%d burst=%d",
audio_api_.load(),
exclusive_.load() ? 1 : 0,
stream_->getSampleRate(),
frames_per_burst_.load());
return true;
}
​bool OboeMicPipe::start(float vad_threshold_db, int32_t hangover_frames) {
if (running_.load(std::memory_order_acquire)) {
setVadThreshold(vad_threshold_db, hangover_frames);
return true;
}
​ring_.reset();
vad_.reset();
setVadThreshold(vad_threshold_db, hangover_frames);
​if (!openStream()) {
return false;
}
​const oboe::Result res = stream_->requestStart();
if (res != oboe::Result::OK) {
LOGE("requestStart failed: %s", oboe::convertToText(res));
stream_->close();
stream_.reset();
return false;
}
​running_.store(true, std::memory_order_release);
return true;
}
​void OboeMicPipe::stop() {
running_.store(false, std::memory_order_release);
if (stream_) {
stream_->requestStop();
stream_->close();
stream_.reset();
}
}
​oboe::DataCallbackResult OboeMicPipe::onAudioReady(
oboe::AudioStream* stream,
void* audio_data,
int32_t num_frames) {
if (!running_.load(std::memory_order_relaxed) || !audio_data || num_frames <= 0) {
return oboe::DataCallbackResult::Continue;
}
​const int64_t t_entry = monoNowNs();
const auto* pcm = static_cast<const int16_t*>(audio_data);
​// Measure zero-copy hardware read latency from AAudio timestamp if available.
int64_t read_latency_ns = 1500000;
auto ts = stream->getTimestamp(CLOCK_MONOTONIC);
if (ts) {
const int64_t hw_ns = ts.value().timestamp;
const int64_t diff = t_entry - hw_ns;
if (diff > 100000 && diff < 25000000) {
read_latency_ns = diff;
}
}
​const VadResult vr = vad_.processFrame(pcm, static_cast<size_t>(num_frames));
ring_.write(pcm, static_cast<size_t>(num_frames));
​last_capture_ns_.store(t_entry, std::memory_order_relaxed);
last_read_latency_ns_.store(read_latency_ns, std::memory_order_relaxed);
last_vad_ns_.store(vr.vad_ns, std::memory_order_relaxed);
last_vad_state_.store(static_cast<int32_t>(vr.state), std::memory_order_relaxed);
last_rms_db_.store(vr.rms_db, std::memory_order_relaxed);
​return oboe::DataCallbackResult::Continue;
}
​int32_t OboeMicPipe::drain(int16_t* dst, int32_t max_samples, MicChunkHeader* out_header) {
if (!dst || max_samples <= 0) return 0;
const size_t read = ring_.read(dst, static_cast<size_t>(max_samples));
if (out_header) {
out_header->capture_ns = last_capture_ns_.load(std::memory_order_relaxed);
out_header->read_latency_ns = last_read_latency_ns_.load(std::memory_order_relaxed);
out_header->vad_ns = last_vad_ns_.load(std::memory_order_relaxed);
out_header->vad_state = last_vad_state_.load(std::memory_order_relaxed);
out_header->rms_db = last_rms_db_.load(std::memory_order_relaxed);
out_header->sample_count = static_cast<int32_t>(read);
}
return static_cast<int32_t>(read);
}
​void OboeMicPipe::onErrorAfterClose(oboe::AudioStream* /stream/, oboe::Result error) {
LOGE("Oboe disconnected (%s), restarting pipe", oboe::convertToText(error));
if (running_.load(std::memory_order_acquire)) {
stream_.reset();
if (openStream()) {
stream_->requestStart();
}
}
}
​}  // namespace vani
