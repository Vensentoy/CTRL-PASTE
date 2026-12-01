package com.revyu.app.ui.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.revyu.app.core.studyplan.StudentNote
import com.revyu.app.core.studyplan.StudyGoal
import com.revyu.app.core.studyplan.StudyPlanChooser
import com.revyu.app.core.studyplan.StudyPlanExplainer
import com.revyu.app.data.local.entities.DifficultyMix
import com.revyu.app.data.local.entities.QuestionType
import com.revyu.app.ui.components.ChipGroup
import com.revyu.app.ui.components.PrimaryButton
import com.revyu.app.ui.components.SecondaryButton
import com.revyu.app.core.studyplan.PlanMode
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizePracticeScreen(
    viewModel: CreateStudySetViewModel,
    onGenerate: () -> Unit,
    onBack: () -> Unit
) {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp)
            .padding(top = 24.dp, bottom = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            WizardStepHeader(step = 3, total = 5, title = "Customize practice questions")
            Spacer(Modifier.height(20.dp))

            val usesNewPlan = viewModel.planMode == PlanMode.THEORY_BASED
            if (usesNewPlan) SettingLabel("Study goal")
            val suggested = StudyPlanChooser.defaultGoal(viewModel.daysUntilExam)
            if (usesNewPlan) ChipGroup {
                FilterChip(
                    selected = viewModel.goalOverride == null,
                    onClick = { viewModel.applyGoalOverride(null) },
                    label = {
                        Text(
                            "Auto (${StudyPlanExplainer.goalName(suggested)})",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
                StudyGoal.entries.forEach { goal ->
                    FilterChip(
                        selected = viewModel.goalOverride == goal,
                        onClick = { viewModel.applyGoalOverride(goal) },
                        label = {
                            Text(
                                StudyPlanExplainer.goalName(goal).replaceFirstChar { c -> c.uppercase() },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Why this plan?", style = MaterialTheme.typography.titleSmall)
            Text(
                StudyPlanExplainer.explain(viewModel.planPreview),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))

            SettingLabel("Anything to focus on? (optional)")
            OutlinedTextField(
                value = viewModel.studentNote,
                onValueChange = { viewModel.applyStudentNote(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. focus on chapter 3, I struggle with enzymes") },
                supportingText = { Text("${viewModel.studentNote.length}/${StudentNote.MAX_CHARS}") },
                minLines = 2,
                maxLines = 4
            )
            Spacer(Modifier.height(20.dp))

            SettingLabel("Language")
            Text(
                "English (Taglish support is coming later)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))
            SettingLabel("Flashcards — ${viewModel.flashcardCount}")
            Slider(
                value = viewModel.flashcardCount.toFloat(),
                onValueChange = { viewModel.applyFlashcardCount(((it + 2.5f) / 5).toInt() * 5) },
                valueRange = 10f..60f,
                steps = 9
            )

            Spacer(Modifier.height(20.dp))
            SettingLabel("Question bank size — ${viewModel.maxQuestions}")
            Slider(
                value = viewModel.maxQuestions.toFloat(),
                onValueChange = { viewModel.applyMaxQuestions(((it + 2.5f) / 5).toInt() * 5) },
                valueRange = 10f..60f,
                steps = 9
            )

            Spacer(Modifier.height(20.dp))
            SettingLabel("Difficulty")
            ChipGroup {
                DifficultyMix.entries.forEach { mix ->
                    FilterChip(
                        selected = viewModel.difficultyMix == mix,
                        onClick = { viewModel.applyDifficultyMix(mix) },
                        label = {
                            Text(
                                mix.name.lowercase().replaceFirstChar { c -> c.uppercase() },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            SettingLabel("Question types")
            ChipGroup {
                QuestionType.entries.forEach { type ->
                    FilterChip(
                        selected = type in viewModel.selectedQuestionTypes,
                        onClick = { viewModel.toggleQuestionType(type) },
                        label = {
                            Text(
                                type.name.replace("_", " ").lowercase().replaceFirstChar { c -> c.uppercase() },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(text = "Back", onClick = onBack, modifier = Modifier.weight(1f))
            PrimaryButton(
                text = "Next",
                onClick = onGenerate,
                modifier = Modifier.weight(1f),
                enabled = viewModel.selectedQuestionTypes.isNotEmpty()
            )
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(4.dp))
}