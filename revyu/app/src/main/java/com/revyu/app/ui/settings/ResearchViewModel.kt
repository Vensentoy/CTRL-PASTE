package com.revyu.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.revyu.app.data.local.dao.SubjectDao
import com.revyu.app.data.local.entities.ExamOutcomeEntity
import com.revyu.app.data.local.entities.SubjectEntity
import com.revyu.app.data.research.ResearchPrefs
import com.revyu.app.data.research.ResearchRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class ResearchViewModel(
    private val prefs: ResearchPrefs,
    private val repository: ResearchRepository,
    subjectDao: SubjectDao
) : ViewModel() {

    val consented: StateFlow<Boolean> = prefs.consented

    val subjects: StateFlow<List<SubjectEntity>> = subjectDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val outcomes: StateFlow<List<ExamOutcomeEntity>> = repository.outcomes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun participantCode(): String? = prefs.participantCode()

    fun giveConsent() = prefs.giveConsent()

    fun withdraw() {
        viewModelScope.launch { repository.withdrawAndDelete() }
    }

    fun addOutcome(subjectId: String, label: String, score: Float, daysAgo: Int) {
        viewModelScope.launch { repository.addOutcome(subjectId, label, score, daysAgo) }
    }

    fun deleteOutcome(id: String) {
        viewModelScope.launch { repository.deleteOutcome(id) }
    }

    suspend fun export(cacheDir: File): List<File>? = repository.exportFiles(cacheDir)
}