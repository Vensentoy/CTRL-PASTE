package com.revyu.app.widget.hub

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.revyu.app.MainActivity
import com.revyu.app.R
import com.revyu.app.RevyuApplication
import com.revyu.app.core.preferences.AppSettings
import com.revyu.app.core.widget.SmartScheduleData
import com.revyu.app.widget.RevyuWidgetProvider
import com.revyu.app.widget.RevyuWidgetRenderer
import com.revyu.app.widget.hub.HubWidgetActions.ACTION_GO_PAGE
import com.revyu.app.widget.hub.HubWidgetActions.EXTRA_PAGE
import com.revyu.app.widget.interactive.ClickIntents
import com.revyu.app.widget.interactive.InteractiveWidgetActions.ACTION_FLIP
import com.revyu.app.widget.interactive.InteractiveWidgetActions.ACTION_PICK_OPTION
import com.revyu.app.widget.interactive.InteractiveWidgetActions.ACTION_PREV
import com.revyu.app.widget.interactive.InteractiveWidgetActions.ACTION_REBUILD
import com.revyu.app.widget.interactive.InteractiveWidgetActions.ACTION_RESTART
import com.revyu.app.widget.interactive.InteractiveWidgetActions.ACTION_SUBMIT
import com.revyu.app.widget.interactive.InteractiveWidgetActions.EXTRA_OPTION_INDEX
import com.revyu.app.widget.interactive.InteractiveWidgetActions.INTERACTIVE_ACTIONS
import com.revyu.app.widget.interactive.PracticeWidgetData
import com.revyu.app.widget.interactive.PracticeWidgetRenderer
import com.revyu.app.widget.interactive.PracticeWidgetSession
import com.revyu.app.widget.interactive.PracticeWidgetSessionFlow
import com.revyu.app.widget.interactive.PracticeWidgetSessionStore
import com.revyu.app.widget.interactive.RenderModel
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Brain of the ONE Revyu launcher widget ([RevyuWidgetProvider]).
 *
 * Pages: HOME (the schedule design, 3 size layouts) + Flashcard / Quiz / Q&A / Exam
 * (widget_hub_practice). The page dots at the bottom switch pages by sending
 * [ACTION_GO_PAGE] to [RevyuWidgetProvider], which forwards it here.
 *
 * Only the visible page is ever rendered. That matters for Exam: building an Exam session
 * starts a DB attempt, so it must never be built in the background.
 */
object HubController {

    private const val REQUEST_CALENDAR = 1001
    private const val REQUEST_VIEW_ALL = 1002
    private const val REQUEST_EXAM_BASE = 2000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store get() = PracticeWidgetSessionStore
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    // ---- Entry points ---------------------------------------------------------------------

    fun isHubAction(intent: Intent): Boolean {
        val action = intent.action ?: return false
        return action == ACTION_GO_PAGE || action in INTERACTIVE_ACTIONS
    }

    /** Called from RevyuWidgetProvider.onReceive. [onDone] finishes the goAsync() result. */
    fun handle(context: Context, intent: Intent, onDone: () -> Unit) {
        val action = intent.action
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        if (action == null || widgetId <= 0) {
            onDone()
            return
        }
        val option = intent.getIntExtra(EXTRA_OPTION_INDEX, -1)
        val pageIndex = intent.getIntExtra(EXTRA_PAGE, HubPage.HOME.ordinal)
        scope.launch {
            try {
                handleAction(context, widgetId, action, option, pageIndex)
            } finally {
                onDone()
            }
        }
    }

    fun onDeleted(context: Context, widgetIds: IntArray) {
        widgetIds.forEach { id ->
            HubPage.values().forEach { page ->
                page.sessionPrefix?.let { store.clear(context, store.sessionKey(it, id)) }
            }
            HubPageStore.clear(context, id)
        }
    }

    /** Re-render every placed widget (visible page only). Called by WidgetRefreshWorker. */
    suspend fun refreshAll(context: Context, manager: AppWidgetManager) {
        val ids = manager.getAppWidgetIds(ComponentName(context, RevyuWidgetProvider::class.java))
        if (ids.isEmpty()) return

        // Fetch once, and only if some widget is actually on the Home page. Never retry: a
        // failed read must still paint a helpful state instead of leaving the raw XML.
        val needsHome = ids.any { HubPageStore.load(context, it) == HubPage.HOME }
        val data = if (needsHome) loadScheduleData(context) else null
        val settings = if (needsHome) loadSettings(context) else null

        ids.forEach { id ->
            // One broken widget must not block the others.
            runCatching { renderWidget(context, manager, id, data, settings) }
        }
    }

    suspend fun renderWidget(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        data: SmartScheduleData? = null,
        settings: AppSettings? = null
    ) {
        val page = HubPageStore.load(context, widgetId)
        if (page == HubPage.HOME) {
            renderHome(
                context, manager, widgetId,
                data ?: loadScheduleData(context),
                settings ?: loadSettings(context)
            )
        } else {
            renderPractice(context, manager, widgetId, page)
        }
    }

