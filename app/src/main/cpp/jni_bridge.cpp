#include <jni.h>
#include <cstdint>
#include <memory>
#include "oboe_mic_pipe.h"
​namespace {
std::unique_ptrvani::OboeMicPipe g_pipe;
​vani::OboeMicPipe* ensurePipe() {
if (!g_pipe) {
g_pipe = std::make_uniquevani::OboeMicPipe();
}
return g_pipe.get();
}
}  // namespace
​extern "C" {
​JNIEXPORT jboolean JNICALL
Java_com_vani_app_audio_OboeMicController_nativeStart(
JNIEnv* /env/,
jobject /thiz/,
jfloat vadThresholdDb,
jint hangoverFrames) {
return ensurePipe()->start(vadThresholdDb, hangoverFrames) ? JNI_TRUE : JNI_FALSE;
}
​JNIEXPORT void JNICALL
Java_com_vani_app_audio_OboeMicController_nativeStop(
JNIEnv* /env/,
jobject /thiz/) {
if (g_pipe) {
g_pipe->stop();
}
}
​JNIEXPORT void JNICALL
Java_com_vani_app_audio_OboeMicController_nativeSetVad(
JNIEnv* /env/,
jobject /thiz/,
jfloat vadThresholdDb,
jint hangoverFrames) {
ensurePipe()->setVadThreshold(vadThresholdDb, hangoverFrames);
}
​JNIEXPORT jint JNICALL
Java_com_vani_app_audio_OboeMicController_nativeDrainDirect(
JNIEnv* env,
jobject /thiz/,
jobject directPcmBuffer,
jint maxSamples,
jlongArray outMetaLongs,
jfloatArray outMetaFloats) {
if (!g_pipe || !directPcmBuffer || maxSamples <= 0) return 0;
auto* dst = static_cast<int16_t*>(env->GetDirectBufferAddress(directPcmBuffer));
if (!dst) return 0;
​vani::MicChunkHeader hdr{};
const int32_t n = g_pipe->drain(dst, maxSamples, &hdr);
​if (outMetaLongs && env->GetArrayLength(outMetaLongs) >= 4) {
jlong vals[4] = {
hdr.capture_ns,
hdr.read_latency_ns,
hdr.vad_ns,
static_cast<jlong>(hdr.vad_state)
};
env->SetLongArrayRegion(outMetaLongs, 0, 4, vals);
}
if (outMetaFloats && env->GetArrayLength(outMetaFloats) >= 1) {
jfloat fvals[1] = {hdr.rms_db};
env->SetFloatArrayRegion(outMetaFloats, 0, 1, fvals);
}
return n;
}
​JNIEXPORT jint JNICALL
Java_com_vani_app_audio_OboeMicController_nativeAudioApi(
JNIEnv* /env/,
jobject /thiz/) {
return g_pipe ? g_pipe->audioApi() : 0;
}
​JNIEXPORT jboolean JNICALL
Java_com_vani_app_audio_OboeMicController_nativeIsExclusive(
JNIEnv* /env/,
jobject /thiz/) {
return (g_pipe && g_pipe->isExclusive()) ? JNI_TRUE : JNI_FALSE;
}
​JNIEXPORT jint JNICALL
Java_com_vani_app_audio_OboeMicController_nativeFramesPerBurst(
JNIEnv* /env/,
jobject /thiz/) {
return g_pipe ? g_pipe->framesPerBurst() : 160;
}
​}  // extern "C"
