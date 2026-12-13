package com.saleh.speedclock

import android.content.Context

/** All user settings, stored on the phone. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("speed_clock", Context.MODE_PRIVATE)

    private fun i(k: String, d: Int) = sp.getInt(k, d)
    private fun b(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun put(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    private fun put(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()

    var timeFont: Int
        get() = i("timeFont", 0)
        set(v) = put("timeFont", v)
    var dateFont: Int
        get() = i("dateFont", 6)
        set(v) = put("dateFont", v)
    var timeColor: Int
        get() = i("timeColor", 0)
        set(v) = put("timeColor", v)
    var dateColor: Int
        get() = i("dateColor", 0)
        set(v) = put("dateColor", v)
    var timeSize: Int
        get() = i("timeSize", 120)
        set(v) = put("timeSize", v)
    var dateSize: Int
        get() = i("dateSize", 26)
        set(v) = put("dateSize", v)
    var use24h: Boolean
        get() = b("use24h", false)
        set(v) = put("use24h", v)
    var showSeconds: Boolean
        get() = b("showSeconds", true)
        set(v) = put("showSeconds", v)
    var showHijri: Boolean
        get() = b("showHijri", true)
        set(v) = put("showHijri", v)
    var arabicDate: Boolean
        get() = b("arabicDate", false)
        set(v) = put("arabicDate", v)
    var blinkColon: Boolean
        get() = b("blinkColon", true)
        set(v) = put("blinkColon", v)
    var animations: Boolean
        get() = b("animations", true)
        set(v) = put("animations", v)
    var animStyle: Int
        get() = i("animStyle", 1)
        set(v) = put("animStyle", v)
    var glow: Boolean
        get() = b("glow", false)
        set(v) = put("glow", v)
    var kenBurns: Boolean
        get() = b("kenBurns", true)
        set(v) = put("kenBurns", v)
    var progressBar: Boolean
        get() = b("progressBar", true)
        set(v) = put("progressBar", v)
    var showCredits: Boolean
        get() = b("showCredits", true)
        set(v) = put("showCredits", v)
    var position: Int
        get() = i("position", 0)
        set(v) = put("position", v)
    var dim: Int
        get() = i("dim", 35)
        set(v) = put("dim", v)
    var intervalIndex: Int
        get() = i("intervalIndex", 2)
        set(v) = put("intervalIndex", v)
    var source: Int
        get() = i("source", 0)
        set(v) = put("source", v)

    var categories: Set<String>
        get() = sp.getStringSet("cats", null)?.toSet()
            ?: setOf("F1", "Racing", "Supercars", "Engines", "Le Mans")
        set(v) = sp.edit().putStringSet("cats", v).apply()

    var localTree: String?
        get() = sp.getString("localTree", null)
        set(v) = sp.edit().putString("localTree", v).apply()

    val intervalSec: Int get() = INTERVALS.getOrElse(intervalIndex) { 30 }

    companion object {
        val INTERVALS = listOf(10, 15, 30, 60, 120, 300)
        val INTERVAL_LABELS = listOf("10s", "15s", "30s", "1 min", "2 min", "5 min")
    }
}
