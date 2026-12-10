#include <jni.h>

// Returns the ABI this library was compiled for. The build filters ABI to
// arm64-v8a, so anything else means the APK was rebuilt for another target.
JNIEXPORT jstring JNICALL
Java_ai_anylegal_prose_BuildInfo_nativeAbi(JNIEnv *env, jobject thiz) {
    (void) thiz;
#if defined(__aarch64__)
    return (*env)->NewStringUTF(env, "arm64-v8a");
#elif defined(__arm__)
    return (*env)->NewStringUTF(env, "armeabi-v7a");
#elif defined(__x86_64__)
    return (*env)->NewStringUTF(env, "x86_64");
#else
    return (*env)->NewStringUTF(env, "unknown");
#endif
}
