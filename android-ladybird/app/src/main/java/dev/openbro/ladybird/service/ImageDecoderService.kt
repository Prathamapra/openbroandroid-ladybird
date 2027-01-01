package dev.openbro.ladybird.service

import dev.openbro.ladybird.LadybirdBridge

class ImageDecoderService : BaseHelperService(
    expectedKind = LadybirdBridge.SERVICE_IMAGE_DECODER,
    serviceLabel = "ImageDecoder",
)
