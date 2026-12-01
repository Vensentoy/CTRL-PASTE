package com.revyu.app.widget.hub

import android.content.Context

/**
 * Pages of the single Revyu Hub widget, in dot order. Do not reorder: ordinal is persisted
 * and used as the dot index / PendingIntent slot.
 */
enum class HubPage(val sessionPrefix: String?) {
    HOME(null),
    FLASHCARD("hub_flashcard"),
    QUIZ("hub_quiz"),
    QNA("hub_qna"),
    EXAM("hub_exam");

    companion object {
        fun fromIndex(index: Int): HubPage = values().getOrElse(index) { HOME }
    }
}

/** Which page each placed hub widget is currently showing. */
object HubPageStore {
    private const val PREFS = "hub_widget_state"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(widgetId: Int) = "page_$widgetId"

    fun load(context: Context, widgetId: Int): HubPage =
        HubPage.fromIndex(prefs(context).getInt(key(widgetId), HubPage.HOME.ordinal))

    fun save(context: Context, widgetId: Int, page: HubPage) {
        prefs(context).edit().putInt(key(widgetId), page.ordinal).apply()
    }

    fun clear(context: Context, widgetId: Int) {
        prefs(context).edit().remove(key(widgetId)).apply()
    }
}

object HubWidgetActions {
    const val ACTION_GO_PAGE = "com.revyu.app.action.HUB_GO_PAGE"
    const val EXTRA_PAGE = "hub_page_index"
}