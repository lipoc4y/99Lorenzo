package com.example.floatingapp

import android.content.ContextWrapper
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

abstract class Page(val act: MainActivity) : ContextWrapper(act) {
    val s: Store get() = act.store
    val p: Palette get() = act.pal
    abstract fun build(): LinearLayout
    open fun tick() {}

    protected fun pushService() {
        act.notifyService(FloatingService.ACTION_REFRESH)
    }

    protected fun watch(e: android.widget.EditText, onText: (String) -> Unit) {
        e.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(t: Editable?) {
                onText(t?.toString() ?: "")
            }
        })
    }
}

// =====================================================================
// HOME
// =====================================================================
class HomePage(act: MainActivity) : Page(act) {
    private var statusTv: TextView? = null
    private var mainBtn: TextView? = null
    private var timerTv: TextView? = null

    override fun build(): LinearLayout {
        val root = vbox()

        // Hero
        val hero = card(p)
        val top = hbox()
        val holder = FrameLayout(this)
        holder.background = rounded(p.surface2, dpf(20))
        val px = dp(minOf(s.size, 64))
        val bubble = TextView(this)
        styleBubble(bubble, s, px)
        holder.addView(bubble, FrameLayout.LayoutParams(px, px, Gravity.CENTER))
        top.addView(holder, lp(dp(92), dp(92)))
        val info = vbox()
        info.addView(tv(APP_NAME, 22f, p.text, true))
        val st = tv("", 14f, p.sub, true)
        statusTv = st
        info.addView(st, lp(MATCH, WRAP, 0f, 0, dp(2), 0, dp(2)))
        info.addView(tv("Preset ${s.preset} · Panel ${Opt.panelModes[s.panelMode]}", 12f, p.sub))
        top.addView(info, lp(0, WRAP, 1f, dp(16), 0, 0, 0))
        hero.addView(top)

        val b = tv("", 15f, p.onAccent, true)
        b.gravity = Gravity.CENTER
        b.setPadding(dp(16), dp(14), dp(16), dp(14))
        b.isClickable = true
        b.setOnClickListener {
            if (FloatingService.running) {
                act.stopFloating()
                act.toast("Ikon melayang dihentikan")
                b.postDelayed({ refreshLive() }, 400)
            } else {
                act.startFloating()
            }
        }
        mainBtn = b
        hero.addView(b, lp(MATCH, WRAP, 0f, 0, dp(16), 0, 0))
        root.addView(hero)

        // Kontrol ikon
        val ctl = card(p)
        ctl.addView(sectionTitle(p, "Kontrol ikon"))
        ctl.addView(
            button("Tunjukkan lokasi ikon", p.surface2, p.text) {
                if (FloatingService.running) {
                    act.notifyService(FloatingService.ACTION_LOCATE)
                    act.moveTaskToBack(true)
                } else {
                    act.toast("Mulai ikon melayang dulu")
                }
            },
            lp(MATCH, WRAP, 0f, 0, dp(10), 0, 0)
        )
        root.addView(ctl, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))

