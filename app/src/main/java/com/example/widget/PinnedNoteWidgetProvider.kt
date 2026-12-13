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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PinnedNoteWidgetProvider : AppWidgetProvider() {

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
                    val ids = mgr.getAppWidgetIds(ComponentName(appCtx, PinnedNoteWidgetProvider::class.java))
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

        private fun formatUpdated(millis: Long): String {
            return try {
                SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(millis))
            } catch (_: Exception) {
                "Tap to edit"
            }
        }

        suspend fun updateWidgetsSuspend(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val data = PocketWidgetDataLoader.loadPinnedNote(context)
            val note = data.note

            val tapPi = WidgetContract.createDeepLinkPendingIntent(
                context,
                if (note != null) WidgetContract.ACTION_OPEN_NOTES else WidgetContract.ACTION_ADD_NOTE,
                1400
            )

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_pinned_note)

                if (note != null) {
                    views.setTextViewText(
                        R.id.widget_note_badge,
                        if (note.isPinned) "PINNED NOTE" else "RECENT NOTE"
                    )
                    views.setTextViewText(
                        R.id.widget_note_title,
                        note.title.ifBlank { "Untitled Note" }
                    )
                    views.setTextViewText(
                        R.id.widget_note_body,
                        note.content.ifBlank { "No content yet — tap to edit." }
                    )
                    views.setTextViewText(
                        R.id.widget_note_footer,
                        "Updated ${formatUpdated(note.updatedAt)}"
                    )
                    val firstTag = note.tags.firstOrNull()
                    if (!firstTag.isNullOrBlank()) {
                        views.setViewVisibility(R.id.widget_note_tag, View.VISIBLE)
                        views.setTextViewText(R.id.widget_note_tag, "#$firstTag")
                    } else {
                        views.setViewVisibility(R.id.widget_note_tag, View.GONE)
                    }
                } else {
                    views.setTextViewText(R.id.widget_note_badge, "QUICK NOTE")
                    views.setTextViewText(R.id.widget_note_title, "No notes yet")
                    views.setTextViewText(
                        R.id.widget_note_body,
                        "Tap here to write your first pinned note in Pocket Manager."
                    )
                    views.setTextViewText(R.id.widget_note_footer, "Tap to add note")
                    views.setViewVisibility(R.id.widget_note_tag, View.GONE)
                }

                views.setOnClickPendingIntent(R.id.widget_note_root, tapPi)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
