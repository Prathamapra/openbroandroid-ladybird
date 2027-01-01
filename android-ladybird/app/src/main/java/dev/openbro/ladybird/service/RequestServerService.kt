package dev.openbro.ladybird.service

import dev.openbro.ladybird.LadybirdBridge

class RequestServerService : BaseHelperService(
    expectedKind = LadybirdBridge.SERVICE_REQUEST_SERVER,
    serviceLabel = "RequestServer",
)