        // Izin overlay
        val perm = card(p)
        val prow = hbox()
        val granted = Settings.canDrawOverlays(this)
        val pcol = vbox()
        pcol.addView(tv("Izin overlay", 15f, p.text, true))
        pcol.addView(
            tv(
                if (granted) "✓ Diizinkan" else "Belum diizinkan — dibutuhkan untuk menampilkan ikon melayang",
                12f, if (granted) p.accent else p.danger
            )
        )
        prow.addView(pcol, lp(0, WRAP, 1f))
        if (!granted) {
            prow.addView(button("Izinkan", p.accent, p.onAccent) { act.startFloating() })
        }
        perm.addView(prow)
        root.addView(perm, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))

        // Statistik
        val stat = card(p)
        stat.addView(sectionTitle(p, "Statistik"))
        val list = s.shortcuts
        val favs = list.count { it.fav }
        val rowA = hbox()
        rowA.addView(statTile(list.size.toString(), "Shortcut"), lp(0, WRAP, 1f, 0, 0, dp(8), 0))
        rowA.addView(statTile(favs.toString(), "Favorit"), lp(0, WRAP, 1f))
        val rowB = hbox()
        rowB.addView(statTile(s.folders().size.toString(), "Folder"), lp(0, WRAP, 1f, 0, 0, dp(8), 0))
        rowB.addView(statTile(s.launches.toString(), "Dibuka"), lp(0, WRAP, 1f))
        stat.addView(rowA)
        stat.addView(rowB, lp(MATCH, WRAP, 0f, 0, dp(8), 0, 0))
        root.addView(stat, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))

        // Konfigurasi aktif
        val cfg = card(p)
        cfg.addView(sectionTitle(p, "Konfigurasi aktif"))
        cfg.addView(kvRow(p, "Preset", s.preset))
        cfg.addView(kvRow(p, "Bubble", "${Opt.shapes[s.shape]} · ${s.size}dp · ${Opt.styles[s.bstyle]}"))
        cfg.addView(kvRow(p, "Transparansi", "${s.alpha}%"))
        cfg.addView(kvRow(p, "Animasi", Opt.anims[s.anim]))
        val panelText = if (s.panelMode == 0) "Grid · ${s.cols} kolom" else Opt.panelModes[s.panelMode]
        cfg.addView(kvRow(p, "Panel", panelText))
        cfg.addView(kvRow(p, "Tema", Opt.themes[s.themeMode]))
        cfg.addView(kvRow(p, "Auto-dim / Snap", "${if (s.autoDim) "Ya" else "Tidak"} / ${if (s.snap) "Ya" else "Tidak"}"))
        val timerRow = kvRow(p, "Timer", timerText())
        timerTv = timerRow.getChildAt(1) as TextView
        cfg.addView(timerRow)
        root.addView(cfg, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))

        refreshLive()
        return root
    }

    private fun statTile(value: String, label: String): View {
        val box = vbox()
        box.background = rounded(p.surface2, dpf(14))
        box.setPadding(dp(14), dp(12), dp(14), dp(12))
        box.addView(tv(value, 26f, p.text, true))
        box.addView(tv(label, 12f, p.sub))
        return box
    }

    private fun timerText(): String {
        if (s.timerMin <= 0) return "Mati"
        if (FloatingService.running && s.timerEnd > 0L) {
            val left = ((s.timerEnd - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            val m = left / 60
            val sec = left % 60
            return "Berhenti dalam %d:%02d".format(m, sec)
        }
        return "${s.timerMin} menit"
    }

    private fun refreshLive() {
        val on = FloatingService.running
        statusTv?.text = if (on) "● Aktif" else "○ Tidak aktif"
        statusTv?.setTextColor(if (on) p.accent else p.sub)
        val b = mainBtn
        if (b != null) {
            if (on) {
                b.text = "Hentikan ikon melayang"
                b.setTextColor(p.danger)
                b.background = rounded(withAlpha(p.danger, 36), dpf(14), p.danger, dp(1))
            } else {
                b.text = "Mulai ikon melayang"
                b.setTextColor(p.onAccent)
                b.background = rounded(p.accent, dpf(14))
            }
        }
        timerTv?.text = timerText()
    }

    override fun tick() {
        refreshLive()
    }
}

// =====================================================================
// SHORTCUTS
// =====================================================================
class ShortcutsPage(act: MainActivity) : Page(act) {
    private var query = ""
    private var folder = ""
    private var listBox: LinearLayout? = null

    override fun build(): LinearLayout {
        val root = vbox()
        val actions = hbox()
        actions.addView(button("+ Aplikasi", p.accent, p.onAccent) { addApp() }, lp(0, WRAP, 1f, 0, 0, dp(8), 0))
        actions.addView(button("+ Link", p.surface2, p.text) { addLink() }, lp(0, WRAP, 1f))
        root.addView(actions)

        val search = input(p, "Cari shortcut", query)
        watch(search) {
            query = it
            renderList()
        }
        root.addView(search, lp(MATCH, WRAP, 0f, 0, dp(12), 0, dp(10)))

        val opts = ArrayList<String>()
        opts.add("Semua")
        opts.add("★ Favorit")
        opts.addAll(s.folders())
        val idx = when {
            folder.isEmpty() -> 0
            folder == "★" -> 1
            else -> opts.indexOf(folder).coerceAtLeast(0)
        }
        root.addView(chips(p, opts, idx) { i ->
            folder = when (i) {
                0 -> ""
                1 -> "★"
                else -> opts[i]
            }
            renderList()
        })

        val box = vbox()
        listBox = box
        root.addView(box, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))
        renderList()
        return root
    }

    private fun save(list: List<Shortcut>) {
        s.shortcuts = list
        pushService()
    }

    private fun renderList() {
        val box = listBox ?: return
        box.removeAllViews()
        val all = s.shortcuts
        val canMove = folder.isEmpty() && query.isBlank()
        var shown = 0
        for (i in all.indices) {
            val sc = all[i]
            if (folder == "★" && !sc.fav) continue
            if (folder.isNotEmpty() && folder != "★" && sc.folder != folder) continue
            if (query.isNotBlank() && !sc.name.contains(query, true) && !sc.target.contains(query, true)) continue
            box.addView(row(sc, i, all.size, canMove), lp(MATCH, WRAP, 0f, 0, 0, 0, dp(8)))
            shown++
        }
        if (shown == 0) {
            val t = tv("Belum ada shortcut di sini.", 13f, p.sub)
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(24), 0, dp(24))
            box.addView(t)
        }
    }

    private fun row(sc: Shortcut, index: Int, total: Int, canMove: Boolean): View {
        val r = hbox()
        r.background = rippleRounded(p.surface, dpf(16), withAlpha(p.accent, 40))
        r.setPadding(dp(12), dp(10), dp(8), dp(10))
        r.addView(shortcutIcon(sc), lp(dp(44), dp(44)))
        val col = vbox()
        col.addView(tv(sc.name, 15f, p.text, true))
        val kind = if (sc.type == "app") "Aplikasi" else "Link"
        val sub = if (sc.folder.isNotBlank()) "$kind · ${sc.folder}" else kind
        val subTv = tv(sub, 12f, p.sub)
        subTv.maxLines = 1
        col.addView(subTv)
        r.addView(col, lp(0, WRAP, 1f, dp(12), 0, dp(4), 0))

        val star = tv(if (sc.fav) "★" else "☆", 22f, if (sc.fav) c(0xFFFFC107) else p.sub)
        star.setPadding(dp(8), dp(4), dp(8), dp(4))
        star.setOnClickListener {
            save(s.shortcuts.map { if (it.id == sc.id) it.copy(fav = !it.fav) else it })
            renderList()
        }
        r.addView(star)
        if (canMove) {
            val up = tv("▲", 14f, if (index > 0) p.text else withAlpha(p.sub, 80))
            up.setPadding(dp(8), dp(4), dp(8), dp(4))
            up.setOnClickListener { move(index, -1) }
            val down = tv("▼", 14f, if (index < total - 1) p.text else withAlpha(p.sub, 80))
            down.setPadding(dp(8), dp(4), dp(8), dp(4))
            down.setOnClickListener { move(index, 1) }
            r.addView(up)
            r.addView(down)
        }
        r.isClickable = true
        r.setOnClickListener { editDialog(sc, sc.type, sc.name, sc.target) }
        return r
    }

    private fun move(index: Int, delta: Int) {
        val list = s.shortcuts.toMutableList()
        val to = index + delta
        if (index < 0 || to < 0 || to >= list.size || index >= list.size) return
        val tmp = list[index]
        list[index] = list[to]
        list[to] = tmp
        save(list)
        renderList()
    }

    private fun addApp() {
        pickApp(act, p) { label, pkg -> editDialog(null, "app", label, pkg) }
    }

    private fun addLink() {
        editDialog(null, "url", "", "https://")
    }

    private fun editDialog(existing: Shortcut?, startType: String, startName: String, startTarget: String) {
        var type = startType
        var fav = existing?.fav ?: false
        val box = vbox()
        val nameEt = input(p, "Nama", startName)
        val targetEt = input(p, if (type == "app") "Nama paket, mis. com.android.chrome" else "Alamat, mis. https://situs.com", startTarget)
        val folderEt = input(p, "Folder (kosongkan jika tidak ada)", existing?.folder ?: "")

        box.addView(tv("Nama", 12f, p.sub))
        box.addView(nameEt, lp(MATCH, WRAP, 0f, 0, dp(4), 0, dp(12)))
        box.addView(tv("Jenis", 12f, p.sub))
        box.addView(chips(p, listOf("Aplikasi", "Link"), if (type == "app") 0 else 1) { i ->
            type = if (i == 0) "app" else "url"
            targetEt.hint = if (type == "app") "Nama paket, mis. com.android.chrome" else "Alamat, mis. https://situs.com"
        }, lp(MATCH, WRAP, 0f, 0, dp(4), 0, dp(12)))
        box.addView(tv("Tujuan", 12f, p.sub))
        box.addView(targetEt, lp(MATCH, WRAP, 0f, 0, dp(4), 0, dp(6)))
        box.addView(
            button("Pilih dari aplikasi terpasang", p.surface2, p.text) {
                pickApp(act, p) { label, pkg ->
                    type = "app"
                    targetEt.setText(pkg)
                    if (nameEt.text.isNullOrBlank()) nameEt.setText(label)
                }
            },
            lp(MATCH, WRAP, 0f, 0, 0, 0, dp(12))
        )
        box.addView(tv("Folder", 12f, p.sub))
        box.addView(folderEt, lp(MATCH, WRAP, 0f, 0, dp(4), 0, dp(6)))
        val existingFolders = s.folders()
        if (existingFolders.isNotEmpty()) {
            box.addView(chips(p, existingFolders, -1) { i -> folderEt.setText(existingFolders[i]) }, lp(MATCH, WRAP, 0f, 0, 0, 0, dp(8)))
        }
        box.addView(switchRow(p, "Favorit", "Tampil lebih dulu di panel", fav) { fav = it })

        val buttons = ArrayList<DlgBtn>()
        if (existing != null) {
            buttons.add(DlgBtn("Hapus", danger = true) {
                save(s.shortcuts.filter { it.id != existing.id })
                act.rebuild(true)
                true
            })
        }
        buttons.add(DlgBtn("Batal") { true })
        buttons.add(DlgBtn("Simpan", primary = true) {
            val name = nameEt.text.toString().trim()
            var target = targetEt.text.toString().trim()
            if (name.isEmpty() || target.isEmpty()) {
                act.toast("Nama dan tujuan wajib diisi")
                false
            } else {
                if (type == "url" && !target.startsWith("http://") && !target.startsWith("https://")) {
                    target = "https://$target"
                }
                val item = Shortcut(existing?.id ?: s.newId(), name, type, target, fav, folderEt.text.toString().trim())
                val list = s.shortcuts.toMutableList()
                if (existing != null) {
                    for (i in list.indices) if (list[i].id == existing.id) list[i] = item
                } else {
                    list.add(item)
                }
                save(list)
                act.rebuild(true)
                true
            }
        })
        showSheet(act, p, if (existing == null) "Tambah shortcut" else "Edit shortcut", box, buttons)
    }
}

