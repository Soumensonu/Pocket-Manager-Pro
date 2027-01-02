package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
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
                        val item = dao.getChecklistItemById(itemId)
                        if (item != null) {
                            dao.updateChecklistItem(item.copy(isChecked = !item.isChecked))
                            dao.getChecklistById(item.checklistId)?.let { parent ->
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

        suspend fun updateWidgetsSuspend(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val data = PocketWidgetDataLoader.loadChecklist(context)
            val openChecklistsIntent = Intent(context, com.example.MainActivity::class.java).apply {
                action = "com.example.pocketmanager.WIDGET_NAV_${WidgetContract.ACTION_OPEN_CHECKLISTS}"
                putExtra(WidgetContract.EXTRA_WIDGET_ACTION, WidgetContract.ACTION_OPEN_CHECKLISTS)
                data.checklistId?.takeIf { it > 0 }?.let { cid ->
                    putExtra(WidgetContract.EXTRA_CHECKLIST_ID, cid)
                }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openChecklistsPi = PendingIntent.getActivity(
                context,
                1300,
                openChecklistsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val toggleTemplateIntent = Intent(context, InteractiveChecklistWidgetProvider::class.java).apply {
                action = WidgetContract.BROADCAST_TOGGLE_CHECKLIST_ITEM
            }
            // FLAG_MUTABLE is required on Android 12+ so ListView fill-in extras merge cleanly
            val toggleTemplatePi = PendingIntent.getBroadcast(
                context,
                1305,
                toggleTemplateIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_checklist)
                views.setTextViewText(R.id.widget_checklist_title, data.title)

                val progressLabel = if (data.totalCount > 0) {
                    context.getString(
                        R.string.widget_checklist_progress_done,
                        data.checkedCount,
                        data.totalCount
                    )
                } else {
                    context.getString(R.string.widget_checklist_progress_empty)
                }
                views.setTextViewText(R.id.widget_checklist_progress, progressLabel)

                views.setOnClickPendingIntent(R.id.widget_checklist_header, openChecklistsPi)
                views.setOnClickPendingIntent(R.id.widget_checklist_add_btn, openChecklistsPi)
                views.setOnClickPendingIntent(R.id.widget_checklist_empty, openChecklistsPi)

                val serviceIntent = Intent(context, ChecklistWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    putExtra(WidgetContract.EXTRA_WIDGET_DB_NAME, data.dbName)
                    setData(Uri.parse(toUri(Intent.URI_INTENT_SCHEME)))
                }
                @Suppress("DEPRECATION")
                views.setRemoteAdapter(R.id.widget_cl_list, serviceIntent)
                views.setEmptyView(R.id.widget_cl_list, R.id.widget_checklist_empty)
                views.setPendingIntentTemplate(R.id.widget_cl_list, toggleTemplatePi)

                appWidgetManager.updateAppWidget(widgetId, views)
                @Suppress("DEPRECATION")
                appWidgetManager.notifyAppWidgetViewDataChanged(widgetId, R.id.widget_cl_list)
            }
        }
    }
}
