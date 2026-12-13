package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.data.PocketDatabase
import com.example.data.ProfileManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class InteractiveChecklistWidgetProvider : AppWidgetProvider() {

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
        when (intent.action) {
            WidgetContract.BROADCAST_TOGGLE_CHECKLIST_ITEM -> {
                val itemId = intent.getIntExtra(WidgetContract.EXTRA_CHECKLIST_ITEM_ID, -1)
                val dbName = intent.getStringExtra(WidgetContract.EXTRA_WIDGET_DB_NAME)
                if (itemId <= 0) return

                val pendingResult = goAsync()
                scope.launch {
                    try {
                        val appCtx = context.applicationContext
                        val resolvedDbName = dbName?.takeIf { it.isNotBlank() }
                            ?: ProfileManager.getInstance(appCtx).getActiveProfile().dbName
                        val dao = PocketDatabase.getDatabase(appCtx, resolvedDbName).pocketDao()
                        val item = dao.getChecklistItemsList().find { it.id == itemId }
                        if (item != null) {
                            dao.updateChecklistItem(item.copy(isChecked = !item.isChecked))
                            val parent = dao.getChecklistsList().find { it.id == item.checklistId }
                            if (parent != null) {
                                dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
                            }
                        }
                        val mgr = AppWidgetManager.getInstance(appCtx)
                        val ids = mgr.getAppWidgetIds(
                            ComponentName(appCtx, InteractiveChecklistWidgetProvider::class.java)
                        )
                        if (ids.isNotEmpty()) {
                            updateWidgetsSuspend(appCtx, mgr, ids)
                        }
                    } finally {
                        runCatching { pendingResult.finish() }
                    }
                }
            }
            WidgetContract.BROADCAST_REFRESH_WIDGETS -> {
                val pendingResult = goAsync()
                scope.launch {
                    try {
                        val appCtx = context.applicationContext
                        val mgr = AppWidgetManager.getInstance(appCtx)
                        val ids = mgr.getAppWidgetIds(
                            ComponentName(appCtx, InteractiveChecklistWidgetProvider::class.java)
                        )
                        if (ids.isNotEmpty()) {
                            updateWidgetsSuspend(appCtx, mgr, ids)
                        }
                    } finally {
                        runCatching { pendingResult.finish() }
                    }
                }
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val rowIds = intArrayOf(
            R.id.widget_cl_row_0,
            R.id.widget_cl_row_1,
            R.id.widget_cl_row_2,
            R.id.widget_cl_row_3,
            R.id.widget_cl_row_4,
            R.id.widget_cl_row_5
        )
        private val iconIds = intArrayOf(
            R.id.widget_cl_icon_0,
            R.id.widget_cl_icon_1,
            R.id.widget_cl_icon_2,
            R.id.widget_cl_icon_3,
            R.id.widget_cl_icon_4,
            R.id.widget_cl_icon_5
        )
        private val textIds = intArrayOf(
            R.id.widget_cl_text_0,
            R.id.widget_cl_text_1,
            R.id.widget_cl_text_2,
            R.id.widget_cl_text_3,
            R.id.widget_cl_text_4,
            R.id.widget_cl_text_5
        )

        suspend fun updateWidgetsSuspend(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val data = PocketWidgetDataLoader.loadChecklist(context)
            val openChecklistsPi = WidgetContract.createDeepLinkPendingIntent(
                context, WidgetContract.ACTION_OPEN_CHECKLISTS, 1300
            )

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_checklist)
                views.setTextViewText(R.id.widget_checklist_title, data.title)

                val progressLabel = if (data.totalCount > 0) {
                    "${data.checkedCount}/${data.totalCount} done · Tap item to toggle"
                } else {
                    "Tap + to add a checklist"
                }
                views.setTextViewText(R.id.widget_checklist_progress, progressLabel)

                views.setOnClickPendingIntent(R.id.widget_checklist_header, openChecklistsPi)
                views.setOnClickPendingIntent(R.id.widget_checklist_add_btn, openChecklistsPi)
                views.setOnClickPendingIntent(R.id.widget_checklist_empty, openChecklistsPi)

                if (data.visibleItems.isEmpty()) {
                    views.setViewVisibility(R.id.widget_checklist_empty, View.VISIBLE)
                    for (i in 0 until 6) {
                        views.setViewVisibility(rowIds[i], View.GONE)
                    }
                } else {
                    views.setViewVisibility(R.id.widget_checklist_empty, View.GONE)
                    for (i in 0 until 6) {
                        val item = data.visibleItems.getOrNull(i)
                        if (item != null) {
                            views.setViewVisibility(rowIds[i], View.VISIBLE)
                            views.setImageViewResource(
                                iconIds[i],
                                if (item.isChecked) R.drawable.ic_widget_check_on else R.drawable.ic_widget_check_off
                            )
                            val label = if (item.quantity.isNotBlank()) {
                                "${item.title} (${item.quantity})"
                            } else {
                                item.title
                            }
                            views.setTextViewText(textIds[i], label)
                            views.setTextColor(
                                textIds[i],
                                if (item.isChecked) Color.parseColor("#6D9485") else Color.parseColor("#E9F7F1")
                            )
                            val flags = if (item.isChecked) {
                                Paint.ANTI_ALIAS_FLAG or Paint.STRIKE_THRU_TEXT_FLAG
                            } else {
                                Paint.ANTI_ALIAS_FLAG
                            }
                            views.setInt(textIds[i], "setPaintFlags", flags)

                            val toggleIntent = Intent(context, InteractiveChecklistWidgetProvider::class.java).apply {
                                action = WidgetContract.BROADCAST_TOGGLE_CHECKLIST_ITEM
                                putExtra(WidgetContract.EXTRA_CHECKLIST_ITEM_ID, item.id)
                                putExtra(WidgetContract.EXTRA_WIDGET_DB_NAME, data.dbName)
                            }
                            val togglePi = PendingIntent.getBroadcast(
                                context,
                                1310 + item.id,
                                toggleIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                            )
                            views.setOnClickPendingIntent(rowIds[i], togglePi)
                        } else {
                            views.setViewVisibility(rowIds[i], View.GONE)
                        }
                    }
                }

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
