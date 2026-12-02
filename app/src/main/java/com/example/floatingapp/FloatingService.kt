package com.example.floatingapp

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class FloatingService : Service() {

    companion object {
        @Volatile
        var running: Boolean = false
        const val ACTION_STOP = "STOP"
        const val ACTION_HIDE = "HIDE"
        const val ACTION_SHOW = "SHOW"
        const val ACTION_REFRESH = "REFRESH"
        const val ACTION_TIMER = "TIMER"
        const val ACTION_BROWSER = "BROWSER"
        const val ACTION_LOCK = "LOCK"
        const val ACTION_LOCATE = "LOCATE"
        private const val CHANNEL = "floating"
        private const val NOTIF_ID = 1
    }

    private enum class State { VISIBLE, EDGE, HIDDEN }

    private lateinit var wm: WindowManager
    private lateinit var store: Store
    private lateinit var bubbleLp: WindowManager.LayoutParams
    private var bubble: TextView? = null
    private var panel: KeyRoot? = null
    private var panelList: LinearLayout? = null
    private var web: KeyRoot? = null
    private var webView: WebView? = null

    private val handler = Handler(Looper.getMainLooper())
    private var state = State.VISIBLE
    private var edgeLeft = true
    private var slide: ValueAnimator? = null
    private var pendingTap = false
    private var lastPanelClose = 0L
    private var panelFolder = ""
    private var panelQuery = ""

    private var pFg = 0
    private var pSub = 0
    private var pChip = 0
    private var pAccent = 0
    private var pOnAccent = 0

    private var downX = 0f
    private var downY = 0f
    private var origX = 0
    private var origY = 0
    private var moved = false
    private var longFired = false

    private val dimRunnable = Runnable { dimNow() }
    private val locateEnd = Runnable { restoreAlpha() }
    private val tapRunnable = Runnable {
        pendingTap = false
        perform(store.tapAct)
    }
    private val longRunnable = Runnable {
        if (!moved && state == State.VISIBLE) {
            longFired = true
            bubble?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            perform(store.longAct)
        }
    }
    private val timerRunnable = Runnable {
        Toast.makeText(this, "Timer selesai, $APP_NAME dihentikan", Toast.LENGTH_SHORT).show()
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        D.density = resources.displayMetrics.density
        store = Store(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        createChannel()
        updateNotification()
        showBubble()
        restartTimer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_HIDE -> hideFully()
            ACTION_SHOW -> revealAny()
            ACTION_REFRESH -> {
                applyAppearance()
                updateNotification()
                if (panel != null) {
                    closePanel()
                    openPanel()
                }
            }
            ACTION_TIMER -> {
                restartTimer()
                updateNotification()
            }
            ACTION_BROWSER -> {
                revealAny()
                showWeb(store.browserHome)
            }
            ACTION_LOCK -> {
                store.lockLayout = !store.lockLayout
                Toast.makeText(
                    this,
                    if (store.lockLayout) "Posisi ikon dikunci" else "Posisi ikon dibuka",
                    Toast.LENGTH_SHORT
                ).show()
                updateNotification()
            }
            ACTION_LOCATE -> locate()
            else -> updateNotification()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        slide?.cancel()
        val b = bubble
        bubble = null
        if (b != null) {
            try {
                wm.removeView(b)
            } catch (e: Exception) {
            }
        }
        closePanel()
        closeWeb()
        store.timerEnd = 0L
        super.onDestroy()
    }

    // ---------- Util ----------

    private fun sizePx(): Int = dp(store.size)
    private fun baseAlpha(): Float = store.alpha / 100f
    private fun peek(): Int = dp(14)
    private fun ghostAlpha(): Float = store.ghostAlpha / 100f
    private fun restAlpha(): Float = if (state == State.HIDDEN) ghostAlpha() else baseAlpha()
    private fun layoutLocked(): Boolean = store.lockLayout || state == State.HIDDEN

    private fun screenW(): Int =
        if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds.width()
        else resources.displayMetrics.widthPixels

    private fun screenH(): Int =
        if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds.height()
        else resources.displayMetrics.heightPixels

    private fun lpFor(w: Int, h: Int, flags: Int): WindowManager.LayoutParams {
        val p = WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
        )
        p.gravity = Gravity.TOP or Gravity.START
        return p
    }

    // ---------- Notifikasi ----------

    private fun createChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, APP_NAME, NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun svc(action: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code,
        Intent(this, FloatingService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun updateNotification() {
        val open = PendingIntent.getActivity(
            this, 9, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        var text = when (state) {
            State.VISIBLE -> "Ikon tampil"
            State.EDGE -> "Ikon menyelinap di tepi layar"
            State.HIDDEN -> "Ikon tersamarkan (tetap bisa diketuk)"
        }
        if (store.lockLayout) text += " · posisi terkunci"
        if (store.timerMin > 0) text += " · timer ${store.timerMin} menit"
        val b = Notification.Builder(this, CHANNEL)
            .setContentTitle("$APP_NAME aktif")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(open)
            .setOngoing(true)
        if (state == State.VISIBLE) {
            b.addAction(android.R.drawable.ic_menu_view, "Sembunyikan", svc(ACTION_HIDE, 1))
        } else {
            b.addAction(android.R.drawable.ic_menu_view, "Tampilkan", svc(ACTION_SHOW, 2))
        }
        b.addAction(
            android.R.drawable.ic_menu_view,
            if (store.lockLayout) "Buka kunci" else "Kunci",
            svc(ACTION_LOCK, 4)
        )
        b.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Tutup", svc(ACTION_STOP, 3))
        startForeground(NOTIF_ID, b.build())
    }

    // ---------- Timer ----------

    private fun restartTimer() {
        handler.removeCallbacks(timerRunnable)
        val m = store.timerMin
        if (m > 0) {
            store.timerEnd = System.currentTimeMillis() + m * 60000L
            handler.postDelayed(timerRunnable, m * 60000L)
        } else {
            store.timerEnd = 0L
        }
    }

    // ---------- Bubble ----------

    private fun showBubble() {
        val size = sizePx()
        val v = TextView(this)
        styleBubble(v, store, size)
        bubbleLp = lpFor(
            size, size,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )
        bubbleLp.x = if (store.bubbleX >= 0) {
            store.bubbleX.coerceIn(0, maxOf(0, screenW() - size))
        } else {
            dp(2)
        }
        bubbleLp.y = if (store.bubbleY >= 0) {
            store.bubbleY.coerceIn(dp(24), maxOf(dp(24), screenH() - size - dp(48)))
        } else {
            screenH() / 3
        }
        v.setOnTouchListener { _, e -> onBubbleTouch(e) }
        wm.addView(v, bubbleLp)
        bubble = v
        if (store.hiddenMode) {
            state = State.HIDDEN
            v.alpha = ghostAlpha()
            updateNotification()
        }
        scheduleDim()
    }

    private fun update() {
        val v = bubble ?: return
        try {
            wm.updateViewLayout(v, bubbleLp)
        } catch (e: Exception) {
        }
    }

    private fun applyAppearance() {
        val v = bubble ?: return
        val size = sizePx()
        styleBubble(v, store, size)
        if (state == State.HIDDEN) v.alpha = ghostAlpha()
        bubbleLp.width = size
        bubbleLp.height = size
        if (state == State.EDGE) bubbleLp.x = edgeX()
        update()
        scheduleDim()
    }

    private fun onBubbleTouch(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                slide?.cancel()
                downX = e.rawX
                downY = e.rawY
                origX = bubbleLp.x
                origY = bubbleLp.y
                moved = false
                longFired = false
                dimOff()
                handler.postDelayed(longRunnable, 550)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downX
                val dy = e.rawY - downY
                if (!moved && (abs(dx) > dp(8) || abs(dy) > dp(8))) {
                    moved = true
                    handler.removeCallbacks(longRunnable)
                    if (layoutLocked()) {
                        Toast.makeText(
                            this,
                            if (store.lockLayout) "Posisi ikon dikunci" else "Ikon tersamarkan: posisi terkunci",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        if (panel != null) closePanel()
                        if (state == State.EDGE) {
                            state = State.VISIBLE
                            updateNotification()
                        }
                    }
                }
                if (moved && !layoutLocked()) {
                    bubbleLp.x = (origX + dx).toInt()
                    bubbleLp.y = (origY + dy).toInt()
                    update()
                }
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longRunnable)
                if (moved) {
                    if (!layoutLocked()) {
                        if (store.snap) snapToEdge() else clampBubble()
                    }
                    scheduleDim()
                } else if (!longFired) {
                    onTap()
                } else {
                    scheduleDim()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longRunnable)
                scheduleDim()
            }
        }
        return true
    }

    private fun onTap() {
        if (state == State.EDGE) {
            revealFromEdge()
            return
        }
        if (store.dblAct != Gest.NONE) {
            if (pendingTap) {
                handler.removeCallbacks(tapRunnable)
                pendingTap = false
                perform(store.dblAct)
            } else {
                pendingTap = true
                handler.postDelayed(tapRunnable, 260)
            }
        } else {
            perform(store.tapAct)
        }
        scheduleDim()
    }

    private fun perform(a: Int) {
        when (a) {
            Gest.PANEL -> {
                pulse()
                if (panel != null) {
                    closePanel()
                } else if (SystemClock.uptimeMillis() - lastPanelClose > 500) {
                    openPanel()
                }
            }
            Gest.EDGE -> hideToEdge()
            Gest.HIDE -> if (state == State.HIDDEN) revealAny() else hideFully()
            Gest.BROWSER -> {
                pulse()
                showWeb(store.browserHome)
            }
            Gest.FAV -> {
                pulse()
                launchFirstFavorite()
            }
        }
    }

    // ---------- Dim & animasi ----------

    private fun scheduleDim() {
        handler.removeCallbacks(dimRunnable)
        if (store.autoDim && panel == null && state == State.VISIBLE) {
            handler.postDelayed(dimRunnable, 3000)
        }
    }

    private fun dimNow() {
        val v = bubble ?: return
        if (state != State.VISIBLE) return
        v.animate().alpha(baseAlpha() * 0.3f).setDuration(300).start()
    }

    private fun dimOff() {
        handler.removeCallbacks(dimRunnable)
        val v = bubble ?: return
        v.animate().cancel()
        v.alpha = restAlpha()
    }

    private fun restoreAlpha() {
        val v = bubble ?: return
        v.animate().cancel()
        v.scaleX = 1f
        v.scaleY = 1f
        v.alpha = restAlpha()
        scheduleDim()
    }

    private fun locate() {
        val v = bubble ?: return
        if (state == State.EDGE) revealFromEdge()
        handler.removeCallbacks(dimRunnable)
        handler.removeCallbacks(locateEnd)
        v.animate().cancel()
        v.alpha = 1f
        locatePulse(v, 3)
        handler.postDelayed(locateEnd, 2600)
    }

    private fun locatePulse(v: View, times: Int) {
        if (times <= 0) return
        v.animate().scaleX(1.6f).scaleY(1.6f).setDuration(300).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(300).withEndAction {
                locatePulse(v, times - 1)
            }.start()
        }.start()
    }

    private fun pulse() {
        if (state == State.HIDDEN) return
        val v = bubble ?: return
        v.animate().cancel()
        v.alpha = baseAlpha()
        v.scaleX = 1f
        v.scaleY = 1f
        v.rotation = 0f
        when (store.anim) {
            1 -> v.animate().alpha(baseAlpha() * 0.3f).setDuration(110).withEndAction {
                v.animate().alpha(baseAlpha()).setDuration(170).start()
            }.start()
            2 -> v.animate().scaleX(0.7f).scaleY(0.7f).setDuration(100).withEndAction {
                v.animate().scaleX(1f).scaleY(1f).setDuration(220)
                    .setInterpolator(OvershootInterpolator()).start()
            }.start()
            3 -> v.animate().rotation(90f).setDuration(260).withEndAction {
                v.rotation = 0f
            }.start()
        }
    }

    private fun animateIn(v: View) {
        when (store.anim) {
            1 -> {
                v.alpha = 0f
                v.animate().alpha(1f).setDuration(180).start()
            }
            2 -> {
                v.alpha = 0f
                v.scaleX = 0.85f
                v.scaleY = 0.85f
                v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200)
                    .setInterpolator(OvershootInterpolator(1.1f)).start()
            }
            3 -> {
                v.alpha = 0f
                v.rotation = -8f
                v.animate().alpha(1f).rotation(0f).setDuration(220).start()
            }
        }
    }

    // ---------- Posisi: snap & tepi ----------

    private fun animateTo(tx: Int, ty: Int) {
        val v = bubble ?: return
        val sx = bubbleLp.x
        val sy = bubbleLp.y
        slide?.cancel()
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 220
        a.addUpdateListener {
            val f = it.animatedValue as Float
            bubbleLp.x = (sx + (tx - sx) * f).toInt()
            bubbleLp.y = (sy + (ty - sy) * f).toInt()
            try {
                wm.updateViewLayout(v, bubbleLp)
            } catch (e: Exception) {
            }
        }
        slide = a
        a.start()
    }

    private fun clampBubble() {
        val s = bubbleLp.width
        bubbleLp.x = bubbleLp.x.coerceIn(0, maxOf(0, screenW() - s))
        bubbleLp.y = bubbleLp.y.coerceIn(dp(24), maxOf(dp(24), screenH() - s - dp(48)))
        update()
        store.bubbleX = bubbleLp.x
        store.bubbleY = bubbleLp.y
    }

    private fun snapToEdge() {
        val s = bubbleLp.width
        edgeLeft = bubbleLp.x + s / 2 < screenW() / 2
        val tx = if (edgeLeft) dp(2) else screenW() - s - dp(2)
        val ty = bubbleLp.y.coerceIn(dp(24), maxOf(dp(24), screenH() - s - dp(48)))
        store.bubbleX = tx
        store.bubbleY = ty
        animateTo(tx, ty)
    }

    private fun edgeX(): Int =
        if (edgeLeft) -(bubbleLp.width - peek()) else screenW() - peek()

    private fun hideToEdge() {
        if (state != State.VISIBLE) return
        closePanel()
        edgeLeft = bubbleLp.x + bubbleLp.width / 2 < screenW() / 2
        state = State.EDGE
        handler.removeCallbacks(dimRunnable)
        animateTo(edgeX(), bubbleLp.y)
        updateNotification()
    }

    private fun revealFromEdge() {
        state = State.VISIBLE
        val tx = if (edgeLeft) dp(2) else screenW() - bubbleLp.width - dp(2)
        animateTo(tx, bubbleLp.y)
        updateNotification()
        scheduleDim()
    }

    private fun hideFully() {
        closePanel()
        slide?.cancel()
        handler.removeCallbacks(dimRunnable)
        handler.removeCallbacks(locateEnd)
        if (state == State.EDGE) {
            bubbleLp.x = if (edgeLeft) dp(2) else screenW() - bubbleLp.width - dp(2)
            update()
        }
        state = State.HIDDEN
        store.hiddenMode = true
        store.bubbleX = bubbleLp.x
        store.bubbleY = bubbleLp.y
        bubble?.let {
            it.visibility = View.VISIBLE
            it.animate().cancel()
            it.scaleX = 1f
            it.scaleY = 1f
            it.alpha = ghostAlpha()
        }
        updateNotification()
    }

    private fun revealAny() {
        when (state) {
            State.HIDDEN -> {
                state = State.VISIBLE
                store.hiddenMode = false
                updateNotification()
                locate()
            }
            State.EDGE -> revealFromEdge()
            State.VISIBLE -> {
            }
        }
    }

    // ---------- Panel shortcut ----------

    private fun openPanel() {
        if (panel != null) return
        val pl = Palette.of(this, store.themeMode)
        val custom = store.panelColor != 0
        val base = if (custom) store.panelColor else pl.surface
        pFg = if (custom) onColor(base) else pl.text
        pSub = withAlpha(pFg, 160)
        pChip = withAlpha(pFg, 30)
        pAccent = pl.accent
        pOnAccent = pl.onAccent
        panelQuery = ""

        val pad = dp(store.panelPad)
        val root = KeyRoot(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.background = rounded(
            withAlpha(base, store.panelAlpha * 255 / 100),
            dpf(store.panelCorner), withAlpha(pFg, 36), dp(1)
        )
        box.setPadding(pad, pad, pad, pad)

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val search = inputC(pChip, pFg, pSub, pAccent, "Cari shortcut", "")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c1: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c1: Int) {}
            override fun afterTextChanged(e: Editable?) {
                panelQuery = e?.toString()?.trim() ?: ""
                fillPanel()
            }
        })
        head.addView(search, lp(0, WRAP, 1f))
        val close = tv("✕", 16f, pFg)
        close.setPadding(dp(12), dp(8), dp(4), dp(8))
        close.setOnClickListener { closePanel() }
        head.addView(close)
        box.addView(head, lp(MATCH, WRAP, 0f, 0, 0, 0, dp(8)))

        val opts = ArrayList<String>()
        opts.add("Semua")
        if (store.shortcuts.any { it.fav }) opts.add("★ Favorit")
        opts.addAll(store.folders())
        if (opts.size > 1) {
            if (panelFolder.isNotEmpty() && !opts.contains(panelFolder)) panelFolder = ""
            val sel = if (panelFolder.isEmpty()) 0 else opts.indexOf(panelFolder)
            box.addView(
                chipRowC(opts, sel, pFg, pChip, pOnAccent, pAccent) { i ->
                    panelFolder = if (i == 0) "" else opts[i]
                    fillPanel()
                },
                lp(MATCH, WRAP, 0f, 0, 0, 0, dp(8))
            )
        } else {
            panelFolder = ""
        }

        val listBox = LinearLayout(this)
        listBox.orientation = LinearLayout.VERTICAL
        val sc = MaxHeightScroll(this, (screenH() * 0.5f).toInt())
        sc.isVerticalScrollBarEnabled = false
        sc.addView(listBox)
        box.addView(sc, lp(MATCH, WRAP))
        panelList = listBox

        val foot = LinearLayout(this)
        foot.orientation = LinearLayout.VERTICAL
        val footA = LinearLayout(this)
        footA.orientation = LinearLayout.HORIZONTAL
        footA.addView(footBtn("Browser") {
            closePanel()
            showWeb(store.browserHome)
        }, lp(0, WRAP, 1f, 0, 0, dp(6), 0))
        footA.addView(footBtn("Ke tepi") { hideToEdge() }, lp(0, WRAP, 1f))
        val footB = LinearLayout(this)
        footB.orientation = LinearLayout.HORIZONTAL
        footB.addView(footBtn(if (state == State.HIDDEN) "Tampilkan" else "Samarkan") {
            if (state == State.HIDDEN) {
                closePanel()
                revealAny()
            } else {
                hideFully()
            }
        }, lp(0, WRAP, 1f, 0, 0, dp(6), 0))
        footB.addView(footBtn(if (store.lockLayout) "Buka kunci" else "Kunci posisi") {
            store.lockLayout = !store.lockLayout
            closePanel()
            updateNotification()
            Toast.makeText(
                this,
                if (store.lockLayout) "Posisi ikon dikunci" else "Posisi ikon dibuka",
                Toast.LENGTH_SHORT
            ).show()
        }, lp(0, WRAP, 1f))
        foot.addView(footA, lp(MATCH, WRAP))
        foot.addView(footB, lp(MATCH, WRAP, 0f, 0, dp(6), 0, 0))
        box.addView(foot, lp(MATCH, WRAP, 0f, 0, dp(10), 0, 0))

        root.addView(box, FrameLayout.LayoutParams(MATCH, WRAP))
        fillPanel()

        val sw = screenW()
        val pw = if (store.panelMode == 0) {
            minOf(sw - dp(16), store.cols * dp(86) + 2 * pad)
        } else {
            minOf(sw - dp(16), dp(300))
        }
        val wlp = lpFor(
            pw, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        )
        root.measure(
            View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(screenH(), View.MeasureSpec.AT_MOST)
        )
        val mh = root.measuredHeight
        val bs = bubbleLp.width
        var x = if (bubbleLp.x + bs / 2 > sw / 2) bubbleLp.x - pw - dp(6) else bubbleLp.x + bs + dp(6)
        x = x.coerceIn(dp(4), maxOf(dp(4), sw - pw - dp(4)))
        wlp.x = x
        wlp.y = bubbleLp.y.coerceAtMost(screenH() - mh - dp(48)).coerceAtLeast(dp(24))
        wlp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        root.onOutside = { closePanel() }
        root.onBack = { closePanel() }
        wm.addView(root, wlp)
        panel = root
        animateIn(box)
        handler.removeCallbacks(dimRunnable)
    }

    private fun footBtn(label: String, onClick: () -> Unit): TextView {
        val t = tv(label, 12f, pFg, true)
        t.gravity = Gravity.CENTER
        t.setPadding(dp(6), dp(9), dp(6), dp(9))
        t.background = rounded(pChip, dpf(12))
        t.setOnClickListener { onClick() }
        return t
    }

    private fun closePanel() {
        val r = panel
        if (r != null) {
            try {
                wm.removeView(r)
            } catch (e: Exception) {
            }
            lastPanelClose = SystemClock.uptimeMillis()
        }
        panel = null
        panelList = null
        if (bubble != null) scheduleDim()
    }

    private fun fillPanel() {
        val list = panelList ?: return
        list.removeAllViews()
        var items = store.shortcuts
        if (panelFolder == "★ Favorit") {
            items = items.filter { it.fav }
        } else if (panelFolder.isNotEmpty()) {
            items = items.filter { it.folder == panelFolder }
        }
        if (panelQuery.isNotEmpty()) {
            items = items.filter {
                it.name.contains(panelQuery, true) || it.folder.contains(panelQuery, true)
            }
        }
        if (panelFolder.isEmpty()) items = items.sortedByDescending { it.fav }
        if (items.isEmpty()) {
            val t = tv("Tidak ada shortcut", 13f, pSub)
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(20), 0, dp(20))
            list.addView(t, lp(MATCH, WRAP))
            return
        }
        when (store.panelMode) {
            1 -> for (sc in items) list.addView(listRow(sc), lp(MATCH, WRAP))
            2 -> addGrid(list, items, 2, true)
            else -> addGrid(list, items, store.cols, false)
        }
    }

    private fun addGrid(list: LinearLayout, items: List<Shortcut>, cols: Int, compact: Boolean) {
        var i = 0
        while (i < items.size) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (j in 0 until cols) {
                if (i + j < items.size) {
                    val sc = items[i + j]
                    row.addView(if (compact) compactCell(sc) else gridCell(sc), lp(0, WRAP, 1f))
                } else {
                    row.addView(View(this), lp(0, 1, 1f))
                }
            }
            list.addView(row, lp(MATCH, WRAP))
            i += cols
        }
    }

    private fun gridCell(sc: Shortcut): View {
        val cell = LinearLayout(this)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        cell.setPadding(dp(4), dp(8), dp(4), dp(8))
        cell.background = rippleRounded(0, dpf(12), pChip)
        cell.addView(shortcutIcon(sc), lp(dp(46), dp(46)))
        val label = tv(if (sc.fav) "★ ${sc.name}" else sc.name, 11f, pFg)
        label.gravity = Gravity.CENTER
        label.maxLines = 2
        label.ellipsize = TextUtils.TruncateAt.END
        cell.addView(label, lp(MATCH, WRAP, 0f, 0, dp(4), 0, 0))
        cell.setOnClickListener { launch(sc) }
        cell.setOnLongClickListener {
            toggleFav(sc)
            true
        }
        return cell
    }

    private fun listRow(sc: Shortcut): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(6), dp(8), dp(6), dp(8))
        row.background = rippleRounded(0, dpf(12), pChip)
        row.addView(shortcutIcon(sc), lp(dp(38), dp(38)))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(tv(sc.name, 14f, pFg, true))
        if (sc.folder.isNotBlank()) col.addView(tv(sc.folder, 11f, pSub))
        row.addView(col, lp(0, WRAP, 1f, dp(12), 0, dp(6), 0))
        if (sc.fav) row.addView(tv("★", 16f, c(0xFFFFC107)))
        row.setOnClickListener { launch(sc) }
        row.setOnLongClickListener {
            toggleFav(sc)
            true
        }
        return row
    }

    private fun compactCell(sc: Shortcut): View {
        val cell = LinearLayout(this)
        cell.orientation = LinearLayout.HORIZONTAL
        cell.gravity = Gravity.CENTER_VERTICAL
        cell.setPadding(dp(6), dp(6), dp(6), dp(6))
        cell.background = rippleRounded(0, dpf(10), pChip)
        cell.addView(shortcutIcon(sc), lp(dp(26), dp(26)))
        val label = tv(if (sc.fav) "★ ${sc.name}" else sc.name, 12f, pFg)
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        cell.addView(label, lp(0, WRAP, 1f, dp(8), 0, 0, 0))
        cell.setOnClickListener { launch(sc) }
        cell.setOnLongClickListener {
            toggleFav(sc)
            true
        }
        return cell
    }

    private fun toggleFav(sc: Shortcut) {
        store.shortcuts = store.shortcuts.map { if (it.id == sc.id) it.copy(fav = !it.fav) else it }
        fillPanel()
    }

    private fun launch(sc: Shortcut) {
        store.launches = store.launches + 1
        closePanel()
        if (sc.type == "url") {
            showWeb(sc.target)
        } else {
            val i = packageManager.getLaunchIntentForPackage(sc.target)
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            } else {
                Toast.makeText(this, "Aplikasi tidak ditemukan", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun launchFirstFavorite() {
        val fav = store.shortcuts.firstOrNull { it.fav }
        if (fav != null) {
            launch(fav)
        } else {
            Toast.makeText(this, "Belum ada shortcut favorit", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- Mini browser ----------

    private fun resolveUrl(input: String): String {
        val t = input.trim()
        if (t.isEmpty()) return store.browserHome
        if (t.startsWith("http://") || t.startsWith("https://")) return t
        if (!t.contains(" ") && t.contains(".")) return "https://$t"
        val q = Uri.encode(t)
        return when (store.engine) {
            1 -> "https://duckduckgo.com/?q=$q"
            2 -> "https://www.bing.com/search?q=$q"
            else -> "https://www.google.com/search?q=$q"
        }
    }

    @Suppress("DEPRECATION")
    private fun applyWebDark(wv: WebView) {
        if (!store.browserDark) return
        if (Build.VERSION.SDK_INT >= 33) {
            wv.settings.isAlgorithmicDarkeningAllowed = true
        } else if (Build.VERSION.SDK_INT >= 29) {
            wv.settings.forceDark = WebSettings.FORCE_DARK_ON
        }
    }

    private fun webBtn(label: String, color: Int, onClick: () -> Unit): TextView {
        val t = tv(label, 17f, color, true)
        t.setPadding(dp(11), dp(6), dp(11), dp(6))
        t.setOnClickListener { onClick() }
        return t
    }

    private fun showWeb(url: String) {
        val existing = webView
        if (web != null && existing != null) {
            existing.loadUrl(resolveUrl(url))
            return
        }
        val pl = Palette.of(this, store.themeMode)
        val wv = WebView(this)
        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        applyWebDark(wv)

        val title = tv("Mini Browser", 12f, pl.sub, true)
        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(dp(14), dp(6), dp(4), dp(2))
        header.addView(title, lp(0, WRAP, 1f))
        header.addView(webBtn("◀", pl.text) { if (wv.canGoBack()) wv.goBack() })
        header.addView(webBtn("▶", pl.text) { if (wv.canGoForward()) wv.goForward() })
        header.addView(webBtn("↻", pl.text) { wv.reload() })
        header.addView(webBtn("✕", pl.danger) { closeWeb() })

        val urlBox = inputC(pl.surface2, pl.text, pl.sub, pl.accent, "Cari atau ketik alamat", "")
        urlBox.imeOptions = EditorInfo.IME_ACTION_GO
        urlBox.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                wv.loadUrl(resolveUrl(v.text.toString()))
                wv.requestFocus()
                true
            } else {
                false
            }
        }

        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progress.max = 100
        progress.progressTintList = ColorStateList.valueOf(pl.accent)

        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, u: String?, favicon: Bitmap?) {
                if (!urlBox.hasFocus() && u != null) urlBox.setText(u)
            }
        }
        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.INVISIBLE
            }

            override fun onReceivedTitle(view: WebView?, t: String?) {
                if (!t.isNullOrEmpty()) title.text = t
            }
        }

        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.background = rounded(pl.surface, dpf(18), pl.divider, dp(1))
        container.clipToOutline = true
        container.outlineProvider = ViewOutlineProvider.BACKGROUND
        container.addView(header, lp(MATCH, WRAP))
        container.addView(urlBox, lp(MATCH, WRAP, 0f, dp(12), 0, dp(12), dp(6)))
        container.addView(progress, lp(MATCH, dp(3)))
        container.addView(wv, lp(MATCH, 0, 1f))

        val root = KeyRoot(this)
        root.addView(container, FrameLayout.LayoutParams(MATCH, MATCH))
        val w = (screenW() * 0.94f).toInt()
        val h = (screenH() * store.browserH / 100f).toInt()
        val wlp = lpFor(w, h, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        wlp.x = (screenW() - w) / 2
        wlp.y = dp(80)
        wlp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE

        var wx = 0
        var wy = 0
        var tx = 0f
        var ty = 0f
        header.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    wx = wlp.x
                    wy = wlp.y
                    tx = e.rawX
                    ty = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    wlp.x = wx + (e.rawX - tx).toInt()
                    wlp.y = wy + (e.rawY - ty).toInt()
                    try {
                        wm.updateViewLayout(root, wlp)
                    } catch (ex: Exception) {
                    }
                }
            }
            true
        }
        root.onBack = {
            if (wv.canGoBack()) wv.goBack() else closeWeb()
        }

        wm.addView(root, wlp)
        web = root
        webView = wv
        wv.loadUrl(resolveUrl(url))
    }

    private fun closeWeb() {
        val r = web
        if (r != null) {
            try {
                wm.removeView(r)
            } catch (e: Exception) {
            }
        }
        val wv = webView
        if (wv != null) {
            wv.stopLoading()
            wv.destroy()
        }
        web = null
        webView = null
    }
}
