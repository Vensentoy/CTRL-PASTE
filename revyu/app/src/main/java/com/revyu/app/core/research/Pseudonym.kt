package com.revyu.app.core.research

import java.security.MessageDigest

object Pseudonym {
    /** Stable, non-reversible label for [raw] that only the holder of [participantId] can recompute. */
    fun of(participantId: String, raw: String, length: Int = 10): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$participantId:$raw".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(length)
    }

    /** Short participant code shown to the student and used in exports, e.g. "R-7F3A9C2B". */
    fun participantCode(participantId: String): String =
        "R-" + of("participant", participantId, 8).uppercase()
}