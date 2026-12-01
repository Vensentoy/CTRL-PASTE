package com.revyu.app.widget.hub

import android.app.PendingIntent
import android.widget.RemoteViews
import com.revyu.app.R

object HubPagerUi {

    private val DOT_IDS = intArrayOf(
        R.id.widget_hub_dot_0,
        R.id.widget_hub_dot_1,
        R.id.widget_hub_dot_2,
        R.id.widget_hub_dot_3,
        R.id.widget_hub_dot_4
    )

    fun bind(views: RemoteViews, current: HubPage, goTo: (HubPage) -> PendingIntent) {
        HubPage.values().forEach { page ->
            val id = DOT_IDS[page.ordinal]
            views.setImageViewResource(
                id,
                if (page == current) R.drawable.ic_hub_dot_on else R.drawable.ic_hub_dot_off
            )
            views.setOnClickPendingIntent(id, goTo(page))
        }
    }
}