// =====================================================================
// APPEARANCE
// =====================================================================
class AppearancePage(act: MainActivity) : Page(act) {
    private var preview: TextView? = null
    private var presetLabel: TextView? = null

    override fun build(): LinearLayout {
        val root = vbox()

        // Preview
        val pv = card(p)
        pv.addView(sectionTitle(p, "Preview bubble"))
        val holder = FrameLayout(this)
        holder.background = rounded(p.surface2, dpf(16))
        val px = dp(minOf(s.size, 96))
        val bubble = TextView(this)
        preview = bubble
        styleBubble(bubble, s, px)
        holder.addView(bubble, FrameLayout.LayoutParams(px, px, Gravity.CENTER))
        pv.addView(holder, lp(MATCH, dp(120)))
        val pl = tv("Preset: ${s.preset}", 12f, p.sub)
        presetLabel = pl
        pl.gravity = Gravity.CENTER
        pv.addView(pl, lp(MATCH, WRAP, 0f, 0, dp(8), 0, 0))
        root.addView(pv)

        // Preset
        val ps = card(p)
        ps.addView(sectionTitle(p, "Preset tampilan"))
        val pidx = Presets.names.indexOf(s.preset)
        ps.addView(chips(p, Presets.names, pidx) { i ->
            Presets.apply(s, Presets.names[i])
            pushService()
            act.rebuild(true)
        })
        root.addView(ps, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))

