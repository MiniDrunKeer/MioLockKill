#include <jni.h>
#include <dirent.h>
#include <unistd.h>
#include <mntent.h>
#include <sys/types.h>
#include <sys/stat.h>
#include <cassert>
#include <cstring>
#include "selinux.h"

#define LOG_TAG "StellarServer"

#include "logging.h"

// 如果不需要原来的 JNI 方法，可以删掉 setcontext 和 gMethods
// 这里为了兼容性保留，只是不去注册它了
static jint setcontext(JNIEnv *env, jobject thiz, jstring jName) {
    const char *name = env->GetStringUTFChars(jName, nullptr);
    if (!se::setcon) return -1;
    int res = se::setcon(name);
    if (res == -1) PLOGE("设置 SELinux 上下文 %s", name);
    env->ReleaseStringUTFChars(jName, name);
    return res;
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    JNIEnv *env = nullptr;
    jint result;

    if (vm->GetEnv((void **) &env, JNI_VERSION_1_6) != JNI_OK)
        return -1;

    assert(env != nullptr);

    // ★ 直接返回成功，不注册任何方法，消除 UnsatisfiedLinkError 报错
    // libhelper.so 现在的作用纯粹是注入 StellarGuard 的 execve 拦截
    
    se::init(); // 顺便初始化一下 SELinux 的 dlsym

    LOGI("libhelper.so 加载成功，StellarGuard 已就绪");

    result = JNI_VERSION_1_6;
    return result;
}