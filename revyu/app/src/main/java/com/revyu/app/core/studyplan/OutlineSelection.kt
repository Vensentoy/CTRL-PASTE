package com.revyu.app.core.studyplan

import com.revyu.app.data.remote.GeneratedOutline

object OutlineSelection {
    /** Outline without the topics the student unchecked. Ids and order are kept. */
    fun withoutExcluded(outline: GeneratedOutline, excludedIds: Set<String>): GeneratedOutline =
        GeneratedOutline(outline.topics.filter { it.id !in excludedIds })

    /** Titles of starred topics that are still included, in outline order. */
    fun starredTitles(outline: GeneratedOutline, starredIds: Set<String>, excludedIds: Set<String>): List<String> =
        outline.topics
            .filter { it.id in starredIds && it.id !in excludedIds }
            .map { it.title.trim() }
            .filter { it.isNotEmpty() }

    /** At least one topic must stay selected. */
    fun canGenerate(outline: GeneratedOutline?, excludedIds: Set<String>): Boolean =
        outline != null && outline.topics.any { it.id !in excludedIds }
}