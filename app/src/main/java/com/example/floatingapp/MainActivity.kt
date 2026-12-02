package com.example.floatingapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.WindowCompat

class MainActivity : AppCompatActivity() {

    lateinit var store: Store
    lateinit var pal: Palette

    private lateinit var content: FrameLayout
    private lateinit var titleView: TextView
    private var tab = 0
    private var scroll: ScrollView? = null
    private var page: Page? = null
    private val navPills = ArrayList<LinearLayout>()
    private val navIcons = ArrayList<NavIcon>()
    private val navLabels = ArrayList<TextView>()
    private val ticker = Handler(Looper.getMainLooper())
    var pendingStart = false

    private val tabTitles = listOf("Home", "Shortcuts", "Appearance", "Mini Browser", "Settings", "About")
    private val tabLabels = listOf("Home", "Shortcuts", "Appearance", "Browser", "Settings", "About")

    private val tickRunnable = object : Runnable {
        override fun run() {
            page?.tick()
            ticker.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        store = Store(this)
        D.density = resources.displayMetrics.density
        AppCompatDelegate.setDefaultNightMode(
            when (store.themeMode) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO
                2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
        super.onCreate(savedInstanceState)
        pal = Palette.of(this, store.themeMode)
        tab = savedInstanceState?.getInt("tab", 0) ?: 0

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        window.setBackgroundDrawable(ColorDrawable(pal.bg))
        window.statusBarColor = pal.bg
        window.navigationBarColor = pal.nav
        val ic = WindowCompat.getInsetsController(window, window.decorView)
        ic.isAppearanceLightStatusBars = !pal.dark
        ic.isAppearanceLightNavigationBars = !pal.dark

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(pal.bg)

        val top = hbox()
        top.setPadding(dp(20), dp(14), dp(20), dp(8))
        titleView = tv("", 24f, pal.text, true)
        top.addView(titleView, lp(0, WRAP, 1f))
        root.addView(top, lp(MATCH, WRAP))

        content = FrameLayout(this)
        root.addView(content, lp(MATCH, 0, 1f))
        root.addView(buildNav(), lp(MATCH, WRAP))
        setContentView(root)

        showTab(tab)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
    }

    override fun onResume() {
        super.onResume()
        if (pendingStart && Settings.canDrawOverlays(this)) {
            pendingStart = false
            startFloating()
        }
        rebuild(true)
        ticker.removeCallbacks(tickRunnable)
        ticker.postDelayed(tickRunnable, 1000)
    }

    override fun onPause() {
        super.onPause()
        ticker.removeCallbacks(tickRunnable)
    }

    private fun buildNav(): LinearLayout {
        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.setBackgroundColor(pal.nav)
        nav.setPadding(dp(4), dp(8), dp(4), dp(8))
        for (i in 0 until 6) {
            val item = vbox()
            item.gravity = Gravity.CENTER_HORIZONTAL
            val pill = LinearLayout(this)
            pill.gravity = Gravity.CENTER
            val icon = NavIcon(i, pal.sub)
            val iv = ImageView(this)
            iv.setImageDrawable(icon)
            pill.addView(iv, lp(dp(22), dp(22)))
            item.addView(pill, lp(dp(52), dp(30)))
            val label = tv(tabLabels[i], 10f, pal.sub, true)
            label.gravity = Gravity.CENTER
            label.maxLines = 1
            item.addView(label, lp(WRAP, WRAP, 0f, 0, dp(2), 0, 0))
            item.isClickable = true
            item.setOnClickListener { showTab(i) }
            nav.addView(item, lp(0, WRAP, 1f))
            navPills.add(pill)
            navIcons.add(icon)
            navLabels.add(label)
        }
        return nav
    }

    private fun updateNav() {
        for (i in 0 until 6) {
            val on = i == tab
            navIcons[i].color = if (on) pal.accent else pal.sub
            navIcons[i].invalidateSelf()
            navLabels[i].setTextColor(if (on) pal.accent else pal.sub)
            navPills[i].background = if (on) rounded(withAlpha(pal.accent, 40), dpf(15)) else null
        }
    }

    fun showTab(i: Int) {
        tab = i
        titleView.text = tabTitles[i]
        updateNav()
        rebuild(false)
    }

    fun rebuild(keepScroll: Boolean = true) {
        val old = scroll?.scrollY ?: 0
        content.removeAllViews()
        val pg: Page = when (tab) {
            0 -> HomePage(this)
            1 -> ShortcutsPage(this)
            2 -> AppearancePage(this)
            3 -> BrowserPage(this)
            4 -> SettingsPage(this)
            else -> AboutPage(this)
        }
        val body = pg.build()
        body.setPadding(dp(16), dp(4), dp(16), dp(24))
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        sv.addView(body)
        content.addView(sv, FrameLayout.LayoutParams(MATCH, MATCH))
        scroll = sv
        page = pg
        if (keepScroll) sv.post { sv.scrollTo(0, old) }
    }

    // ---------- Aksi ke service ----------

    fun notifyService(action: String) {
        if (FloatingService.running) {
            val i = Intent(this, FloatingService::class.java)
            i.action = action
            startService(i)
        }
    }

    fun startFloating(action: String? = null) {
        if (!Settings.canDrawOverlays(this)) {
            pendingStart = true
            toast("Izinkan 'Tampilkan di atas aplikasi lain' lalu kembali ke sini")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val i = Intent(this, FloatingService::class.java)
        if (action != null) i.action = action
        startForegroundService(i)
        moveTaskToBack(true)
    }

    fun stopFloating() {
        val i = Intent(this, FloatingService::class.java)
        i.action = FloatingService.ACTION_STOP
        startService(i)
    }

    fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    // ---------- Backup ----------

    fun exportBackup() {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/json"
        i.putExtra(Intent.EXTRA_TITLE, "floatingapp-backup.json")
        startActivityForResult(i, REQ_EXPORT)
    }

    fun importBackup() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        startActivityForResult(i, REQ_IMPORT)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == REQ_EXPORT) {
            try {
                val out = contentResolver.openOutputStream(uri)
                if (out != null) {
                    out.use { it.write(store.exportJson().toByteArray(Charsets.UTF_8)) }
                    toast("Backup tersimpan")
                }
            } catch (e: Exception) {
                toast("Gagal menyimpan backup")
            }
        } else if (requestCode == REQ_IMPORT) {
            try {
                val input = contentResolver.openInputStream(uri)
                val text = input?.use { String(it.readBytes(), Charsets.UTF_8) } ?: ""
                if (store.importJson(text)) {
                    toast("Backup dipulihkan")
                    notifyService(FloatingService.ACTION_REFRESH)
                    AppCompatDelegate.setDefaultNightMode(
                        when (store.themeMode) {
                            1 -> AppCompatDelegate.MODE_NIGHT_NO
                            2 -> AppCompatDelegate.MODE_NIGHT_YES
                            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                        }
                    )
                    rebuild(true)
                } else {
                    toast("File backup tidak valid")
                }
            } catch (e: Exception) {
                toast("Gagal membaca backup")
            }
        }
    }

    fun applyThemeMode() {
        AppCompatDelegate.setDefaultNightMode(
            when (store.themeMode) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO
                2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
        notifyService(FloatingService.ACTION_REFRESH)
    }

    companion object {
        const val REQ_EXPORT = 101
        const val REQ_IMPORT = 102
    }
}