        // Editor bubble
        val ed = card(p)
        ed.addView(sectionTitle(p, "Editor bubble"))
        ed.addView(tv("Bentuk", 13f, p.sub))
        ed.addView(chips(p, Opt.shapes, s.shape) { i ->
            s.shape = i
            changed()
        }, lp(MATCH, WRAP, 0f, 0, dp(6), 0, dp(14)))

        ed.addView(tv("Gaya", 13f, p.sub))
        ed.addView(chips(p, Opt.styles, s.bstyle) { i ->
            s.bstyle = i
            changed()
        }, lp(MATCH, WRAP, 0f, 0, dp(6), 0, dp(14)))

        ed.addView(tv("Warna", 13f, p.sub))
        ed.addView(swatches(p, Opt.bubbleColors, s.color) { col ->
            s.color = col
            changed()
        }, lp(MATCH, WRAP, 0f, 0, dp(6), 0, dp(14)))

        ed.addView(tv("Ikon", 13f, p.sub))
        val iconIdx = if (s.icon.isEmpty()) Opt.icons.size - 1 else Opt.icons.indexOf(s.icon).let { if (it < 0) 0 else it }
        ed.addView(chips(p, Opt.icons, iconIdx) { i ->
            s.icon = if (i == Opt.icons.size - 1) "" else Opt.icons[i]
            changed()
        }, lp(MATCH, WRAP, 0f, 0, dp(6), 0, dp(14)))

