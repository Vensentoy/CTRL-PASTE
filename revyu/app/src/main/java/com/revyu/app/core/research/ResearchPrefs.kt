package com.revyu.app.data.research

import android.content.Context
import com.revyu.app.core.research.Pseudonym
import com.revyu.app.core.research.StudyArmAssigner
import com.revyu.app.core.studyplan.PlanMode
import com.revyu.app.core.studyplan.StudyPlanPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/** Consent, the random participant id and per-subject arm assignments. Kept on the phone only. */
class ResearchPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _consented = MutableStateFlow(prefs.getBoolean(KEY_CONSENTED, false))
    val consented: StateFlow<Boolean> = _consented.asStateFlow()

    val participantId: String?
        get() = prefs.getString(KEY_PARTICIPANT, null)

    val consentedAt: Long
        get() = prefs.getLong(KEY_CONSENTED_AT, 0L)

    fun participantCode(): String? = participantId?.let { Pseudonym.participantCode(it) }

    fun giveConsent() {
        val id = participantId ?: UUID.randomUUID().toString()
        prefs.edit()
            .putBoolean(KEY_CONSENTED, true)
            .putString(KEY_PARTICIPANT, id)
            .putLong(KEY_CONSENTED_AT, System.currentTimeMillis())
            .apply()
        _consented.value = true
    }

    /** Forgets consent, the participant id and every subject assignment. */
    fun withdraw() {
        prefs.edit().clear().apply()
        _consented.value = false
    }

    /** The arm for this subject. Not in the study -> everyone gets the new prompts. */
    fun modeFor(subjectId: String): PlanMode {
        val id = participantId
        if (!_consented.value || id == null) return StudyPlanPolicy.ACTIVE_MODE
        val existing = readArms()
        val arm = StudyArmAssigner.armFor(id, subjectId, existing)
        if (subjectId !in existing) writeArms(existing + (subjectId to arm))
        return arm
    }

    fun armOf(subjectId: String): PlanMode? = readArms()[subjectId]

    private fun readArms(): Map<String, PlanMode> =
        (prefs.getStringSet(KEY_ARMS, emptySet()) ?: emptySet()).mapNotNull { entry ->
            val parts = entry.split("=")
            if (parts.size != 2) null else runCatching { parts[0] to PlanMode.valueOf(parts[1]) }.getOrNull()
        }.toMap()

    private fun writeArms(arms: Map<String, PlanMode>) {
        prefs.edit().putStringSet(KEY_ARMS, arms.map { "${it.key}=${it.value.name}" }.toSet()).apply()
    }

    private companion object {
        const val FILE = "revyu_research"
        const val KEY_CONSENTED = "consented"
        const val KEY_PARTICIPANT = "participant_id"
        const val KEY_CONSENTED_AT = "consented_at"
        const val KEY_ARMS = "arms"
    }
}