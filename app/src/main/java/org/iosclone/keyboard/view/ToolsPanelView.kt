/*
 * BMKeyboard - the prediction bar's tools panel
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.view

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import org.iosclone.keyboard.i18n.tr
import org.iosclone.keyboard.theme.ColorMath
import org.iosclone.keyboard.theme.ThemeColors

/**
 * What a tools surface is filled from: one small icon per tool. The ⋮ popup (ToolsBar) and
 * the panel that takes the prediction bar's place both build themselves through this, so the
 * two can never drift apart.
 */
interface ToolSink {
    fun addTool(icon: String, description: String, action: () -> Unit)
    fun addTool(icon: String, description: String, keepOpen: Boolean, active: (() -> Boolean)?, action: () -> Unit)
}

/**
 * The tools, in the prediction bar's own row instead of a capsule floating over the keyboard:
 * one glass capsule holding small tool icons, with the chevron that opened it at the trailing
 * end. Tapping the chevron closes it again and the suggestions come back, and a pick does the
 * same unless Settings › Toolbar asks for the panel to stay open.
 */
class ToolsPanelView(context: Context, private var theme: ThemeColors) : LinearLayout(context), ToolSink {

    /** True = leave the panel open after a pick (Settings › Toolbar). */
    var stayOpen: () -> Boolean = { false }
    /** A pick that should close the panel, or the chevron. */
    var onCloseRequested: (() -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val scroller = HorizontalScrollView(context)
    private val row = LinearLayout(context)
    private val toggle: ImageView
    private val entries = mutableListOf<Entry>()

    private class Entry(val view: ImageView, val keepOpen: Boolean, val active: (() -> Boolean)?)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val edge = (2 * d).toInt()
        setPadding(edge, 0, edge, 0)
        // The same glass capsule the ⋮ popup used, inset so it floats inside the row.
        val capsule = GradientDrawable().apply {
            setColor(if (theme.isDark) 0xFC2C2C2E.toInt() else 0xFCFFFFFF.toInt())
            cornerRadius = 40f * d
            setStroke(maxOf(1, (0.7f * d).toInt()), if (theme.isDark) 0x29FFFFFF else 0x14000000)
        }
        background = InsetDrawable(capsule, (6 * d).toInt(), (3 * d).toInt(), (6 * d).toInt(), (3 * d).toInt())
        row.orientation = HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding((6 * d).toInt(), 0, (6 * d).toInt(), 0)
        scroller.isHorizontalScrollBarEnabled = false
        scroller.overScrollMode = View.OVER_SCROLL_NEVER
        scroller.addView(
            row,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        addView(scroller, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        toggle = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams((40 * d).toInt(), LinearLayout.LayoutParams.MATCH_PARENT)
            val q = (10 * d).toInt()
            setPadding(q, q, q, q)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val id = iconRes("ic_chevron_right")
            if (id != 0) setImageResource(id)
            // Closed, the chevron points into the row; opening turns it to point out again.
            rotation = 180f
            contentDescription = tr("Close")
            isClickable = true
            setColorFilter(theme.textPrimary)
            setOnClickListener { onCloseRequested?.invoke() }
        }
        addView(toggle)
    }

    /** A drawable by name; the sticker glyph falls back to the old ic_sticker when it is missing. */
    private fun iconRes(name: String): Int {
        val id = resources.getIdentifier(name, "drawable", context.packageName)
        if (id != 0) return id
        return if (name == "ic_toolbar_sticker") resources.getIdentifier("ic_sticker", "drawable", context.packageName) else 0
    }

    override fun addTool(icon: String, description: String, action: () -> Unit) =
        addTool(icon, description, false, null, action)

    override fun addTool(icon: String, description: String, keepOpen: Boolean, active: (() -> Boolean)?, action: () -> Unit) {
        val size = (34 * d).toInt()
        val view = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                val m = (2 * d).toInt()
                setMargins(m, 0, m, 0)
            }
            val id = iconRes(icon)
            if (id != 0) setImageResource(id)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val p = (size * 0.22f).toInt()
            setPadding(p, p, p, p)
            contentDescription = description
            isClickable = true
            background = RippleDrawable(
                ColorStateList.valueOf(if (theme.isDark) 0x33FFFFFF else ColorMath.withAlpha(0xFF787880.toInt(), 0x40)),
                null, GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) })
            setOnClickListener { pick(keepOpen, action) }
        }
        row.addView(view)
        entries += Entry(view, keepOpen, active)
        refreshStates()
    }

    /** A pick: close first (so the suggestions come back), then run the tool. */
    private fun pick(keepOpen: Boolean, action: () -> Unit) {
        val keep = keepOpen || stayOpen()
        if (!keep) onCloseRequested?.invoke()
        action()
        if (keep) refreshStates()
    }

    fun clear() {
        row.removeAllViews()
        entries.clear()
    }

    /** Re-tints toggle tools (autocorrect, incognito) after one is tapped. */
    fun refreshStates() {
        for (e in entries) {
            val on = e.active?.invoke() == true
            e.view.setColorFilter(if (on) (if (theme.isDark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()) else theme.textPrimary)
            e.view.isSelected = on
            e.view.alpha = if (e.active != null && !on) 0.75f else 1f
        }
    }

    fun applyTheme(newTheme: ThemeColors) {
        theme = newTheme
        toggle.setColorFilter(theme.textPrimary)
        refreshStates()
    }

    /** The icons come in one after another and the chevron turns to point out of the row. */
    fun animateIn() {
        alpha = 0f
        translationY = 6 * d
        animate().alpha(1f).translationY(0f).setDuration(Motion.durationMs(180)).start()
        val stagger = if (Motion.speed <= 0f) 0L else 18L
        for ((i, e) in entries.withIndex()) {
            e.view.alpha = 0f
            e.view.scaleX = 0.55f
            e.view.scaleY = 0.55f
            e.view.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setStartDelay((i * stagger).coerceAtMost(150L))
                .setDuration(Motion.durationMs(220)).start()
        }
        toggle.animate().rotation(0f).setDuration(Motion.durationMs(200)).start()
    }

    /** The panel fades back out and the chevron turns back into the row. */
    fun animateOut() {
        animate().alpha(0f).setDuration(Motion.durationMs(140)).start()
        toggle.animate().rotation(180f).setDuration(Motion.durationMs(140)).start()
    }

    /** Tests: the labels of the icons currently in the panel, left to right. */
    fun descriptionsForTest(): List<String> = entries.map { it.view.contentDescription?.toString() ?: "" }

    /** Tests: how far the chevron has turned (0 = open, 180 = closed). */
    fun toggleRotationForTest(): Float = toggle.rotation
}
