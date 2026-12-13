package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SplitAndDuesWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        scope.launch {
            try {
                updateWidgetsSuspend(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WidgetContract.BROADCAST_REFRESH_WIDGETS) {
            val pendingResult = goAsync()
            scope.launch {
                try {
                    val appCtx = context.applicationContext
                    val mgr = AppWidgetManager.getInstance(appCtx)
                    val ids = mgr.getAppWidgetIds(ComponentName(appCtx, SplitAndDuesWidgetProvider::class.java))
                    if (ids.isNotEmpty()) {
                        updateWidgetsSuspend(appCtx, mgr, ids)
                    }
                } finally {
                    runCatching { pendingResult.finish() }
                }
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val dueRowIds = intArrayOf(R.id.widget_due_row_0, R.id.widget_due_row_1)
        private val dueTitleIds = intArrayOf(R.id.widget_due_title_0, R.id.widget_due_title_1)
        private val dueDateIds = intArrayOf(R.id.widget_due_date_0, R.id.widget_due_date_1)
        private val dueAmountIds = intArrayOf(R.id.widget_due_amount_0, R.id.widget_due_amount_1)

        suspend fun updateWidgetsSuspend(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val data = PocketWidgetDataLoader.loadSplitAndDues(context)
            val getBackStr = PocketWidgetDataLoader.formatCompactInr(data.youGetBackPaise)
            val youOweStr = PocketWidgetDataLoader.formatCompactInr(data.youOwePaise)
            val groupsBadge = if (data.activeUnsettledGroups > 0) {
                "${data.activeUnsettledGroups} active"
            } else {
                "All settled"
            }

            val openSplitPi = WidgetContract.createDeepLinkPendingIntent(
                context, WidgetContract.ACTION_OPEN_SPLIT, 1200
            )
            val openDebtsPi = WidgetContract.createDeepLinkPendingIntent(
                context, WidgetContract.ACTION_OPEN_DEBTS, 1201
            )
            val refreshPi = WidgetContract.createRefreshPendingIntent(
                context, SplitAndDuesWidgetProvider::class.java, 1202
            )

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_split_dues)
                views.setTextViewText(R.id.widget_split_header_title, "Split & Dues · ${data.workspaceName}")
                views.setTextViewText(R.id.widget_split_groups_badge, groupsBadge)
                views.setTextViewText(R.id.widget_split_get_back, getBackStr)
                views.setTextViewText(R.id.widget_split_you_owe, youOweStr)

                if (data.upcomingDues.isEmpty()) {
                    views.setViewVisibility(R.id.widget_dues_empty, View.VISIBLE)
                    for (i in 0 until 2) {
                        views.setViewVisibility(dueRowIds[i], View.GONE)
                    }
                } else {
                    views.setViewVisibility(R.id.widget_dues_empty, View.GONE)
                    for (i in 0 until 2) {
                        val due = data.upcomingDues.getOrNull(i)
                        if (due != null) {
                            views.setViewVisibility(dueRowIds[i], View.VISIBLE)
                            views.setTextViewText(dueTitleIds[i], due.title)
                            views.setTextViewText(dueDateIds[i], due.dueLabel)
                            views.setTextColor(
                                dueDateIds[i],
                                if (due.isOverdue) Color.parseColor("#FF7A70") else Color.parseColor("#F5B74C")
                            )
                            views.setTextViewText(
                                dueAmountIds[i],
                                PocketWidgetDataLoader.formatCompactInr(due.amountPaise)
                            )
                            views.setTextColor(
                                dueAmountIds[i],
                                if (due.isReceivable) Color.parseColor("#52E0A1") else Color.parseColor("#FF7A70")
                            )
                            views.setOnClickPendingIntent(dueRowIds[i], openDebtsPi)
                        } else {
                            views.setViewVisibility(dueRowIds[i], View.GONE)
                        }
                    }
                }

                views.setOnClickPendingIntent(R.id.widget_split_summary_container, openSplitPi)
                views.setOnClickPendingIntent(R.id.widget_split_header_title, openSplitPi)
                views.setOnClickPendingIntent(R.id.widget_split_groups_badge, openSplitPi)
                views.setOnClickPendingIntent(R.id.widget_dues_container, openDebtsPi)
                views.setOnClickPendingIntent(R.id.widget_split_refresh, refreshPi)

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
