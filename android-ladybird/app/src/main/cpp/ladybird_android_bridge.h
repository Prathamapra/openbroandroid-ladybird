#pragma once

#include <jni.h>

namespace openbro::ladybird::android {

enum ServiceKind : jint {
    kServiceWebContent = 1,
    kServiceRequestServer = 2,
    kServiceImageDecoder = 3,
};

}  // namespace openbro::ladybird::android