        ed.addView(slider(p, "Ukuran", "dp", 28, 96, s.size) { v ->
            s.size = v
            changed()
        })
        ed.addView(slider(p, "Transparansi", "%", 10, 100, s.alpha) { v ->
            s.alpha = v
            changed()
        })
        ed.addView(tv("Animasi", 13f, p.sub), lp(MATCH, WRAP, 0f, 0, dp(6), 0, 0))
        ed.addView(chips(p, Opt.anims, s.anim) { i ->
            s.anim = i
            changed()
        }, lp(MATCH, WRAP, 0f, 0, dp(6), 0, 0))
        root.addView(ed, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))

        // Panel
        val pn = card(p)
        pn.addView(sectionTitle(p, "Panel shortcut"))
        pn.addView(tv("Tampilan panel", 13f, p.sub))
        pn.addView(chips(p, Opt.panelModes, s.panelMode) { i ->
            s.panelMode = i
            pushService()
        }, lp(MATCH, WRAP, 0f, 0, dp(6), 0, dp(14)))
        pn.addView(tv("Kolom (mode Grid)", 13f, p.sub))
        pn.addView(chips(p, Opt.cols, s.cols - 2) { i ->
            s.cols = i + 2
            pushService()
        }, lp(MATCH, WRAP, 0f, 0, dp(6), 0, dp(14)))
        pn.addView(tv("Warna panel", 13f, p.sub))
        pn.addView(chips(p, listOf("Ikuti tema", "Kustom"), if (s.panelColor == 0) 0 else 1) { i ->
            if (i == 0) {
                s.panelColor = 0
            } else if (s.panelColor == 0) {
                s.panelColor = Opt.panelColors[0]
            }
            pushService()
            act.rebuild(true)
        }, lp(MATCH, WRAP, 0f, 0, dp(6), 0, dp(8)))
        pn.addView(swatches(p, Opt.panelColors, s.panelColor) { col ->
            s.panelColor = col
            pushService()
            act.rebuild(true)
        }, lp(MATCH, WRAP, 0f, 0, 0, 0, dp(14)))
        pn.addView(slider(p, "Sudut", "dp", 0, 32, s.panelCorner) { v ->
            s.panelCorner = v
            pushService()
        })
        pn.addView(slider(p, "Padding", "dp", 4, 24, s.panelPad) { v ->
            s.panelPad = v
            pushService()
        })
        pn.addView(slider(p, "Transparansi panel", "%", 40, 100, s.panelAlpha) { v ->
            s.panelAlpha = v
            pushService()
        })
        root.addView(pn, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))
        return root
    }

    private fun changed() {
        s.preset = "Kustom"
        presetLabel?.text = "Preset: Kustom"
        val v = preview
        if (v != null) {
            val px = dp(minOf(s.size, 96))
            v.layoutParams = FrameLayout.LayoutParams(px, px, Gravity.CENTER)
            styleBubble(v, s, px)
        }
        pushService()
    }
}

