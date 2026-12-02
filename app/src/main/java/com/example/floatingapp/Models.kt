package com.example.floatingapp

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Ubah nama pengembang di sini (tampil di menu About). */
const val DEVELOPER = "Nama Pengembang"

/** Nama aplikasi yang tampil di dalam aplikasi. */
const val APP_NAME = "𝕱𝖆"

object Gest {
    const val PANEL = 0
    const val EDGE = 1
    const val HIDE = 2
    const val BROWSER = 3
    const val FAV = 4
    const val NONE = 5
    val labels = listOf(
        "Buka panel shortcut",
        "Sembunyi ke tepi",
        "Samarkan ikon (tetap bisa diketuk)",
        "Buka mini browser",
        "Buka shortcut favorit pertama",
        "Tidak ada aksi"
    )
}

object Opt {
    val shapes = listOf("Lingkaran", "Kotak bulat", "Kotak", "Daun")
    val anims = listOf("Tidak ada", "Fade", "Scale", "Rotasi")
    val styles = listOf("Solid", "Outline")
    val panelModes = listOf("Grid", "List", "Compact")
    val cols = listOf("2 kolom", "3 kolom", "4 kolom")
    val themes = listOf("Ikuti sistem", "Terang", "Gelap")
    val timerValues = listOf(0, 15, 30, 60, 120)
    val timerLabels = listOf("Mati", "15 menit", "30 menit", "1 jam", "2 jam")
    val engines = listOf("Google", "DuckDuckGo", "Bing")
    val icons = listOf("▶", "●", "★", "✦", "☰", "+", "⌂", "Kosong")
    val bubbleColors = intArrayOf(
        c(0xFFE53935), c(0xFFFB8C00), c(0xFFFDD835), c(0xFF43A047),
        c(0xFF00E5FF), c(0xFF1E88E5), c(0xFF5E35B1), c(0xFFD81B60),
        c(0xFF546E7A), c(0xFF9E9E9E), c(0xFFFFFFFF), c(0xFF212121)
    )
    val panelColors = intArrayOf(
        c(0xFF1B1F27), c(0xFF0D47A1), c(0xFF004D40), c(0xFF4A148C),
        c(0xFFB71C1C), c(0xFFFFFFFF), c(0xFFF1F3F6)
    )
}

data class Shortcut(
    val id: Long,
    val name: String,
    val type: String,
    val target: String,
    val fav: Boolean = false,
    val folder: String = ""
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        o.put("type", type)
        o.put("target", target)
        o.put("fav", fav)
        o.put("folder", folder)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): Shortcut {
            return Shortcut(
                o.optLong("id", System.nanoTime()),
                o.optString("name", ""),
                o.optString("type", "url"),
                o.optString("target", ""),
                o.optBoolean("fav", false),
                o.optString("folder", "")
            )
        }
    }
}

