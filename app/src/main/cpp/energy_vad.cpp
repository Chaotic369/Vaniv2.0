#include "energy_vad.h"
​#include <cmath>
#include <ctime>
​namespace vani {
​static inline int64_t monotonicNowNs() {
timespec ts{};
clock_gettime(CLOCK_MONOTONIC, &ts);
return static_cast<int64_t>(ts.tv_sec) * 1000000000LL + ts.tv_nsec;
}
​EnergyVad::EnergyVad()
: threshold_db_(-36.0f),
noise_floor_db_(-54.0f),
hangover_frames_(14),
silence_run_(0),
in_speech_(false) {}
​void EnergyVad::configure(float threshold_db, int32_t hangover_frames) {
threshold_db_ = threshold_db;
hangover_frames_ = hangover_frames > 2 ? hangover_frames : 2;
}
​void EnergyVad::reset() {
noise_floor_db_ = -54.0f;
silence_run_ = 0;
in_speech_ = false;
}
​VadResult EnergyVad::processFrame(const int16_t* pcm, size_t samples) {
const int64_t t0 = monotonicNowNs();
if (!pcm || samples == 0) {
return {VadState::SILENCE, -90.0f, 0.0f, monotonicNowNs() - t0};
}
​double sum_sq = 0.0;
int32_t zero_crossings = 0;
int16_t prev = pcm[0];
​for (size_t i = 0; i < samples; ++i) {
const float norm = static_cast<float>(pcm[i]) * (1.0f / 32768.0f);
sum_sq += static_cast<double>(norm * norm);
if ((pcm[i] >= 0 && prev < 0) || (pcm[i] < 0 && prev >= 0)) {
++zero_crossings;
}
prev = pcm[i];
}
​const float rms = static_cast<float>(std::sqrt(sum_sq / static_cast<double>(samples)));
const float rms_db = rms > 1e-6f ? 20.0f * std::log10(rms) : -96.0f;
const float zcr = static_cast<float>(zero_crossings) / static_cast<float>(samples);
​// Adaptive noise floor tracking during silence.
if (!in_speech_) {
noise_floor_db_ = 0.96f * noise_floor_db_ + 0.04f * rms_db;
if (noise_floor_db_ > -26.0f) noise_floor_db_ = -26.0f;
if (noise_floor_db_ < -68.0f) noise_floor_db_ = -68.0f;
}
​const float dynamic_thresh = (noise_floor_db_ + 9.0f) > threshold_db_
? (noise_floor_db_ + 9.0f)
: threshold_db_;
const bool voiced = (rms_db >= dynamic_thresh) && (zcr < 0.45f);
​VadState out_state = VadState::SILENCE;
if (voiced) {
silence_run_ = 0;
if (!in_speech_) {
in_speech_ = true;
out_state = VadState::SPEECH_START;
} else {
out_state = VadState::SPEECH;
}
} else if (in_speech_) {
++silence_run_;
if (silence_run_ >= hangover_frames_) {
in_speech_ = false;
silence_run_ = 0;
out_state = VadState::SPEECH_END;
} else {
out_state = VadState::SPEECH;
}
}
​return {out_state, rms_db, zcr, monotonicNowNs() - t0};
}
​}  // namespace vani
