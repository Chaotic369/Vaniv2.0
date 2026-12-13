#pragma once
​#include <cstddef>
#include <cstdint>
​namespace vani {
​enum class VadState : int32_t {
SILENCE = 0,
SPEECH_START = 1,
SPEECH = 2,
SPEECH_END = 3
};
​struct VadResult {
VadState state;
float rms_db;
float zcr;
int64_t vad_ns;
};
​class EnergyVad {
public:
EnergyVad();
​void configure(float threshold_db, int32_t hangover_frames);
void reset();
VadResult processFrame(const int16_t* pcm, size_t samples);
​private:
float threshold_db_;
float noise_floor_db_;
int32_t hangover_frames_;
int32_t silence_run_;
bool in_speech_;
};
​}  // namespace vani
