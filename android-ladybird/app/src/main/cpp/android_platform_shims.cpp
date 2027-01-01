#include "android_platform_shims.h"

#include <android/log.h>
#include <cstdlib>
#include <sys/stat.h>

namespace openbro::ladybird::android {

namespace {
constexpr const char* kLogTag = "openbro-ladybird";

bool file_exists(const std::string& path) {
    struct stat st {};
    return !path.empty() && ::stat(path.c_str(), &st) == 0;
}
}  // namespace

void log_info(const char* message) {
    __android_log_write(ANDROID_LOG_INFO, kLogTag, message ? message : "");
}

void log_warn(const char* message) {
    __android_log_write(ANDROID_LOG_WARN, kLogTag, message ? message : "");
}

void log_error(const char* message) {
    __android_log_write(ANDROID_LOG_ERROR, kLogTag, message ? message : "");
}

void apply_runtime_environment(const RuntimeEnvironment& env) {
    if (!env.ca_bundle_path.empty() && file_exists(env.ca_bundle_path)) {
        ::setenv("SSL_CERT_FILE", env.ca_bundle_path.c_str(), 1);
        ::setenv("CURL_CA_BUNDLE", env.ca_bundle_path.c_str(), 1);
    }
    if (!env.ca_cert_dir.empty()) {
        ::setenv("SSL_CERT_DIR", env.ca_cert_dir.c_str(), 1);
    }
    if (!env.cache_dir.empty()) {
        ::setenv("XDG_CACHE_HOME", env.cache_dir.c_str(), 1);
        ::setenv("TMPDIR", env.cache_dir.c_str(), 1);
    }
    if (!env.resource_dir.empty()) {
        ::setenv("LADYBIRD_SOURCE_DIR", env.resource_dir.c_str(), 1);
    }
    const auto font = resolve_default_font_path(env.font_dirs);
    if (!font.empty()) {
        ::setenv("OPENBRO_DEFAULT_FONT", font.c_str(), 1);
    }
}

std::string resolve_default_font_path(const std::vector<std::string>& font_dirs) {
    static constexpr const char* kCandidates[] = {
        "Roboto-Regular.ttf",
        "NotoSans-Regular.ttf",
        "DroidSans.ttf",
    };
    for (const auto& dir : font_dirs) {
        for (const auto* name : kCandidates) {
            std::string full = dir + "/" + name;
            if (file_exists(full)) {
                return full;
            }
        }
    }
    return {};
}

}  // namespace openbro::ladybird::android
