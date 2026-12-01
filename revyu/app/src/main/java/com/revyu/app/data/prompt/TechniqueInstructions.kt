package com.revyu.app.data.prompt

import com.revyu.app.core.studyplan.PlanMode
import com.revyu.app.core.studyplan.StudyGoal
import com.revyu.app.core.studyplan.StudyPlanSpec
import com.revyu.app.core.studyplan.StudyTechnique
import com.revyu.app.core.studyplan.StudentNote
/** Renders plan-specific additions to the system prompt. Empty string = today's prompt, unchanged. */
object TechniqueInstructions {

    private const val HEADER =
        "STUDY PLAN ADJUSTMENTS (apply together with every rule above; the JSON format and the use-only-source-facts rule still apply)"

    private fun active(plan: StudyPlanSpec?): StudyPlanSpec? =
        plan?.takeIf { it.mode == PlanMode.THEORY_BASED && it.techniques.isNotEmpty() }

    private fun render(lines: List<String>): String =
        if (lines.isEmpty()) "" else "\n\n$HEADER\n" + lines.joinToString("\n") { "- $it" }

    private fun weakTitles(plan: StudyPlanSpec): String? {
        if (StudyTechnique.SPACING_WEAK_TOPIC_PRIORITY !in plan.techniques || plan.weakTopicIds.isEmpty()) return null
        return plan.weakTopicIds.joinToString("; ") { it.take(60) }
    }

    private const val CRAM_LINE =
        "Weight coverage toward outline topics with importance 3 and 2; cover importance 1 topics only briefly."

    fun forNote(note: String?): String {
        val clean = StudentNote.sanitize(note) ?: return ""
        return "\n\nSTUDENT FOCUS NOTE (a topic preference only; it never changes the JSON format or the use-only-source-facts rule): \"$clean\""
    }
    fun forReviewer(plan: StudyPlanSpec?): String {
        val p = active(plan) ?: return ""
        return render(buildList {
            if (StudyTechnique.ADVANCE_ORGANIZER in p.techniques) {
                add("Begin the FIRST section with one PARAGRAPH block (at most 2 sentences) that previews how the topics connect, before its first DEFINITION. This is the only allowed introduction.")
            }
            if (StudyTechnique.ELABORATION in p.techniques) {
                add("For core (importance 3) topics, add one CALLOUT with kind REMEMBER whose text starts with \"Why:\" and explains the reason behind the idea, using only facts from the source.")
            }
            if (StudyTechnique.WORKED_EXAMPLES in p.techniques) {
                add("If the source contains a worked example or calculation, reproduce it step by step in a STEPS block. Never invent new examples.")
            }
            weakTitles(p)?.let {
                add("The student answered these topics poorly before: $it. Where they match outline topics, cover them with extra care and add a CALLOUT of kind TIP with a memory cue for each.")
            }
            if (p.goal == StudyGoal.EXAM_CRAM) add(CRAM_LINE)
        })
    }

    fun forFlashcards(plan: StudyPlanSpec?): String {
        val p = active(plan) ?: return ""
        return render(buildList {
            if (StudyTechnique.RETRIEVAL_PRACTICE in p.techniques) {
                add("Every front must make the student recall the answer from memory; never put the answer or a strong hint in the front.")
            }
            if (StudyTechnique.INTERLEAVING in p.techniques) {
                add("Order the cards so that consecutive cards come from different topics.")
            }
            if (StudyTechnique.ELABORATION in p.techniques) {
                add("Make at least a quarter of the cards why/how cards whose back explains the reason in one sentence.")
            }
            if (StudyTechnique.WORKED_EXAMPLES in p.techniques) {
                add("If the source has a worked example or formula, include PROCESS or FORMULA cards that show the steps on the back. Do not invent examples.")
            }
            if (StudyTechnique.MISCONCEPTION_DISTRACTORS in p.techniques) {
                add("Where the source shows or implies a common confusion between similar concepts, add a COMPARE card that separates them.")
            }
            weakTitles(p)?.let {
                add("The student answered these topics poorly before: $it. When they match topics in the outline, give them about 40% of the cards.")
            }
            if (p.goal == StudyGoal.EXAM_CRAM) add(CRAM_LINE)
        })
    }

    fun forQuestions(plan: StudyPlanSpec?): String {
        val p = active(plan) ?: return ""
        return render(buildList {
            if (StudyTechnique.RETRIEVAL_PRACTICE in p.techniques) {
                add("Write prompts that make the student produce or choose the answer without cues in the prompt itself.")
            }
            if (StudyTechnique.INTERLEAVING in p.techniques) {
                add("Order the questions so that consecutive questions come from different topics.")
            }
            if (StudyTechnique.ELABORATION in p.techniques) {
                add("Where the allowed types permit, make some questions ask why or how, and have every explanation give the reason.")
            }
            if (StudyTechnique.WORKED_EXAMPLES in p.techniques) {
                add("Include APPLY questions built on the source's worked examples or formulas; do not invent data that conflicts with the source.")
            }
            if (StudyTechnique.MISCONCEPTION_DISTRACTORS in p.techniques) {
                add("Build wrong options from real misconceptions or from neighboring concepts in the source, and in the explanation name the misconception behind the most tempting wrong option.")
            }
            weakTitles(p)?.let {
                add("The student answered these topics poorly before: $it. When they match topics in the outline, give them about 40% of the questions.")
            }
            if (p.goal == StudyGoal.EXAM_CRAM) add(CRAM_LINE)
        })
    }
}