// =====================================================================
// MINI BROWSER
// =====================================================================
class BrowserPage(act: MainActivity) : Page(act) {
    override fun build(): LinearLayout {
        val root = vbox()

        val c1 = card(p)
        c1.addView(sectionTitle(p, "Mini Browser"))
        c1.addView(tv("Buka browser kecil yang melayang di atas aplikasi lain. Jendelanya bisa digeser lewat bilah atas.", 13f, p.sub))
        c1.addView(
            button("Buka mini browser", p.accent, p.onAccent) {
                if (FloatingService.running) {
                    act.notifyService(FloatingService.ACTION_BROWSER)
                    act.moveTaskToBack(true)
                } else {
                    act.startFloating(FloatingService.ACTION_BROWSER)
                }
            },
            lp(MATCH, WRAP, 0f, 0, dp(14), 0, 0)
        )
        root.addView(c1)

        val c2 = card(p)
        c2.addView(sectionTitle(p, "Pengaturan"))
        c2.addView(tv("Halaman awal", 13f, p.sub))
        val home = input(p, "https://", s.browserHome)
        watch(home) { v ->
            val t = v.trim()
            if (t.isNotEmpty()) s.browserHome = t
        }
        c2.addView(home, lp(MATCH, WRAP, 0f, 0, dp(6), 0, dp(8)))
        c2.addView(choiceRow(p, "Mesin pencari", Opt.engines[s.engine]) {
            pickDialog(act, p, "Mesin pencari", Opt.engines, s.engine) { i ->
                s.engine = i
                act.rebuild(true)
            }
        })
        c2.addView(divider(p))
        c2.addView(slider(p, "Tinggi jendela", "%", 40, 90, s.browserH) { v -> s.browserH = v })
        c2.addView(divider(p))
        c2.addView(switchRow(p, "Paksa halaman gelap", "Eksperimental, tergantung versi WebView", s.browserDark) { v ->
            s.browserDark = v
        })
        root.addView(c2, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))
        return root
    }
}

// =====================================================================
// SETTINGS
// =====================================================================
class SettingsPage(act: MainActivity) : Page(act) {
    override fun build(): LinearLayout {
        val root = vbox()

        val g = card(p)
        g.addView(sectionTitle(p, "Gesture bubble"))
        g.addView(choiceRow(p, "Ketuk", Gest.labels[s.tapAct]) {
            pickDialog(act, p, "Aksi ketuk", Gest.labels, s.tapAct) { i ->
                s.tapAct = i
                act.rebuild(true)
            }
        })
        g.addView(divider(p))
        g.addView(choiceRow(p, "Ketuk dua kali", Gest.labels[s.dblAct]) {
            pickDialog(act, p, "Aksi ketuk dua kali", Gest.labels, s.dblAct) { i ->
                s.dblAct = i
                act.rebuild(true)
            }
        })
        g.addView(divider(p))
        g.addView(choiceRow(p, "Tekan lama", Gest.labels[s.longAct]) {
            pickDialog(act, p, "Aksi tekan lama", Gest.labels, s.longAct) { i ->
                s.longAct = i
                act.rebuild(true)
            }
        })
        root.addView(g)

        val b = card(p)
        b.addView(sectionTitle(p, "Perilaku"))
        b.addView(switchRow(p, "Auto-dim", "Bubble memudar saat tidak disentuh", s.autoDim) { v ->
            s.autoDim = v
            pushService()
        })
        b.addView(switchRow(p, "Drag & Snap", "Bubble menempel ke sisi layar saat dilepas", s.snap) { v ->
            s.snap = v
        })
        b.addView(divider(p))
        val tIdx = Opt.timerValues.indexOf(s.timerMin).let { if (it < 0) 0 else it }
        b.addView(choiceRow(p, "Timer otomatis", Opt.timerLabels[tIdx]) {
            pickDialog(act, p, "Hentikan otomatis setelah", Opt.timerLabels, tIdx) { i ->
                s.timerMin = Opt.timerValues[i]
                act.notifyService(FloatingService.ACTION_TIMER)
                act.rebuild(true)
            }
        })
        root.addView(b, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))

