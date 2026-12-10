// libxycrypt：给 Kotlin 的 Crypt.s() 解服务器地址等敏感字符串。
// 只导出这一个符号，其余全 hidden（见 CMakeLists）。
#include <jni.h>

#include "crypt_core.h"

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_kernelsustyleuikit_app211_Crypt_dec(JNIEnv* env, jobject /*thiz*/, jstring cipher) {
    char plain[xycrypt::kMaxPlain];
    const char* in = cipher == nullptr ? nullptr : env->GetStringUTFChars(cipher, nullptr);
    xycrypt::dec(in, plain);
    if (in != nullptr) env->ReleaseStringUTFChars(cipher, in);
    return env->NewStringUTF(plain);
}
