package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.os.Binder
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.R
import com.example.data.ChecklistItemEntity
import com.example.domain.ChecklistPricing
import com.example.domain.FinanceEngine
import com.example.domain.MemberExpenseReportEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class ChecklistWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return ChecklistRemoteViewsFactory(applicationContext)
    }
}

private class ChecklistRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var dbName: String = ""
    private var checklistId: Int = -1
    private var trackCost: Boolean = true
    private var items: List<ChecklistItemEntity> = emptyList()

    override fun onCreate() {
        // Data is loaded in onDataSetChanged()
    }

    override fun onDataSetChanged() {
        val identityToken = Binder.clearCallingIdentity()
        try {
            val data = runBlocking(Dispatchers.IO) {
                PocketWidgetDataLoader.loadChecklist(context)
            }
            dbName = data.dbName
            checklistId = data.checklistId ?: -1
            trackCost = data.trackCost
            items = data.visibleItems
        } finally {
            Binder.restoreCallingIdentity(identityToken)
        }
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews? {
        val item = items.getOrNull(position) ?: return null
        val views = RemoteViews(context.packageName, R.layout.widget_checklist_item)

        views.setImageViewResource(
            R.id.widget_cl_item_icon,
            if (item.isChecked) R.drawable.ic_widget_check_on else R.drawable.ic_widget_check_off
        )

        views.setTextViewText(R.id.widget_cl_item_title, item.title)
        views.setTextColor(
            R.id.widget_cl_item_title,
            if (item.isChecked) Color.parseColor("#6D9485") else Color.parseColor("#E9F7F1")
        )
        val paintFlags = if (item.isChecked) {
            Paint.ANTI_ALIAS_FLAG or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            Paint.ANTI_ALIAS_FLAG
        }
        views.setInt(R.id.widget_cl_item_title, "setPaintFlags", paintFlags)

        val subtitleParts = mutableListOf<String>()
        if (item.quantity.isNotBlank()) {
            subtitleParts.add(ChecklistPricing.formatDisplayQuantity(item.quantity.trim()))
        }
        if (trackCost && item.estimatedCost > 0.0) {
            val paise = FinanceEngine.toPaise(item.estimatedCost)
            if (paise > 0L) {
                subtitleParts.add(MemberExpenseReportEngine.formatMinorUnits(paise, compact = false))
            }
        }
        if (subtitleParts.isNotEmpty()) {
            views.setViewVisibility(R.id.widget_cl_item_sub, View.VISIBLE)
            views.setTextViewText(R.id.widget_cl_item_sub, subtitleParts.joinToString(" · "))
            views.setTextColor(
                R.id.widget_cl_item_sub,
                if (item.isChecked) Color.parseColor("#547569") else Color.parseColor("#88B5A3")
            )
        } else {
            views.setViewVisibility(R.id.widget_cl_item_sub, View.GONE)
        }

        val fillInIntent = Intent().apply {
            putExtra(WidgetContract.EXTRA_CHECKLIST_ITEM_ID, item.id)
            putExtra(WidgetContract.EXTRA_CHECKLIST_ID, item.checklistId.takeIf { it > 0 } ?: checklistId)
            putExtra(WidgetContract.EXTRA_WIDGET_DB_NAME, dbName)
        }
        views.setOnClickFillInIntent(R.id.widget_cl_item_row, fillInIntent)

        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = items.getOrNull(position)?.id?.toLong() ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}