class Store(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("floating_v2", Context.MODE_PRIVATE)

    private inner class IntPref(val key: String, val def: Int) : ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Int = sp.getInt(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            sp.edit().putInt(key, value).apply()
        }
    }

    private inner class LongPref(val key: String, val def: Long) : ReadWriteProperty<Any?, Long> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Long = sp.getLong(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Long) {
            sp.edit().putLong(key, value).apply()
        }
    }

    private inner class BoolPref(val key: String, val def: Boolean) : ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = sp.getBoolean(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
            sp.edit().putBoolean(key, value).apply()
        }
    }

    private inner class StrPref(val key: String, val def: String) : ReadWriteProperty<Any?, String> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): String = sp.getString(key, def) ?: def
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
            sp.edit().putString(key, value).apply()
        }
    }

    // Bubble
    var preset: String by StrPref("preset", "Classic")
    var shape: Int by IntPref("shape", 0)
    var color: Int by IntPref("color", c(0xFFE53935))
    var bstyle: Int by IntPref("bstyle", 0)
    var icon: String by StrPref("icon", "▶")
    var alpha: Int by IntPref("alpha", 100)
    var size: Int by IntPref("size", 56)
    var anim: Int by IntPref("anim", 0)

    // Perilaku
    var autoDim: Boolean by BoolPref("autodim", false)
    var snap: Boolean by BoolPref("snap", true)
    var tapAct: Int by IntPref("tap_act", Gest.PANEL)
    var dblAct: Int by IntPref("dbl_act", Gest.NONE)
    var longAct: Int by IntPref("long_act", Gest.EDGE)
    var timerMin: Int by IntPref("timer_min", 0)
    var timerEnd: Long by LongPref("timer_end", 0L)

    // Panel
    var panelMode: Int by IntPref("panel_mode", 0)
    var cols: Int by IntPref("cols", 3)
    var panelColor: Int by IntPref("panel_color", 0)
    var panelCorner: Int by IntPref("panel_corner", 20)
    var panelPad: Int by IntPref("panel_pad", 12)
    var panelAlpha: Int by IntPref("panel_alpha", 100)

    // Aplikasi & browser
    var themeMode: Int by IntPref("theme_mode", 2)
    var launches: Int by IntPref("launches", 0)
    var browserHome: String by StrPref("browser_home", "https://www.google.com")
    var engine: Int by IntPref("engine", 0)
    var browserH: Int by IntPref("browser_h", 60)
    var browserDark: Boolean by BoolPref("browser_dark", false)

    // Kunci tata letak & mode tersembunyi
    var lockLayout: Boolean by BoolPref("lock_layout", false)
    var hiddenMode: Boolean by BoolPref("hidden_mode", false)
    var ghostAlpha: Int by IntPref("ghost_alpha", 8)
    var bubbleX: Int by IntPref("bubble_x", -1)
    var bubbleY: Int by IntPref("bubble_y", -1)

    fun newId(): Long = System.nanoTime()

    var shortcuts: List<Shortcut>
        get() {
            val raw = sp.getString("shortcuts_json", null)
            if (raw != null) {
                try {
                    val arr = JSONArray(raw)
                    val out = ArrayList<Shortcut>()
                    for (i in 0 until arr.length()) {
                        out.add(Shortcut.fromJson(arr.getJSONObject(i)))
                    }
                    return out
                } catch (e: Exception) {
                }
            }
            val migrated = migrateOld()
            shortcuts = migrated
            return migrated
        }
        set(v) {
            val arr = JSONArray()
            for (s in v) arr.put(s.toJson())
            sp.edit().putString("shortcuts_json", arr.toString()).apply()
        }

    fun folders(): List<String> {
        val out = ArrayList<String>()
        for (s in shortcuts) {
            if (s.folder.isNotBlank() && !out.contains(s.folder)) out.add(s.folder)
        }
        return out
    }

    private fun migrateOld(): List<Shortcut> {
        val t = System.currentTimeMillis()
        val old = sp.getString("shortcuts", null)
        if (old != null) {
            val out = ArrayList<Shortcut>()
            var i = 0L
            for (line in old.lines()) {
                val parts = line.split("|")
                if (parts.size >= 3 && parts[0].isNotBlank()) {
                    out.add(Shortcut(t + i, parts[0].trim(), parts[1].trim(), parts[2].trim()))
                    i++
                }
            }
            if (out.isNotEmpty()) return out
        }
        return listOf(
            Shortcut(t, "Google", "url", "https://www.google.com", true, "Browser"),
            Shortcut(t + 1, "YouTube", "app", "com.google.android.youtube", true, "Video"),
            Shortcut(t + 2, "YouTube Web", "url", "https://m.youtube.com", false, "Video"),
            Shortcut(t + 3, "Chrome", "app", "com.android.chrome", false, "Browser")
        )
    }

    fun resetAll() {
        sp.edit().clear().apply()
    }

    fun exportJson(): String {
        val o = JSONObject()
        o.put("app", "FloatingApp")
        o.put("version", 2)
        o.put("preset", preset)
        o.put("shape", shape)
        o.put("color", color)
        o.put("bstyle", bstyle)
        o.put("icon", icon)
        o.put("alpha", alpha)
        o.put("size", size)
        o.put("anim", anim)
        o.put("autoDim", autoDim)
        o.put("snap", snap)
        o.put("tapAct", tapAct)
        o.put("dblAct", dblAct)
        o.put("longAct", longAct)
        o.put("timerMin", timerMin)
        o.put("panelMode", panelMode)
        o.put("cols", cols)
        o.put("panelColor", panelColor)
        o.put("panelCorner", panelCorner)
        o.put("panelPad", panelPad)
        o.put("panelAlpha", panelAlpha)
        o.put("themeMode", themeMode)
        o.put("browserHome", browserHome)
        o.put("engine", engine)
        o.put("browserH", browserH)
        o.put("browserDark", browserDark)
        o.put("lockLayout", lockLayout)
        o.put("ghostAlpha", ghostAlpha)
        val arr = JSONArray()
        for (s in shortcuts) arr.put(s.toJson())
        o.put("shortcuts", arr)
        return o.toString(2)
    }

    fun importJson(text: String): Boolean {
        try {
            val o = JSONObject(text)
            if (o.optString("app") != "FloatingApp") return false
            preset = o.optString("preset", preset)
            shape = o.optInt("shape", shape).coerceIn(0, 3)
            color = o.optInt("color", color)
            bstyle = o.optInt("bstyle", bstyle).coerceIn(0, 1)
            icon = o.optString("icon", icon)
            alpha = o.optInt("alpha", alpha).coerceIn(10, 100)
            size = o.optInt("size", size).coerceIn(28, 96)
            anim = o.optInt("anim", anim).coerceIn(0, 3)
            autoDim = o.optBoolean("autoDim", autoDim)
            snap = o.optBoolean("snap", snap)
            tapAct = o.optInt("tapAct", tapAct).coerceIn(0, 5)
            dblAct = o.optInt("dblAct", dblAct).coerceIn(0, 5)
            longAct = o.optInt("longAct", longAct).coerceIn(0, 5)
            timerMin = o.optInt("timerMin", timerMin)
            panelMode = o.optInt("panelMode", panelMode).coerceIn(0, 2)
            cols = o.optInt("cols", cols).coerceIn(2, 4)
            panelColor = o.optInt("panelColor", panelColor)
            panelCorner = o.optInt("panelCorner", panelCorner).coerceIn(0, 32)
            panelPad = o.optInt("panelPad", panelPad).coerceIn(4, 24)
            panelAlpha = o.optInt("panelAlpha", panelAlpha).coerceIn(40, 100)
            themeMode = o.optInt("themeMode", themeMode).coerceIn(0, 2)
            browserHome = o.optString("browserHome", browserHome)
            engine = o.optInt("engine", engine).coerceIn(0, 2)
            browserH = o.optInt("browserH", browserH).coerceIn(40, 90)
            browserDark = o.optBoolean("browserDark", browserDark)
            lockLayout = o.optBoolean("lockLayout", lockLayout)
            ghostAlpha = o.optInt("ghostAlpha", ghostAlpha).coerceIn(2, 30)
            val arr = o.optJSONArray("shortcuts")
            if (arr != null) {
                val out = ArrayList<Shortcut>()
                for (i in 0 until arr.length()) out.add(Shortcut.fromJson(arr.getJSONObject(i)))
                shortcuts = out
            }
            return true
        } catch (e: Exception) {
            return false
        }
    }
}

object Presets {
    val names = listOf("Classic", "Minimal", "Neon", "Stealth")

    fun apply(s: Store, name: String) {
        s.preset = name
        when (name) {
            "Minimal" -> {
                s.shape = 1; s.color = c(0xFF546E7A); s.bstyle = 0; s.icon = "●"
                s.alpha = 85; s.size = 44; s.anim = 1; s.autoDim = false
            }
            "Neon" -> {
                s.shape = 0; s.color = c(0xFF00E5FF); s.bstyle = 1; s.icon = "✦"
                s.alpha = 100; s.size = 56; s.anim = 2; s.autoDim = false
            }
            "Stealth" -> {
                s.shape = 0; s.color = c(0xFF9E9E9E); s.bstyle = 1; s.icon = ""
                s.alpha = 40; s.size = 40; s.anim = 1; s.autoDim = true
            }
            else -> {
                s.shape = 0; s.color = c(0xFFE53935); s.bstyle = 0; s.icon = "▶"
                s.alpha = 100; s.size = 56; s.anim = 0; s.autoDim = false
            }
        }
    }
}
