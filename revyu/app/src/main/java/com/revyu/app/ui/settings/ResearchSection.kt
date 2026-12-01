package com.revyu.app.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.revyu.app.data.local.entities.SubjectEntity
import com.revyu.app.di.LocalAppContainer
import com.revyu.app.di.viewModelFactory
import com.revyu.app.ui.components.MarginRuleCard
import com.revyu.app.ui.components.PrimaryButton
import com.revyu.app.ui.components.SecondaryButton
import kotlinx.coroutines.launch
import java.io.File

private val EXAM_LABELS = listOf("Quiz", "Midterm", "Final", "Other")

private val CONSENT_POINTS = listOf(
    "Revyu is part of a student capstone project that tests whether its study strategies help students learn. Taking part is voluntary.",
    "If you join, the app randomly uses either the new study-plan prompts or its standard prompts for each of your subjects. That means some of your subjects get the standard version.",
    "We record only: which plan each Study Set used, your practice-question results (counts and scores), the dates of your practice attempts, and the real exam scores you choose to enter.",
    "We do NOT record your name, student number, files, subject names, or anything you type. Exported data uses random codes.",
    "Your data stays on this phone until you tap Export and choose where to send it.",
    "You can withdraw at any time in Settings. That deletes the exam scores you entered and stops the study. Files you already sent to the researchers cannot be removed automatically, so contact them to ask for removal.",
    "Contact: [ADD YOUR GROUP'S NAME AND EMAIL HERE]"
)

@Composable
fun ResearchSection() {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel: ResearchViewModel = viewModel(
        factory = viewModelFactory {
            ResearchViewModel(container.researchPrefs, container.researchRepository, container.database.subjectDao())
        }
    )
    val consented by viewModel.consented.collectAsState()
    val subjects by viewModel.subjects.collectAsState()
    val outcomes by viewModel.outcomes.collectAsState()
    val code = remember(consented) { viewModel.participantCode() }
    val subjectNames = remember(subjects) { subjects.associate { it.id to it.name } }

    var showConsent by remember { mutableStateOf(false) }
    var showAddResult by remember { mutableStateOf(false) }
    var showWithdraw by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }

    Text(
        "Research study",
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )
    MarginRuleCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!consented) {
                Text(
                    "Revyu is part of a student research project on study strategies. Taking part is optional.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PrimaryButton(
                    text = "Learn more and join",
                    onClick = { showConsent = true },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text("You're taking part in the study.", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Your study code: ${code.orEmpty()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Add your real exam scores so the study can measure results. Scores stay on your phone until you export.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PrimaryButton(
                    text = "Add an exam result",
                    onClick = { showAddResult = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = subjects.isNotEmpty()
                )
                outcomes.take(5).forEach { o ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${subjectNames[o.subjectId] ?: "Subject"} • ${o.examLabel} • ${"%.1f".format(o.scorePercent)}%",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.deleteOutcome(o.id) }) { Text("Delete") }
                    }
                }
                SecondaryButton(
                    text = "Export my data (CSV)",
                    onClick = {
                        scope.launch {
                            val files = viewModel.export(context.cacheDir)
                            if (files == null) {
                                exportMessage = "Nothing to export."
                            } else {
                                exportMessage = null
                                shareCsvFiles(context, files)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                exportMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = { showWithdraw = true }) { Text("Withdraw and delete study data") }
            }
        }
    }

    if (showConsent) {
        ConsentDialog(
            onAgree = {
                viewModel.giveConsent()
                showConsent = false
            },
            onDismiss = { showConsent = false }
        )
    }

    if (showAddResult) {
        AddResultDialog(
            subjects = subjects,
            onSave = { subjectId, label, score, daysAgo ->
                viewModel.addOutcome(subjectId, label, score, daysAgo)
                showAddResult = false
            },
            onDismiss = { showAddResult = false }
        )
    }

    if (showWithdraw) {
        AlertDialog(
            onDismissRequest = { showWithdraw = false },
            title = { Text("Withdraw from the study?") },
            text = {
                Text(
                    "This deletes the exam results you entered and stops the study. " +
                            "Files you already exported and sent can't be removed from here."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.withdraw()
                    showWithdraw = false
                }) { Text("Withdraw") }
            },
            dismissButton = { TextButton(onClick = { showWithdraw = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ConsentDialog(onAgree: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join the Revyu study?") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())
            ) {
                CONSENT_POINTS.forEach { point -> Text(point, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = { TextButton(onClick = onAgree) { Text("I agree to take part") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("No thanks") } }
    )
}

@Composable
private fun AddResultDialog(
    subjects: List<SubjectEntity>,
    onSave: (subjectId: String, label: String, score: Float, daysAgo: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var subjectId by remember { mutableStateOf<String?>(null) }
    var label by remember { mutableStateOf(EXAM_LABELS.first()) }
    var scoreText by remember { mutableStateOf("") }
    var daysText by remember { mutableStateOf("0") }
    val score = scoreText.toFloatOrNull()?.takeIf { it in 0f..100f }
    val days = daysText.toIntOrNull()?.takeIf { it in 0..365 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add an exam result") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("Subject", style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    subjects.forEach { s ->
                        FilterChip(
                            selected = subjectId == s.id,
                            onClick = { subjectId = s.id },
                            label = { Text(s.name, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                Text("Exam", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EXAM_LABELS.forEach { text ->
                        FilterChip(
                            selected = label == text,
                            onClick = { label = text },
                            label = { Text(text) }
                        )
                    }
                }
                OutlinedTextField(
                    value = scoreText,
                    onValueChange = { scoreText = it.take(6) },
                    label = { Text("Your score (%)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = daysText,
                    onValueChange = { daysText = it.take(3) },
                    label = { Text("Days since the exam (0 = today)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = subjectId != null && score != null && days != null,
                onClick = { onSave(subjectId!!, label, score!!, days!!) }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun shareCsvFiles(context: Context, files: List<File>) {
    val uris = ArrayList<Uri>(
        files.map { FileProvider.getUriForFile(context, "com.revyu.app.fileprovider", it) }
    )
    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "text/csv"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Export study data"))
}