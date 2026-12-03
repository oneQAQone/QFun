#include <jni.h>
#include <android/log.h>

#include "recall_hook.h"

extern "C" JNIEXPORT jboolean JNICALL
Java_me_yxp_qfun_hook_msg_AntiRevoke_nativeInstallRecallHook(JNIEnv*, jobject, jlong version_code) {
    const bool ok = qfun::InstallRecallHook(static_cast<unsigned long long>(version_code));
    __android_log_print(ANDROID_LOG_INFO, "QFunRecall",
                        "nativeInstallRecallHook version=%lld result=%d",
                        static_cast<long long>(version_code), ok ? 1 : 0);
    return ok ? JNI_TRUE : JNI_FALSE;
}
