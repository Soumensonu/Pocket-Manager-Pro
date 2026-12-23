package com.example.domain

import android.content.Context

/**
 * Workspace-scoped SharedPreferences helper storing the single pinned active goal ID
 * shown prominently on the Dashboard BentoGoalsCard.
 * Zero Room schema changes required; isolated per workspace DB name.
 */
object GoalPinPrefs {
    private const val PREFS_NAME = "pocket_goal_pin_prefs"
    private const val NO_PIN = -1

    private fun keyFor(dbName: String): String = "pinned_goal_${dbName.trim()}"

    fun getPinnedGoalId(context: Context, dbName: String): Int? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getInt(keyFor(dbName), NO_PIN)
        return if (raw > 0) raw else null
    }

    fun setPinnedGoalId(context: Context, dbName: String, goalId: Int?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (goalId != null && goalId > 0) {
            editor.putInt(keyFor(dbName), goalId)
        } else {
            editor.remove(keyFor(dbName))
        }
        editor.apply()
    }

    fun clearPinnedGoalIfMatches(context: Context, dbName: String, goalId: Int) {
        if (getPinnedGoalId(context, dbName) == goalId) {
            setPinnedGoalId(context, dbName, null)
        }
    }
}
