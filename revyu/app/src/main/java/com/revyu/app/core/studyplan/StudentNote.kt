package com.revyu.app.core.studyplan

object StudentNote {
    const val MAX_CHARS = 300

    /** Collapses whitespace and control characters, caps the length, returns null if empty. */
    fun sanitize(raw: String?): String? {
        val cleaned = raw.orEmpty()
            .replace(Regex("[\\p{Cntrl}]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_CHARS)
        return cleaned.ifEmpty { null }
    }
}