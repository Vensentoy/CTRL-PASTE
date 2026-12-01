package com.revyu.app.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/** A real course exam result the student entered. This is the study's outcome measure. */
@Entity(tableName = "exam_outcomes")
data class ExamOutcomeEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val subjectId: String,
    val examLabel: String,
    val scorePercent: Float,
    val examEpochDay: Long,
    val enteredAt: Long = System.currentTimeMillis()
)