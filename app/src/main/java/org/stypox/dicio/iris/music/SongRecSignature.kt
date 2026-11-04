package org.stypox.dicio.iris.music

/** GPL Audile/SongRec fingerprint core; only loaded on an explicit recognition request. */
internal object SongRecSignature {
    init { System.loadLibrary("songrecfp") }
    @JvmStatic external fun fromPcm16Mono16kHz(samples: ShortArray): String
}
