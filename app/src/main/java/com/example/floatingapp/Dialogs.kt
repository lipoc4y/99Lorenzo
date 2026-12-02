package com.example.floatingapp

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView

class DlgBtn(
    val label: String,
    val primary: Boolean = false,
    val danger: Boolean = false,
    val onClick: () -> Boolean
)

fun showSheet(
    ctx: Context, p: Palette, title: String, content: View,
    buttons: List<DlgBtn>, scroll: Boolean = true
): Dialog {
    val dlg = Dialog(ctx)
    dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val root = ctx.vbox()
    root.background = rounded(p.surface, dpf(22), p.divider, dp(1))
    root.setPadding(dp(20), dp(18), dp(20), dp(14))
    root.addView(ctx.tv(title, 18f, p.text, true))
    if (scroll) {
        val maxH = (ctx.resources.displayMetrics.heightPixels * 0.62f).toInt()
        val sc = MaxHeightScroll(ctx, maxH)
        sc.addView(content)
        root.addView(sc, lp(MATCH, WRAP, 0f, 0, dp(10), 0, dp(4)))
    } else {
        root.addView(content, lp(MATCH, WRAP, 0f, 0, dp(10), 0, dp(4)))
    }
    val row = LinearLayout(ctx)
    row.orientation = LinearLayout.HORIZONTAL
    row.gravity = Gravity.END or Gravity.CENTER_VERTICAL
    for (b in buttons) {
        val t = ctx.tv(b.label, 14f, if (b.danger) p.danger else p.sub, true)
        t.setPadding(dp(14), dp(10), dp(14), dp(10))
        if (b.primary) {
            t.setTextColor(p.onAccent)
            t.background = rounded(p.accent, dpf(12))
        }
        t.setOnClickListener {
            if (b.onClick()) dlg.dismiss()
        }
        row.addView(t, lp(WRAP, WRAP, 0f, dp(4), 0, 0, 0))
    }
    root.addView(row, lp(MATCH, WRAP, 0f, 0, dp(6), 0, 0))
    dlg.setContentView(root)
    val w = dlg.window
    if (w != null) {
        w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        w.setLayout((ctx.resources.displayMetrics.widthPixels * 0.9f).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
    dlg.show()
    return dlg
}

fun pickDialog(
    ctx: Context, p: Palette, title: String, options: List<String>,
    selected: Int, onPick: (Int) -> Unit
) {
    val box = ctx.vbox()
    var ref: Dialog? = null
    for (i in options.indices) {
        val row = ctx.hbox()
        val on = i == selected
        row.addView(ctx.tv(if (on) "●" else "○", 16f, if (on) p.accent else p.sub), lp(dp(28), WRAP))
        row.addView(ctx.tv(options[i], 15f, p.text, on), lp(0, WRAP, 1f))
        row.setPadding(0, dp(12), 0, dp(12))
        row.isClickable = true
        row.setOnClickListener {
            onPick(i)
            ref?.dismiss()
        }
        box.addView(row)
    }
    ref = showSheet(ctx, p, title, box, listOf(DlgBtn("Batal") { true }))
}

fun confirmDialog(ctx: Context, p: Palette, title: String, message: String, okLabel: String, onOk: () -> Unit) {
    val t = ctx.tv(message, 14f, p.sub)
    showSheet(
        ctx, p, title, t,
        listOf(
            DlgBtn("Batal") { true },
            DlgBtn(okLabel, primary = true) {
                onOk()
                true
            }
        )
    )
}

class AppItem(val label: String, val pkg: String)

fun pickApp(act: Activity, p: Palette, onPick: (String, String) -> Unit) {
    val pm = act.packageManager
    val intent = Intent(Intent.ACTION_MAIN)
    intent.addCategory(Intent.CATEGORY_LAUNCHER)
    val infos = pm.queryIntentActivities(intent, 0)
    val all = ArrayList<AppItem>()
    val seen = HashSet<String>()
    for (ri in infos) {
        val pkg = ri.activityInfo.packageName
        if (seen.add(pkg)) all.add(AppItem(ri.loadLabel(pm).toString(), pkg))
    }
    all.sortBy { it.label.lowercase() }
    var shown: List<AppItem> = all

    val box = act.vbox()
    val search = act.input(p, "Cari aplikasi", "")
    box.addView(search, lp(MATCH, WRAP, 0f, 0, 0, 0, dp(8)))
    val list = ListView(act)
    list.divider = null
    list.isVerticalScrollBarEnabled = false
    val adapter = object : BaseAdapter() {
        override fun getCount(): Int = shown.size
        override fun getItem(position: Int): Any = shown[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val item = shown[position]
            val row = act.hbox()
            row.setPadding(dp(4), dp(8), dp(4), dp(8))
            val iv = ImageView(act)
            try {
                iv.setImageDrawable(pm.getApplicationIcon(item.pkg))
            } catch (e: Exception) {
            }
            row.addView(iv, lp(dp(38), dp(38)))
            val col = act.vbox()
            col.addView(act.tv(item.label, 14f, p.text, true))
            col.addView(act.tv(item.pkg, 11f, p.sub))
            row.addView(col, lp(0, WRAP, 1f, dp(12), 0, 0, 0))
            return row
        }
    }
    list.adapter = adapter
    box.addView(list, lp(MATCH, (act.resources.displayMetrics.heightPixels * 0.5f).toInt()))
    var ref: Dialog? = null
    list.setOnItemClickListener { _, _, pos, _ ->
        val it2 = shown[pos]
        onPick(it2.label, it2.pkg)
        ref?.dismiss()
    }
    search.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(e: Editable?) {
            val q = e?.toString()?.trim() ?: ""
            shown = if (q.isEmpty()) all else all.filter {
                it.label.contains(q, true) || it.pkg.contains(q, true)
            }
            adapter.notifyDataSetChanged()
        }
    })
    ref = showSheet(act, p, "Pilih aplikasi", box, listOf(DlgBtn("Batal") { true }), false)
}
