package com.revyu.app.ui.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.revyu.app.data.remote.GeneratedTopic
import com.revyu.app.ui.components.PrimaryButton
import com.revyu.app.ui.components.SecondaryButton

@Composable
fun OutlineReviewScreen(
    viewModel: CreateStudySetViewModel,
    onGenerate: () -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(viewModel.selectedMaterial?.id) { viewModel.loadOutline() }
    var hasTappedGenerate by remember { mutableStateOf(false) }
    val outline = viewModel.outline
    val error = viewModel.outlineError

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp)
            .padding(top = 24.dp, bottom = 24.dp)
    ) {
        WizardStepHeader(step = 4, total = 5, title = "Review your topics")
        Spacer(Modifier.height(8.dp))
        Text(
            "Uncheck topics you don't need. Tap the star on the ones that matter most.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                viewModel.outlineLoading -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Finding topics in your file", style = MaterialTheme.typography.bodyMedium)
                }

                error != null -> Column(modifier = Modifier.fillMaxWidth()) {
                    Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(
                        text = "Try again",
                        onClick = { viewModel.retryOutline() },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Or skip this step and Revyu will pick the topics itself.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                outline != null -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(outline.topics, key = { it.id }) { topic ->
                        TopicRow(
                            topic = topic,
                            included = topic.id !in viewModel.excludedTopicIds,
                            starred = topic.id in viewModel.starredTopicIds,
                            onToggleIncluded = { viewModel.toggleTopicIncluded(topic.id) },
                            onToggleStarred = { viewModel.toggleTopicStarred(topic.id) }
                        )
                    }
                }
            }
        }

        if (outline != null) {
            val selected = outline.topics.count { it.id !in viewModel.excludedTopicIds }
            Text(
                "$selected of ${outline.topics.size} topics selected",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(text = "Back", onClick = onBack, modifier = Modifier.weight(1f))
            PrimaryButton(
                text = if (error != null) "Skip and generate" else "Generate Study Set",
                onClick = {
                    if (!hasTappedGenerate) {
                        hasTappedGenerate = true
                        onGenerate()
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !hasTappedGenerate &&
                        !viewModel.outlineLoading &&
                        (error != null || viewModel.canGenerateFromOutline)
            )
        }
    }
}

@Composable
private fun TopicRow(
    topic: GeneratedTopic,
    included: Boolean,
    starred: Boolean,
    onToggleIncluded: () -> Unit,
    onToggleStarred: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = included, onCheckedChange = { onToggleIncluded() })
        Column(modifier = Modifier.weight(1f)) {
            Text(topic.title, style = MaterialTheme.typography.titleSmall)
            topic.keyPoints.firstOrNull()?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
        IconButton(onClick = onToggleStarred, enabled = included) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = if (starred) "Remove priority" else "Mark as priority",
                tint = if (starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
        }
    }
}