    /** Broadcast that switches this widget to [page] (the page dots). */
    fun goPagePendingIntent(context: Context, widgetId: Int, page: HubPage): PendingIntent {
        val intent = Intent(context, RevyuWidgetProvider::class.java).apply {
            action = ACTION_GO_PAGE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            putExtra(EXTRA_PAGE, page.ordinal)
        }
        return PendingIntent.getBroadcast(
            context,
            widgetId * 100 + 60 + page.ordinal,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun placeholderData(): SmartScheduleData {
        val today = Date()
        return SmartScheduleData(
            weekdayLabel = SimpleDateFormat("EEEE", Locale.US).format(today).uppercase(Locale.US),
            dateLabel = SimpleDateFormat("MMMM d", Locale.US).format(today),
            now = null,
            exam = null,
            next = null,
            classCountToday = 0,
            hasSchedule = false
        )
    }

    // ---- Actions --------------------------------------------------------------------------

    private suspend fun handleAction(
        context: Context,
        widgetId: Int,
        action: String,
        option: Int,
        pageIndex: Int
    ) {
        val manager = AppWidgetManager.getInstance(context)

        if (action == ACTION_GO_PAGE) {
            HubPageStore.save(context, widgetId, HubPage.fromIndex(pageIndex))
            renderWidget(context, manager, widgetId)
            return
        }

        val page = HubPageStore.load(context, widgetId)
        val prefix = page.sessionPrefix ?: return // Home has no practice actions.
        val key = store.sessionKey(prefix, widgetId)

        when (action) {
            ACTION_REBUILD, ACTION_RESTART -> {
                store.clear(context, key)
                renderWidget(context, manager, widgetId)
            }
            ACTION_SUBMIT -> {
                val session = store.load(context, key) as? PracticeWidgetSession.Exam ?: return
                val finished = PracticeWidgetSessionFlow.apply(session, ACTION_SUBMIT, -1)
                        as PracticeWidgetSession.Exam
                runCatching { submitExamToDb(context, finished) }
                store.save(context, key, finished)
                commitPractice(context, manager, widgetId, page, finished)
            }
            else -> {
                val existing = store.load(context, key)
                if (existing == null) {
                    renderWidget(context, manager, widgetId)
                    return
                }
                val updated = PracticeWidgetSessionFlow.apply(existing, action, option)
                if (updated != existing) store.save(context, key, updated)
                commitPractice(context, manager, widgetId, page, updated)
            }
        }
    }

    // ---- Home page (the existing schedule design) ------------------------------------------

    private suspend fun loadScheduleData(context: Context): SmartScheduleData {
        val app = context.applicationContext as RevyuApplication
        return runCatching { app.container.widgetDataRepository.smartScheduleData() }
            .getOrElse { placeholderData() }
    }

    private suspend fun loadSettings(context: Context): AppSettings {
        val app = context.applicationContext as RevyuApplication
        return runCatching { app.container.appSettingsStore.settings.first() }
            .getOrDefault(AppSettings())
    }

    private fun renderHome(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        data: SmartScheduleData,
        settings: AppSettings
    ) {
        val layoutRes = RevyuWidgetRenderer.appWidgetManagerSizeToLayout(manager, widgetId)
            .takeIf { it != 0 }
            ?: R.layout.widget_schedule_medium

        val views = RevyuWidgetRenderer.render(context, layoutRes, data, settings.accentColor).apply {
            setOnClickPendingIntent(R.id.widget_root, openCalendar(context, REQUEST_CALENDAR))

            // "Start Review →" deep-links into exam mode or that subject.
            val exam = data.exam
            if (exam != null && RevyuWidgetRenderer.canShowExam(layoutRes)) {
                val pendingIntent = if (exam.studySetId != null) {
                    openStudySet(context, exam.studySetId, examRequestCode(exam.subjectId))
                } else {
                    openSubject(context, exam.subjectId, examRequestCode(exam.subjectId))
                }
                setOnClickPendingIntent(R.id.widget_exam_start, pendingIntent)
            }

            if (RevyuWidgetRenderer.canShowFooter(layoutRes)) {
                setOnClickPendingIntent(R.id.widget_footer_viewall, openCalendar(context, REQUEST_VIEW_ALL))
            }

            HubPagerUi.bind(this, HubPage.HOME) { goPagePendingIntent(context, widgetId, it) }
        }
        manager.updateAppWidget(widgetId, views)
    }

    // ---- Practice pages -------------------------------------------------------------------

    private suspend fun buildSession(context: Context, widgetId: Int, page: HubPage): PracticeWidgetSession? =
        when (page) {
            HubPage.FLASHCARD -> PracticeWidgetData.buildFlashcardSession(context, widgetId)
            HubPage.QUIZ -> PracticeWidgetData.buildChoiceSession(context, widgetId)
            HubPage.QNA -> PracticeWidgetData.buildQnaSession(context, widgetId)
            HubPage.EXAM -> PracticeWidgetData.buildExamSession(context, widgetId)
            HubPage.HOME -> null
        }

    private suspend fun renderPractice(context: Context, manager: AppWidgetManager, widgetId: Int, page: HubPage) {
        val key = store.sessionKey(page.sessionPrefix ?: return, widgetId)
        val existing = store.load(context, key)
        val today = LocalDate.now().format(dateFmt)
        // Flashcard/Quiz/Q&A re-pick daily; an Exam attempt is never silently replaced.
        val stale = existing != null && existing.pickedOn != today && existing !is PracticeWidgetSession.Exam

        val session = if (existing == null || stale) {
            buildSession(context, widgetId, page)?.also { store.save(context, key, it) }
        } else {
            existing
        }

        if (session == null) {
            store.clear(context, key)
            val model = RenderModel(
                title = context.getString(R.string.app_name),
                pill = "",
                prompt = context.getString(R.string.hub_no_content),
                primaryLabel = " "
            )
            val intents = ClickIntents(open = openApp(context, widgetId, studySetId = null))
            commit(context, manager, widgetId, page, model, intents)
        } else {
            commitPractice(context, manager, widgetId, page, session)
        }
    }

    private fun commitPractice(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        page: HubPage,
        session: PracticeWidgetSession
    ) {
        val model = PracticeWidgetRenderer.map(context, session)
        commit(context, manager, widgetId, page, model, buildIntents(context, widgetId, session, model))
    }

    private fun commit(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        page: HubPage,
        model: RenderModel,
        intents: ClickIntents
    ) {
        val views = PracticeWidgetRenderer.render(context, model, intents, R.layout.widget_hub_practice)
        HubPagerUi.bind(views, page) { goPagePendingIntent(context, widgetId, it) }
        manager.updateAppWidget(widgetId, views)
    }

    private suspend fun submitExamToDb(context: Context, finished: PracticeWidgetSession.Exam) {
        val container = (context.applicationContext as RevyuApplication).container
        val attempt = container.studySetRepository.getExamAttempt(finished.attemptId) ?: return
        container.studySetRepository.submitExamAttempt(
            attempt,
            PracticeWidgetSessionFlow.buildExamAnswers(finished)
        )
    }

    private fun buildIntents(
        context: Context,
        widgetId: Int,
        session: PracticeWidgetSession,
        model: RenderModel
    ): ClickIntents {
        fun pi(action: String, slot: Int, option: Int = -1): PendingIntent {
            val intent = Intent(context, RevyuWidgetProvider::class.java).apply {
                setAction(action)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                if (option >= 0) putExtra(EXTRA_OPTION_INDEX, option)
            }
            return PendingIntent.getBroadcast(
                context,
                widgetId * 100 + slot,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        return ClickIntents(
            body = if (session is PracticeWidgetSession.Flashcard) pi(ACTION_FLIP, 5) else null,
            prev = if (model.prevVisible) pi(ACTION_PREV, 2) else null,
            primary = model.primaryAction?.let { pi(it, 3) },
            open = openApp(context, widgetId, session.studySetId),
            options = model.options.indices.map { pi(ACTION_PICK_OPTION, 10 + it, it) }
        )
    }

    // ---- PendingIntent helpers ------------------------------------------------------------
    // Broadcast request codes per widget (widgetId * 100 + slot): 2 prev, 3 primary, 5 flip,
    // 10..13 options, 50 open, 60..64 page dots.

    private fun activityIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

    private fun activityPi(context: Context, requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun openApp(context: Context, widgetId: Int, studySetId: String?): PendingIntent {
        val intent = activityIntent(context)
        if (studySetId != null) intent.putExtra(MainActivity.EXTRA_OPEN_STUDY_SET_ID, studySetId)
        return activityPi(context, widgetId * 100 + 50, intent)
    }

    private fun openCalendar(context: Context, requestCode: Int): PendingIntent =
        activityPi(
            context,
            requestCode,
            activityIntent(context).putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_SMART_CALENDAR)
        )

    private fun openSubject(context: Context, subjectId: String?, requestCode: Int): PendingIntent {
        val intent = activityIntent(context)
        if (subjectId != null) intent.putExtra(MainActivity.EXTRA_OPEN_SUBJECT_ID, subjectId)
        return activityPi(context, requestCode, intent)
    }

    private fun openStudySet(context: Context, studySetId: String, requestCode: Int): PendingIntent =
        activityPi(
            context,
            requestCode,
            activityIntent(context).putExtra(MainActivity.EXTRA_OPEN_STUDY_SET_ID, studySetId)
        )

    /** Distinct request code per subject so two exams never overwrite each other's intent. */
    private fun examRequestCode(subjectId: String?): Int =
        REQUEST_EXAM_BASE + (subjectId?.hashCode() ?: 0)
}