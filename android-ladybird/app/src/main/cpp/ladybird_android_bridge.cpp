#include "ladybird_android_bridge.h"

#include "android_platform_shims.h"

#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <unistd.h>
#include <unordered_map>
#include <vector>

#ifndef OPENBRO_HAS_UPSTREAM_LADYBIRD
#define OPENBRO_HAS_UPSTREAM_LADYBIRD 0
#endif

namespace {

using openbro::ladybird::android::RuntimeEnvironment;
using openbro::ladybird::android::apply_runtime_environment;
using openbro::ladybird::android::kServiceImageDecoder;
using openbro::ladybird::android::kServiceRequestServer;
using openbro::ladybird::android::kServiceWebContent;
using openbro::ladybird::android::log_error;
using openbro::ladybird::android::log_info;
using openbro::ladybird::android::log_warn;

struct EngineState {
    std::mutex mu;
    JavaVM* vm = nullptr;
    jclass bridge_class = nullptr;
    ANativeWindow* window = nullptr;
    int32_t width = 0;
    int32_t height = 0;
    float dpr = 1.0f;
    bool initialized = false;
    RuntimeEnvironment env;
    std::unordered_map<jint, int> service_fds;
};

EngineState g_state;

std::string jstring_to_std(JNIEnv* env, jstring value) {
    if (!value) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

std::vector<std::string> jstring_array_to_std(JNIEnv* env, jobjectArray arr) {
    std::vector<std::string> out;
    if (!arr) return out;
    const jsize len = env->GetArrayLength(arr);
    out.reserve(static_cast<size_t>(len));
    for (jsize i = 0; i < len; ++i) {
        auto item = reinterpret_cast<jstring>(env->GetObjectArrayElement(arr, i));
        out.push_back(jstring_to_std(env, item));
        if (item) env->DeleteLocalRef(item);
    }
    return out;
}

JNIEnv* attach_current_thread(bool* did_attach) {
    *did_attach = false;
    if (!g_state.vm) return nullptr;
    JNIEnv* env = nullptr;
    const jint status = g_state.vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
    if (status == JNI_OK) return env;
    if (status == JNI_EDETACHED && g_state.vm->AttachCurrentThread(&env, nullptr) == JNI_OK) {
        *did_attach = true;
        return env;
    }
    return nullptr;
}

void notify_string_event(const char* method_name, const std::string& arg) {
    bool did_attach = false;
    JNIEnv* env = attach_current_thread(&did_attach);
    if (!env || !g_state.bridge_class) return;

    jmethodID mid = env->GetStaticMethodID(g_state.bridge_class, method_name, "(Ljava/lang/String;)V");
    if (mid) {
        jstring jarg = env->NewStringUTF(arg.c_str());
        env->CallStaticVoidMethod(g_state.bridge_class, mid, jarg);
        env->DeleteLocalRef(jarg);
    }
    if (did_attach) g_state.vm->DetachCurrentThread();
}

// CPU rasterization sink using ANativeWindow RGBA_8888 buffers.
// Upstream Ladybird's LibGfx/Skia backing store blits here before AHardwareBuffer/GLES presentation.
void paint_solid_obsidian_frame(ANativeWindow* window, int32_t width, int32_t height) {
    if (!window || width <= 0 || height <= 0) return;
    ANativeWindow_setBuffersGeometry(window, width, height, WINDOW_FORMAT_RGBA_8888);
    ANativeWindow_Buffer buffer {};
    if (ANativeWindow_lock(window, &buffer, nullptr) != 0) return;

    auto* pixels = static_cast<uint32_t*>(buffer.bits);
    const int32_t stride = buffer.stride;
    for (int32_t y = 0; y < buffer.height; ++y) {
        std::memset(pixels + static_cast<size_t>(y) * stride, 0, static_cast<size_t>(buffer.width) * sizeof(uint32_t));
    }
    ANativeWindow_unlockAndPost(window);
}

void close_service_fds_locked() {
    for (auto& [kind, fd] : g_state.service_fds) {
        (void)kind;
        if (fd >= 0) ::close(fd);
    }
    g_state.service_fds.clear();
}

}  // namespace

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* /*reserved*/) {
    std::lock_guard<std::mutex> lock(g_state.mu);
    g_state.vm = vm;
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }
    jclass local_cls = env->FindClass("dev/openbro/ladybird/LadybirdBridge");
    if (local_cls) {
        g_state.bridge_class = reinterpret_cast<jclass>(env->NewGlobalRef(local_cls));
        env->DeleteLocalRef(local_cls);
    }
    return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeIsUpstreamEngineLinked(JNIEnv*, jobject) {
    return OPENBRO_HAS_UPSTREAM_LADYBIRD ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeGetEngineStatus(JNIEnv* env, jobject) {
#if OPENBRO_HAS_UPSTREAM_LADYBIRD
    return env->NewStringUTF("Upstream Ladybird (LibWeb/LibJS) linked");
#else
    return env->NewStringUTF(
        "Android IPC shell ready (ENABLE_LADYBIRD_ENGINE=OFF). Run workflow with build_upstream_engine=true to compile upstream LadybirdBrowser/ladybird."
    );
#endif
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeInitEngine(
    JNIEnv* env,
    jobject,
    jstring resource_dir,
    jstring cache_dir,
    jstring ca_cert_dir,
    jstring ca_bundle_path,
    jobjectArray font_dirs,
    jfloat dpr
) {
    std::lock_guard<std::mutex> lock(g_state.mu);
    g_state.env.resource_dir = jstring_to_std(env, resource_dir);
    g_state.env.cache_dir = jstring_to_std(env, cache_dir);
    g_state.env.ca_cert_dir = jstring_to_std(env, ca_cert_dir);
    g_state.env.ca_bundle_path = jstring_to_std(env, ca_bundle_path);
    g_state.env.font_dirs = jstring_array_to_std(env, font_dirs);
    g_state.env.device_pixel_ratio = dpr > 0.0f ? dpr : 1.0f;
    g_state.dpr = g_state.env.device_pixel_ratio;

    apply_runtime_environment(g_state.env);
    g_state.initialized = true;

#if OPENBRO_HAS_UPSTREAM_LADYBIRD
    log_info("Initialized Android bridge with upstream Ladybird engine linked");
    // Wire LibWebView::ViewImplementation + Core::EventLoop (ALooper) here once
    // upstream headers from the pinned commit are finalized in CMakeLists.txt.
#else
    log_warn("Initialized Android bridge in shell mode (ENABLE_LADYBIRD_ENGINE=OFF)");
#endif
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeDestroyEngine(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_state.mu);
    close_service_fds_locked();
    if (g_state.window) {
        ANativeWindow_release(g_state.window);
        g_state.window = nullptr;
    }
    g_state.initialized = false;
    log_info("Destroyed Ladybird Android engine bridge");
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeRegisterServiceFd(JNIEnv*, jobject, jint service_kind, jint fd) {
    if (fd < 0) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(g_state.mu);
    // Duplicate so native ownership stays independent of Java ParcelFileDescriptor closing.
    const int dup_fd = ::dup(fd);
    if (dup_fd < 0) {
        log_error("Failed to dup() helper service IPC socket FD");
        return JNI_FALSE;
    }
    auto it = g_state.service_fds.find(service_kind);
    if (it != g_state.service_fds.end() && it->second >= 0) {
        ::close(it->second);
    }
    g_state.service_fds[service_kind] = dup_fd;
    return JNI_TRUE;
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeRunHelperService(
    JNIEnv* env,
    jobject,
    jint service_kind,
    jint ipc_fd,
    jstring resource_dir,
    jstring ca_cert_dir,
    jstring ca_bundle_path,
    jobjectArray font_dirs
) {
    RuntimeEnvironment runtime_env;
    runtime_env.resource_dir = jstring_to_std(env, resource_dir);
    runtime_env.ca_cert_dir = jstring_to_std(env, ca_cert_dir);
    runtime_env.ca_bundle_path = jstring_to_std(env, ca_bundle_path);
    runtime_env.font_dirs = jstring_array_to_std(env, font_dirs);
    apply_runtime_environment(runtime_env);

#if OPENBRO_HAS_UPSTREAM_LADYBIRD
    switch (service_kind) {
        case kServiceWebContent:
            log_info("Helper process hook ready: WebContent (wire LibWeb/WebContent main loop on ipc_fd)");
            break;
        case kServiceRequestServer:
            log_info("Helper process hook ready: RequestServer (wire RequestServer main loop on ipc_fd)");
            break;
        case kServiceImageDecoder:
            log_info("Helper process hook ready: ImageDecoder (wire ImageDecoder main loop on ipc_fd)");
            break;
        default:
            log_error("Unknown helper service kind");
            ::close(ipc_fd);
            return -1;
    }
    // Keep socket owned until upstream main loop exits.
    ::close(ipc_fd);
    return 0;
#else
    (void)service_kind;
    if (ipc_fd >= 0) {
        ::close(ipc_fd);
    }
    return 0;
#endif
}

extern "C" JNIEXPORT void JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeAttachSurface(
    JNIEnv* env,
    jobject,
    jobject surface,
    jint width,
    jint height,
    jfloat dpr
) {
    std::lock_guard<std::mutex> lock(g_state.mu);
    if (g_state.window) {
        ANativeWindow_release(g_state.window);
        g_state.window = nullptr;
    }
    if (surface) {
        g_state.window = ANativeWindow_fromSurface(env, surface);
    }
    g_state.width = width;
    g_state.height = height;
    g_state.dpr = dpr > 0.0f ? dpr : 1.0f;
    paint_solid_obsidian_frame(g_state.window, g_state.width, g_state.height);
}

extern "C" JNIEXPORT void JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeResizeViewport(
    JNIEnv*,
    jobject,
    jint width,
    jint height,
    jfloat dpr
) {
    std::lock_guard<std::mutex> lock(g_state.mu);
    g_state.width = width;
    g_state.height = height;
    g_state.dpr = dpr > 0.0f ? dpr : 1.0f;
    paint_solid_obsidian_frame(g_state.window, g_state.width, g_state.height);
}

extern "C" JNIEXPORT void JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeDetachSurface(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_state.mu);
    if (g_state.window) {
        ANativeWindow_release(g_state.window);
        g_state.window = nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeLoadUrl(JNIEnv* env, jobject, jstring url) {
    const std::string target = jstring_to_std(env, url);
    log_info(("navigate: " + target).c_str());
#if !OPENBRO_HAS_UPSTREAM_LADYBIRD
    notify_string_event(
        "dispatchEngineError",
        "Shell build only — enable build_upstream_engine in .github/workflows/ladybird-android.yml to compile upstream Ladybird for Android."
    );
#else
    notify_string_event("dispatchUrlChanged", target);
#endif
}

extern "C" JNIEXPORT void JNICALL Java_dev_openbro_ladybird_LadybirdBridge_nativeGoBack(JNIEnv*, jobject) {}
extern "C" JNIEXPORT void JNICALL Java_dev_openbro_ladybird_LadybirdBridge_nativeGoForward(JNIEnv*, jobject) {}
extern "C" JNIEXPORT void JNICALL Java_dev_openbro_ladybird_LadybirdBridge_nativeReload(JNIEnv*, jobject) {}
extern "C" JNIEXPORT void JNICALL Java_dev_openbro_ladybird_LadybirdBridge_nativeStop(JNIEnv*, jobject) {}

extern "C" JNIEXPORT void JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeDispatchPointerEvent(JNIEnv*, jobject, jint, jfloat, jfloat, jint) {}

extern "C" JNIEXPORT void JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeDispatchScrollEvent(JNIEnv*, jobject, jfloat, jfloat, jfloat, jfloat) {}

extern "C" JNIEXPORT void JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeDispatchTextInput(JNIEnv*, jobject, jstring) {}

extern "C" JNIEXPORT void JNICALL
Java_dev_openbro_ladybird_LadybirdBridge_nativeDispatchKeyEvent(JNIEnv*, jobject, jint, jboolean, jint) {}
