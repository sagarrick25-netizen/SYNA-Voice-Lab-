package com.syna.voicelab.core.model

/**
 * Pinned DhVaani-0.5 MNN conversion metadata.
 *
 * Only the v1.1 conversion rebuilt from the fp32 ONNX export is supported.
 * The earlier v1.0 MNN conversion produced silence due to MNNConvert's ONNX
 * QDQ folding bug. Public community metadata marks the repository Apache-2.0,
 * but the upstream DhVaani-0.5 weights are CC-BY-NC-4.0; this app treats the
 * converted weights as CC-BY-NC-4.0, experimental and non-commercial only.
 */
object DhvaaniModelSpec {
    const val DISPLAY_NAME = "DhVaani — Hindi / Bengali (Experimental)"
    const val SOURCE_REPO = "Bbkblo/DhVaani-0.5-MNN"
    const val SOURCE_REVISION = "9ecccbbba2d6269dc083ab1975800de8b0dbe1c1"
    const val UPSTREAM_REPO = "ARTPARK-IISc/DhVaani-0.5"
    const val UPSTREAM_REVISION = "582a342b3eb310f973a8e0af06798b453234b6ab"
    const val PINNED_MODEL_VERSION = "1.1-mnn-3.6.1"
    const val MNN_VERSION = "3.6.1"
    const val MNN_ANDROID_ARCHIVE_NAME = "mnn_3.6.1_android_armv7_armv8_cpu_opencl_vulkan.zip"
    const val MNN_ANDROID_ARCHIVE_SHA256 = "46dc7e86d45b8d4e957db81d2603e0b7f6c9ce9b84092ffdcee1b843cbfc9d71"
    const val MNN_LIB_MNN_SHA256 = "c91fb9e65ef45477406583cf374978c61713318893f6af473aecdafed4c17f60"
    const val MNN_LIB_EXPRESS_SHA256 = "9ca5408083d241b4aa63f69194d845615b3fc5ed83bd47fce90c820b22093b69"
    const val REQUIRED_TOTAL_BYTES = 145_643_949L
    const val OPTIONAL_MODEL_JSON = "model.json"
    const val OPTIONAL_MODEL_JSON_SHA256 = "6aa1712ffa270a6f01885bdb51b2f466cf758e9489f62146faeb4113fc27dfaf"

    /** File path → pinned SHA-256 (v1.1). */
    val PINNED_CHECKSUMS: Map<String, String> = mapOf(
        "text_encoder_int8.mnn" to "8c0fbd7879696a9d684e3cbe692ac2b0c270f3e1602bc28408bfef68a0444087",
        "fm_decoder_int8.mnn" to "82db32d59c9bb704f3960db3601660d5526ddc3c2aec7e5c61f923c56ce6144d",
        "vocoder_backbone.mnn" to "3334fd7a07b61b794fa540d1b1e8b738ac79b062128768c6229eaf9dffabfd8c",
        "mel_fb.bin" to "11ac0227ea00a0b7e8722cd73711b5beac95971362e26404e8d9b3ea62235ddd",
        "vocos_head.bin" to "dee985ae540e38f47f4cf6d5b4d6dc0916244e3b47ea72aabb6aa9cef31533d5",
        "tokens.txt" to "5ab10f795d0231bcc800defc1213cec4d0bf59b840711daa67e51ab318b38cf8",
    )

    /** Approximate display sizes only; integrity is verified by SHA-256. */
    val APPROX_DISPLAY_SIZES_MB: Map<String, String> = mapOf(
        "text_encoder_int8.mnn" to "~5.8 MB",
        "fm_decoder_int8.mnn" to "~119 MB",
        "vocoder_backbone.mnn" to "~13 MB",
        "mel_fb.bin" to "~205 KB",
        "vocos_head.bin" to "~2.1 MB",
        "tokens.txt" to "~8 KB",
    )

    fun pinnedChecksumsMatch(checksums: Map<String, String>): Boolean =
        PINNED_CHECKSUMS.entries.all { (path, sha) ->
            checksums[path]?.equals(sha, ignoreCase = true) == true
        }

    fun expectedTotalBytes(withModelJson: Boolean): Long =
        REQUIRED_TOTAL_BYTES + if (withModelJson) 697L else 0L
}
