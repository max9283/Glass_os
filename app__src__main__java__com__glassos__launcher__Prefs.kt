package com.glassos.launcher

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("glassos", Context.MODE_PRIVATE)

    private fun str(k: String, d: String): String = sp.getString(k, d) ?: d
    private fun int(k: String, d: Int): Int = sp.getInt(k, d)
    private fun bool(k: String, d: Boolean): Boolean = sp.getBoolean(k, d)

    private fun put(k: String, v: Any) {
        val e = sp.edit()
        when (v) {
            is String -> e.putString(k, v)
            is Int -> e.putInt(k, v)
            is Boolean -> e.putBoolean(k, v)
        }
        e.apply()
    }

    private fun getList(k: String): MutableList<String> {
        val s = str(k, "")
        return if (s.isEmpty()) mutableListOf() else s.split("\n").toMutableList()
    }

    private fun setList(k: String, l: List<String>) = put(k, l.joinToString("\n"))

    fun clear() {
        sp.edit().clear().apply()
    }

    // ---- look ----
    var wallpaper: String
        get() = str("wallpaper", "aurora")
        set(v) = put("wallpaper", v)

    var dim: Int
        get() = int("dim", 10)
        set(v) = put("dim", v)

    var iconPack: String
        get() = str("iconPack", "glass")
        set(v) = put("iconPack", v)

    var iconScale: Int
        get() = int("iconScale", 100)
        set(v) = put("iconScale", v)

    var columns: Int
        get() = int("columns", 4)
        set(v) = put("columns", v)

    var labels: Boolean
        get() = bool("labels", true)
        set(v) = put("labels", v)

    // glass: 0 frosted, 1 dark, 2 tinted
    var glassMode: Int
        get() = int("glassMode", 0)
        set(v) = put("glassMode", v)

    var blur: Int
        get() = int("blur", 60)
        set(v) = put("blur", v)

    var tint: Int
        get() = int("tint", 35)
        set(v) = put("tint", v)

    var corner: Int
        get() = int("corner", 100)
        set(v) = put("corner", v)

    var accent: Int
        get() = int("accent", 0xFF6FD3FF.toInt())
        set(v) = put("accent", v)

    // ---- home ----
    var clockStyle: Int
        get() = int("clockStyle", 0)
        set(v) = put("clockStyle", v)

    var clock24: Boolean
        get() = bool("clock24", true)
        set(v) = put("clock24", v)

    var showClock: Boolean
        get() = bool("showClock", true)
        set(v) = put("showClock", v)

    var showGreeting: Boolean
        get() = bool("showGreeting", true)
        set(v) = put("showGreeting", v)

    var showStats: Boolean
        get() = bool("showStats", true)
        set(v) = put("showStats", v)

    var showNotes: Boolean
        get() = bool("showNotes", true)
        set(v) = put("showNotes", v)

    var showPinned: Boolean
        get() = bool("showPinned", true)
        set(v) = put("showPinned", v)

    var showSearch: Boolean
        get() = bool("showSearch", true)
        set(v) = put("showSearch", v)

    var haptics: Boolean
        get() = bool("haptics", true)
        set(v) = put("haptics", v)

    var notes: String
        get() = str("notes", "")
        set(v) = put("notes", v)

    var dockInit: Boolean
        get() = bool("dockInit", false)
        set(v) = put("dockInit", v)

    var dock: MutableList<String>
        get() = getList("dock")
        set(v) = setList("dock", v)

    var pinned: MutableList<String>
        get() = getList("pinned")
        set(v) = setList("pinned", v)

    var hidden: MutableList<String>
        get() = getList("hidden")
        set(v) = setList("hidden", v)
}
