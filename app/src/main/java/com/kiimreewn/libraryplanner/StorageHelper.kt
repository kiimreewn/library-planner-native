package com.kiimreewn.libraryplanner

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object StorageHelper {
    private const val PREFS_NAME = "library_planner_native_store"
    private const val KEY_BOOKINGS = "bookings_json"
    private const val KEY_PREFS = "prefs_json"
    private const val KEY_SCHEDULED_CODES = "scheduled_alarm_codes"

    const val DEFAULT_PACKAGE = "com.futurenuri.yonseilibrary"

    private fun getPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadBookingsJson(context: Context): String {
        return getPrefs(context).getString(KEY_BOOKINGS, "[]") ?: "[]"
    }

    fun saveBookingsJson(context: Context, json: String) {
        getPrefs(context).edit().putString(KEY_BOOKINGS, json).apply()
    }

    fun loadPrefsJson(context: Context): String {
        val defaultJson = JSONObject().apply {
            put("startAlert", true)
            put("deadlineAlert", true)
            put("endAlert", true)
            put("nightAlert", false)
            put("packageName", DEFAULT_PACKAGE)
        }.toString()
        return getPrefs(context).getString(KEY_PREFS, defaultJson) ?: defaultJson
    }

    fun savePrefsJson(context: Context, json: String) {
        getPrefs(context).edit().putString(KEY_PREFS, json).apply()
    }

    fun getScheduledCodes(context: Context): Set<String> {
        return getPrefs(context).getStringSet(KEY_SCHEDULED_CODES, emptySet()) ?: emptySet()
    }

    fun saveScheduledCodes(context: Context, codes: Set<String>) {
        getPrefs(context).edit().putStringSet(KEY_SCHEDULED_CODES, codes).apply()
    }

    fun isBookingStillUnchecked(context: Context, bookingId: String): Boolean {
        return try {
            val arr = JSONArray(loadBookingsJson(context))
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                if (obj.optString("id") == bookingId) {
                    return !obj.optBoolean("checkedIn", false)
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    fun getTargetLibraryPackage(context: Context): String {
        return try {
            val obj = JSONObject(loadPrefsJson(context))
            val pkg = obj.optString("packageName", DEFAULT_PACKAGE).trim()
            if (pkg.isNotEmpty()) pkg else DEFAULT_PACKAGE
        } catch (e: Exception) {
            DEFAULT_PACKAGE
        }
    }
}
