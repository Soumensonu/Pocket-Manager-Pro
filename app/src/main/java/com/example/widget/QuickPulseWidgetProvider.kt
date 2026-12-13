package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class QuickPulseWidgetProvider : AppWidgetProvider() {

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
                    val ids = mgr.getAppWidgetIds(ComponentName(appCtx, QuickPulseWidgetProvider::class.java))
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

        suspend fun updateWidgetsSuspend(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val data = PocketWidgetDataLoader.loadQuickPulse(context)
            val totalStr = PocketWidgetDataLoader.formatCompactInr(data.totalBalancePaise)
            val incStr = "+${PocketWidgetDataLoader.formatCompactInr(data.todayIncomePaise)}"
            val expStr = "-${PocketWidgetDataLoader.formatCompactInr(data.todayExpensePaise)}"
            val workspaceTag = if (data.isBusinessWorkspace) {
                "${data.workspaceName} · Biz"
            } else {
                data.workspaceName
            }

            val openDashPi = WidgetContract.createDeepLinkPendingIntent(
                context, WidgetContract.ACTION_OPEN_DASHBOARD, 1100
            )
            val openSmsPi = WidgetContract.createDeepLinkPendingIntent(
                context, WidgetContract.ACTION_OPEN_SMS_REVIEW, 1101
            )
            val addExpPi = WidgetContract.createDeepLinkPendingIntent(
                context, WidgetContract.ACTION_ADD_EXPENSE, 1102
            )
            val addIncPi = WidgetContract.createDeepLinkPendingIntent(
                context, WidgetContract.ACTION_ADD_INCOME, 1103
            )
            val addSplitPi = WidgetContract.createDeepLinkPendingIntent(
                context, WidgetContract.ACTION_ADD_SPLIT, 1104
            )
            val addNotePi = WidgetContract.createDeepLinkPendingIntent(
                context, WidgetContract.ACTION_ADD_NOTE, 1105
            )
            val refreshPi = WidgetContract.createRefreshPendingIntent(
                context, QuickPulseWidgetProvider::class.java, 1106
            )

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_quick_pulse)
                views.setTextViewText(R.id.widget_pulse_workspace, workspaceTag)
                views.setTextViewText(R.id.widget_pulse_total_balance, totalStr)
                views.setTextViewText(R.id.widget_pulse_today_income, incStr)
                views.setTextViewText(R.id.widget_pulse_today_expense, expStr)

                if (data.pendingSmsCount > 0) {
                    views.setViewVisibility(R.id.widget_pulse_sms_badge, View.VISIBLE)
                    views.setTextViewText(
                        R.id.widget_pulse_sms_badge,
                        "${data.pendingSmsCount} SMS Review"
                    )
                    views.setOnClickPendingIntent(R.id.widget_pulse_sms_badge, openSmsPi)
                } else {
                    views.setViewVisibility(R.id.widget_pulse_sms_badge, View.GONE)
                }

                views.setOnClickPendingIntent(R.id.widget_pulse_root, openDashPi)
                views.setOnClickPendingIntent(R.id.widget_pulse_metrics, openDashPi)
                views.setOnClickPendingIntent(R.id.widget_pulse_refresh, refreshPi)
                views.setOnClickPendingIntent(R.id.widget_btn_add_expense, addExpPi)
                views.setOnClickPendingIntent(R.id.widget_btn_add_income, addIncPi)
                views.setOnClickPendingIntent(R.id.widget_btn_add_split, addSplitPi)
                views.setOnClickPendingIntent(R.id.widget_btn_add_note, addNotePi)

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
