package dev.openbro.ladybird.service

import dev.openbro.ladybird.LadybirdBridge

class WebContentService : BaseHelperService(
    expectedKind = LadybirdBridge.SERVICE_WEB_CONTENT,
    serviceLabel = "WebContent",
)
