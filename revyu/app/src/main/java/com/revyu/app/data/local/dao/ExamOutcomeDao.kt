package com.revyu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.revyu.app.data.local.entities.ExamOutcomeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExamOutcomeDao {
    @Query("SELECT * FROM exam_outcomes ORDER BY examEpochDay DESC")
    fun observeAll(): Flow<List<ExamOutcomeEntity>>

    @Query("SELECT * FROM exam_outcomes")
    suspend fun getAllOnce(): List<ExamOutcomeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(outcome: ExamOutcomeEntity)

    @Query("DELETE FROM exam_outcomes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM exam_outcomes")
    suspend fun deleteAll()
}