        val t = card(p)
        t.addView(sectionTitle(p, "Tampilan aplikasi"))
        t.addView(choiceRow(p, "Tema", Opt.themes[s.themeMode]) {
            pickDialog(act, p, "Tema", Opt.themes, s.themeMode) { i ->
                s.themeMode = i
                act.applyThemeMode()
                act.rebuild(true)
            }
        })
        root.addView(t, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))

        val k = card(p)
        k.addView(sectionTitle(p, "Backup & Restore"))
        k.addView(tv("Simpan atau pulihkan daftar shortcut beserta semua pengaturan.", 13f, p.sub))
        val row = hbox()
        row.addView(button("Simpan backup", p.accent, p.onAccent) { act.exportBackup() }, lp(0, WRAP, 1f, 0, 0, dp(8), 0))
        row.addView(button("Pulihkan", p.surface2, p.text) { act.importBackup() }, lp(0, WRAP, 1f))
        k.addView(row, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))
        k.addView(
            button("Reset ke pengaturan awal", withAlpha(p.danger, 36), p.danger) {
                confirmDialog(act, p, "Reset pengaturan?", "Semua pengaturan dan shortcut dikembalikan ke awal.", "Reset") {
                    s.resetAll()
                    act.applyThemeMode()
                    act.rebuild(true)
                }
            },
            lp(MATCH, WRAP, 0f, 0, dp(10), 0, 0)
        )
        root.addView(k, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))
        return root
    }
}

// =====================================================================
// ABOUT
// =====================================================================
class AboutPage(act: MainActivity) : Page(act) {
    override fun build(): LinearLayout {
        val root = vbox()
        val c1 = card(p)
        c1.gravity = Gravity.CENTER_HORIZONTAL
        val holder = FrameLayout(this)
        holder.background = rounded(p.surface2, dpf(24))
        val px = dp(60)
        val bubble = TextView(this)
        styleBubble(bubble, s, px)
        holder.addView(bubble, FrameLayout.LayoutParams(px, px, Gravity.CENTER))
        c1.addView(holder, lp(dp(96), dp(96), 0f, 0, dp(6), 0, dp(12)))
        val name = tv(APP_NAME, 26f, p.text, true)
        name.gravity = Gravity.CENTER
        c1.addView(name)
        val ver = tv("Versi ${versionName()}", 13f, p.sub)
        ver.gravity = Gravity.CENTER
        c1.addView(ver)
        root.addView(c1)

        val c2 = card(p)
        c2.addView(sectionTitle(p, "Informasi"))
        c2.addView(kvRow(p, "Pengembang", DEVELOPER))
        c2.addView(kvRow(p, "Paket", packageName))
        c2.addView(kvRow(p, "Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"))
        c2.addView(kvRow(p, "Perangkat", "${Build.MANUFACTURER} ${Build.MODEL}"))
        root.addView(c2, lp(MATCH, WRAP, 0f, 0, dp(12), 0, 0))
        return root
    }

    private fun versionName(): String {
        return try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
        } catch (e: Exception) {
            "1.0"
        }
    }
}
