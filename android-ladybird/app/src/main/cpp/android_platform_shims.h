#pragma once

#include <string>
#include <vector>

namespace openbro::ladybird::android {

struct RuntimeEnvironment {
    std::string resource_dir;
    std::string cache_dir;
    std::string ca_cert_dir;
    std::string ca_bundle_path;
    std::vector<std::string> font_dirs;
    float device_pixel_ratio = 1.0f;
};

// Apply Android-equivalent environment variables used by LibTLS, curl, LibCore, and font lookup.
void apply_runtime_environment(const RuntimeEnvironment& env);

// Log helper forwarding to Android logcat under tag "openbro-ladybird".
void log_info(const char* message);
void log_warn(const char* message);
void log_error(const char* message);

// Locate the best fallback system font inside the configured Android font directories.
std::string resolve_default_font_path(const std::vector<std::string>& font_dirs);

}  // namespace openbro::ladybird::android
